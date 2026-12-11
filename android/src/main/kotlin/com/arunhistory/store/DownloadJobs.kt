package com.arunhistory.store

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

object DownloadJobs {
    const val CHAIN = "store-downloads"
    const val CHANNEL = "downloads"
    private val lock = Any()

    private fun prefs(context: Context) =
        context.getSharedPreferences("download_controls", Context.MODE_PRIVATE)

    fun command(context: Context, id: UUID): String =
        prefs(context).getString("command:$id", "").orEmpty()

    fun control(context: Context, id: UUID, value: String) {
        require(value == "pause" || value == "cancel")
        synchronized(lock) {
            check(prefs(context).edit().putString("command:$id", value).commit())
        }
    }

    fun resume(context: Context, id: UUID): UUID? {
        val data = prefs(context).getString("job:$id", null) ?: return null
        val job = Json.decodeFromString<JobSpec>(data)
        return enqueue(context, job.file, job.packageName, job.self)
    }

    @kotlinx.serialization.Serializable
    private data class JobSpec(val file: BuildFile, val packageName: String, val self: Boolean)


    fun file(context: Context, id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(File(context.filesDir, "dl").apply { mkdirs() }, "$id.part")
    }

    fun enqueue(context: Context, file: BuildFile, packageName: String, self: Boolean = false): UUID {
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
        file(context, file.release_file_id)
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    "file" to Json.encodeToString(file),
                    "package" to packageName,
                    "self" to self,
                    "release" to file.release_file_id,
                ),
            ).addTag("release:" + file.release_file_id)
            .build()
        val wm = WorkManager.getInstance(context)
        synchronized(lock) {
            val existing = wm.getWorkInfosForUniqueWork(CHAIN).get().firstOrNull {
                !it.state.isFinished && "release:" + file.release_file_id in it.tags &&
                    command(context, it.id).isEmpty()
            }
            if (existing != null) return existing.id
            check(prefs(context).edit().putString(
                "job:${request.id}", Json.encodeToString(JobSpec(file, packageName, self)),
            ).commit())
            wm.enqueueUniqueWork(CHAIN, ExistingWorkPolicy.APPEND_OR_REPLACE, request).result.get()
        }
        return request.id
    }

    fun notification(context: Context, title: String, text: String): Notification {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "ダウンロード", NotificationManager.IMPORTANCE_LOW),
        )
        val intent = Intent(context, MainActivity::class.java).putExtra("downloads", true)
        val pending = PendingIntent.getActivity(
            context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .build()
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val app = context as StoreApplication
        val file = runCatching {
            Json.decodeFromString<BuildFile>(checkNotNull(inputData.getString("file")))
        }.getOrElse { return@withContext Result.success(workDataOf("message" to "データが不正です")) }
        val pkg = inputData.getString("package") ?: return@withContext Result.failure()
        val self = inputData.getBoolean("self", false)
        val part = DownloadJobs.file(context, file.release_file_id)
        fun outcome(message: String) = Result.success(workDataOf("message" to message))
        fun stopped() = isStopped || Thread.currentThread().isInterrupted ||
            DownloadJobs.command(context, id).isNotEmpty()
        fun stopOutcome(): Result {
            val command = DownloadJobs.command(context, id)
            if (command == "cancel") {
                part.delete()
                return outcome("取消")
            }
            return outcome("一時停止")
        }
        if (stopped()) return@withContext stopOutcome()
        if (!context.packageManager.canRequestPackageInstalls()) {
            return@withContext outcome("インストールの許可が必要です")
        }
        val notification = DownloadJobs.notification(context, "ダウンロード中", pkg)
        val info = if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(202, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(202, notification)
        }
        try {
            setForeground(info)
            if (self) {
                require(pkg == context.packageName)
                require(Packages.installed(context, pkg)?.signer.equals(file.signer_sha256, true))
            }
            val installed = Packages.installed(context, pkg)
            require(installed == null || installed.signer.equals(file.signer_sha256, true))
            if (installed != null && installed.version >= (file.version_code ?: Long.MIN_VALUE)) {
                part.delete()
                return@withContext outcome("最新版です")
            }
            var reported = 0L
            Downloader(app.api, inspect = { Packages.inspect(context, it) }).run(
                file, pkg, self, part, ::stopped,
            ) { bytes ->
                if (bytes - reported >= 262144 || bytes == file.size_bytes) {
                    reported = bytes
                    setProgressAsync(workDataOf("bytes" to bytes, "size" to file.size_bytes))
                }
            }
            if (stopped()) return@withContext stopOutcome()
            install(context, part, pkg, file.release_file_id)
            Result.success(workDataOf("message" to "インストール確認待ち"))
        } catch (e: InterruptedException) {
            stopOutcome()
        } catch (e: DownloadFailure) {
            part.delete()
            outcome(e.message ?: "失敗")
        } catch (_: Exception) {
            if (stopped()) stopOutcome()
            else outcome("ダウンロードまたはインストールに失敗しました")
        }
    }

    private fun install(context: Context, part: File, pkg: String, release: String) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(pkg)
        params.setSize(part.length())
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, part.length()).use { out ->
                    part.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(context, InstallReceiver::class.java)
                    .putExtra("release", release)
                    .putExtra("package", pkg)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val receiver = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(receiver.intentSender)
            }
        } catch (e: Exception) {
            installer.abandonSession(sessionId)
            part.delete()
            throw e
        }
    }
}
