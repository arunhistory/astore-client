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
import androidx.work.Data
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
import java.util.concurrent.ConcurrentHashMap

object DownloadJobs {
    const val CHAIN = "store-downloads"
    const val CHANNEL = "downloads"
    private val active = ConcurrentHashMap<String, UUID>()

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
        synchronized(active) {
            val existing = active[file.release_file_id]
            if (existing != null) {
                val state = wm.getWorkInfoById(existing).get()?.state
                if (state != null && !state.isFinished) return existing
            }
            active[file.release_file_id] = request.id
            wm.enqueueUniqueWork(CHAIN, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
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
        }.getOrElse { return@withContext Result.failure() }
        val pkg = inputData.getString("package") ?: return@withContext Result.failure()
        val self = inputData.getBoolean("self", false)
        val part = DownloadJobs.file(context, file.release_file_id)
        if (!context.packageManager.canRequestPackageInstalls()) {
            return@withContext Result.failure(workDataOf("message" to "インストールの許可が必要です"))
        }
        val notification = DownloadJobs.notification(context, "ダウンロード中", pkg)
        val info = if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(202, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(202, notification)
        }
        setForeground(info)
        try {
            if (self) {
                require(pkg == context.packageName)
                require(Packages.installed(context, pkg)?.signer.equals(file.signer_sha256, true))
            }
            val installed = Packages.installed(context, pkg)
            require(installed == null || installed.signer.equals(file.signer_sha256, true))
            var reported = 0L
            Downloader(app.api, inspect = { Packages.inspect(context, it) }).run(
                file, pkg, self, part, { isStopped || Thread.currentThread().isInterrupted },
            ) { bytes ->
                if (bytes - reported >= 262144 || bytes == file.size_bytes) {
                    reported = bytes
                    setProgressAsync(workDataOf("bytes" to bytes, "size" to file.size_bytes))
                }
            }
            if (isStopped) return@withContext Result.failure()
            install(context, part, pkg, file.release_file_id)
            Result.success(workDataOf("message" to "インストール確認待ち"))
        } catch (e: InterruptedException) {
            Result.failure(workDataOf("message" to "一時停止"))
        } catch (e: DownloadFailure) {
            part.delete()
            Result.failure(workDataOf("message" to (e.message ?: "失敗")))
        } catch (_: Exception) {
            Result.failure(workDataOf("message" to "ダウンロードまたはインストールに失敗しました"))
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
