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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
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
    const val CONSENT_MESSAGE = "規約への同意が必要です"
    const val SIGNOFF_MESSAGE = "運営者の署名を確かめられませんでした"
    const val LATEST_MESSAGE = "最新版です"
    const val CODE = "install-code:"
    const val CONFIRM_CHANNEL = "install-confirm"
    private const val OWNER = "install-owner:"
    private const val STARTED = "install-started:"
    private const val SELF_ASKED = "self-asked"
    private val lock = Any()

    internal fun prefs(context: Context) = context.getSharedPreferences("download_controls", Context.MODE_PRIVATE)

    fun sessionFingerprint(context: Context): String? {
        return (context.applicationContext as StoreApplication).vault.identity()
    }

    fun otherDownloads(
        context: Context,
        current: UUID,
    ): Boolean =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(CHAIN).get().any {
            it.id != current && !it.state.isFinished &&
                it.state != androidx.work.WorkInfo.State.BLOCKED
        }

    fun installBusy(context: Context): Boolean = prefs(context).all.keys.any { it.startsWith("install-owner:") }

    fun installationStatus(
        context: Context,
        id: UUID,
    ): String? = prefs(context).getString("install:$id", null)

    fun finishInstall(
        context: Context,
        id: UUID,
        release: String,
        result: String,
        code: InstallCode,
    ) {
        synchronized(lock) {
            if (prefs(context).getString("install-owner:$release", null) != id.toString()) return
            file(context, release).delete()
            check(
                prefs(context).edit()
                    .putString("install:$id", result)
                    .putString("$CODE$id", code.name)
                    .remove("install-confirm:$id")
                    .remove("$STARTED$id")
                    .remove("install-owner:$release")
                    .commit(),
            )
        }
    }

    fun installCode(
        context: Context,
        id: UUID,
    ): InstallCode? =
        prefs(context).getString("$CODE$id", null)?.let { saved ->
            InstallCode.entries.firstOrNull { it.name == saved }
        }

    /** Android の確認画面が要るとわかった。あとの「中断」が本人の取り消しかを見分けるために残す。 */
    fun confirming(
        context: Context,
        id: UUID,
    ) {
        prefs(context).edit()
            .putBoolean("install-confirm:$id", true)
            .putString("install:$id", Words.get(R.string.ui_dl_confirming))
            .commit()
    }

    fun confirmed(
        context: Context,
        id: UUID,
    ): Boolean = prefs(context).getBoolean("install-confirm:$id", false)

    fun beginInstall(
        context: Context,
        id: UUID,
        release: String,
    ): Boolean =
        synchronized(lock) {
            if (command(context, id).isNotEmpty()) return@synchronized false
            if (installBusy(context)) return@synchronized false
            prefs(context).edit()
                .putString("install-owner:$release", id.toString())
                .putString("install:$id", Words.get(R.string.ui_dl_installing))
                .putLong("$STARTED$id", System.currentTimeMillis())
                .commit()
        }

    /** インストールを始めた時刻。記録が無い（1.3.2 までに始めた）ときは null。 */
    fun installStarted(
        context: Context,
        id: UUID,
    ): Long? = prefs(context).getLong("$STARTED$id", 0L).takeIf { it > 0L }

    /**
     * 結果が届かないまま残った「インストール中」を、端末の実際の様子で片付ける。
     * 残したままだと、そのアプリだけでなく、ほかのアプリのインストールも始まらない。
     */
    fun heal(context: Context) {
        val owners = prefs(context).all.filterKeys { it.startsWith(OWNER) }
        for ((key, value) in owners) {
            val release = key.removePrefix(OWNER)
            val id = runCatching { UUID.fromString(value as String) }.getOrNull()
            val target = id?.let { target(context, it) }
            if (id == null || target == null) {
                synchronized(lock) { prefs(context).edit().remove(key).commit() }
                continue
            }
            val age = installStarted(context, id)?.let { System.currentTimeMillis() - it }
            val installed = Packages.installed(context, target.packageName)?.version
            val busy = sessions(context, target.packageName).isNotEmpty()
            when (InstallSync.stuck(installed, target.versionCode, busy, age)) {
                InstallStuck.WAIT -> Unit
                InstallStuck.DONE -> finishInstall(context, id, release, InstallSync.doneText(target.update), InstallCode.DONE)
                InstallStuck.LOST -> release(context, id)
            }
        }
    }

    private fun sessions(
        context: Context,
        packageName: String,
    ) = context.packageManager.packageInstaller.mySessions.filter { it.appPackageName == packageName }

    /** 止まったインストールを手放す。ダウンロード済みのファイルは残し、「再開」でそのまま使う。 */
    private fun release(
        context: Context,
        id: UUID,
    ): Boolean {
        val packageName = target(context, id)?.packageName ?: return false
        synchronized(lock) {
            val key = prefs(context).all.entries.firstOrNull { it.key.startsWith(OWNER) && it.value == id.toString() }?.key ?: return false
            check(
                prefs(context).edit()
                    .putString("install:$id", Words.get(R.string.ui_install_lost))
                    .putString("$CODE$id", InstallCode.STOPPED.name)
                    .remove("install-confirm:$id")
                    .remove("$STARTED$id")
                    .remove(key)
                    .commit(),
            )
        }
        // 持ち主の記録を消したあとなので、ここで届く「中断」の知らせは画面に出ない。
        val installer = context.packageManager.packageInstaller
        sessions(context, packageName).forEach { runCatching { installer.abandonSession(it.sessionId) } }
        return true
    }

    /** 画面の「やり直す」。Android の確認画面を必ず出す。 */
    fun restartInstall(
        context: Context,
        id: UUID,
    ) {
        if (release(context, id)) resume(context, id)
    }

    /** 画面の「取消」。 */
    fun cancelInstall(
        context: Context,
        id: UUID,
    ) {
        if (release(context, id)) discardPaused(context, id)
    }

    /** 「今すぐ更新」を押した版。このときだけ、開いている間でも Android の確認画面を出して入れる。 */
    fun selfAsked(
        context: Context,
        release: String,
    ): Boolean = prefs(context).getString(SELF_ASKED, null) == release

    fun forgetSelfAsked(context: Context) {
        prefs(context).edit().remove(SELF_ASKED).commit()
    }

    /** 画面の「今すぐ更新」（ストア自身）。確認を見逃して止まっていたものは手放し、出し直す。 */
    fun updateSelf(
        context: Context,
        latest: StoreBuild,
    ): UUID {
        val waiting = prefs(context).getString(OWNER + latest.release_file_id, null)
        if (waiting != null) runCatching { release(context, UUID.fromString(waiting)) }
        check(prefs(context).edit().putString(SELF_ASKED, latest.release_file_id).commit())
        return enqueue(
            context,
            latest.file(),
            context.packageName,
            true,
            context.getString(R.string.app_name),
            confirm = true,
        )
    }

    fun command(
        context: Context,
        id: UUID,
    ): String = prefs(context).getString("command:$id", "").orEmpty()

    fun control(
        context: Context,
        id: UUID,
        value: String,
    ) {
        require(value == "pause" || value == "cancel")
        synchronized(lock) {
            if (installationStatus(context, id) != null) return
            check(prefs(context).edit().putString("command:$id", value).commit())
        }
    }

    fun discardPaused(
        context: Context,
        id: UUID,
    ) {
        synchronized(lock) {
            val data = prefs(context).getString("job:$id", null) ?: return
            val job = Json.decodeFromString<JobSpec>(data)
            val wm = WorkManager.getInstance(context)
            val status = wm.getWorkInfoById(id).get() ?: return
            if (!status.state.isFinished) return
            val other =
                wm.getWorkInfosForUniqueWork(CHAIN).get().any {
                    it.id != id && !it.state.isFinished &&
                        "release:" + job.file.release_file_id in it.tags
                }
            if (!other && !prefs(context).contains("install-owner:${job.file.release_file_id}")) {
                file(context, job.file.release_file_id).delete()
            }
            prefs(context).edit().putString("command:$id", "cancel")
                .remove("job:$id").commit()
        }
    }

    fun belongsToSession(
        context: Context,
        id: UUID,
        fingerprint: String?,
    ): Boolean {
        val raw = prefs(context).getString("job:$id", null) ?: return false
        val job = runCatching { Json.decodeFromString<JobSpec>(raw) }.getOrNull() ?: return false
        return !job.self && fingerprint != null && job.session == fingerprint
    }

    fun displayName(
        context: Context,
        id: UUID,
    ): String? =
        prefs(context).getString("job:$id", null)?.let {
            runCatching { Json.decodeFromString<JobSpec>(it).name }.getOrNull()
        }

    /** 作業が入れるアプリ（パッケージ名）と、ストア自身の更新か、目当ての版。 */
    data class Target(val packageName: String, val self: Boolean, val versionCode: Long?, val update: Boolean = false)

    fun target(
        context: Context,
        id: UUID,
    ): Target? =
        prefs(context).getString("job:$id", null)?.let {
            runCatching {
                val job = Json.decodeFromString<JobSpec>(it)
                Target(job.packageName, job.self, job.file.version_code, job.update)
            }.getOrNull()
        }

    fun resume(
        context: Context,
        id: UUID,
    ): UUID? {
        val data = prefs(context).getString("job:$id", null) ?: return null
        val job = Json.decodeFromString<JobSpec>(data)
        if (job.self) {
            // 前に読んだ版と署名は使い回さず、今の配信版で始め直す。
            val app = context.applicationContext as StoreApplication
            return updateSelf(context, SelfUpdates.latest(app))
        }
        if (job.session != sessionFingerprint(context)) return null
        // 黙って進めて止められたものは、もう一度同じやり方にせず Android の確認画面を出す。
        val confirm = installCode(context, id) == InstallCode.STOPPED
        return enqueue(context, freshFile(context, id, job), job.packageName, job.self, job.name, false, confirm)
    }

    /** 署名で止まったものは、前に読んだ署名を使い回さず、ストアから取り直す（通信あり）。 */
    private fun freshFile(
        context: Context,
        id: UUID,
        job: JobSpec,
    ): BuildFile {
        val slug = job.file.app_slug
        val outcome = WorkManager.getInstance(context).getWorkInfoById(id).get()?.outputData?.getString("message")
        if (slug == null || outcome != SIGNOFF_MESSAGE) return job.file
        val build = (context.applicationContext as StoreApplication).api.detail(slug).builds.firstOrNull { it.platform == "android" }
        return build?.files?.singleOrNull { it.arch == "universal" }?.copy(signoff = build.signoff, app_slug = slug) ?: job.file
    }

    @kotlinx.serialization.Serializable
    private data class JobSpec(
        val file: BuildFile,
        val packageName: String,
        val self: Boolean,
        val session: String? = null,
        val name: String = packageName,
        val update: Boolean = false,
    )

    fun file(
        context: Context,
        id: String,
    ): File {
        require(UUID.fromString(id).toString() == id)
        return File(File(context.filesDir, "dl").apply { mkdirs() }, "$id.part")
    }

    fun enqueue(
        context: Context,
        file: BuildFile,
        packageName: String,
        self: Boolean = false,
        name: String = packageName,
        automatic: Boolean = false,
        confirm: Boolean = false,
    ): UUID {
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
        file(context, file.release_file_id)
        val fingerprint = if (self) null else checkNotNull(sessionFingerprint(context))
        val request =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(
                    workDataOf(
                        "file" to Json.encodeToString(file),
                        "package" to packageName,
                        "self" to self,
                        "release" to file.release_file_id,
                        "session" to fingerprint,
                        "confirm" to confirm,
                    ),
                ).addTag("release:" + file.release_file_id)
                .apply {
                    if (automatic) {
                        setConstraints(
                            Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.UNMETERED)
                                .setRequiresCharging(true)
                                .build(),
                        )
                    }
                }
                .build()
        val wm = WorkManager.getInstance(context)
        val update = Packages.installed(context, packageName) != null
        synchronized(lock) {
            prefs(context).getString("install-owner:${file.release_file_id}", null)?.let {
                return UUID.fromString(it)
            }
            val existing =
                wm.getWorkInfosForUniqueWork(CHAIN).get().firstOrNull {
                    !it.state.isFinished && "release:" + file.release_file_id in it.tags &&
                        command(context, it.id).isEmpty()
                }
            if (existing != null) return existing.id
            check(
                prefs(context).edit().putString(
                    "job:${request.id}",
                    Json.encodeToString(JobSpec(file, packageName, self, fingerprint, name, update)),
                ).commit(),
            )
            forgetFinished(context, wm, packageName)
            wm.enqueueUniqueWork(CHAIN, ExistingWorkPolicy.APPEND_OR_REPLACE, request).result.get()
        }
        return request.id
    }

    /** 同じアプリの前の失敗は、やり直したら出さない（インストール中のものは残す）。 */
    private fun forgetFinished(
        context: Context,
        wm: WorkManager,
        packageName: String,
    ) {
        val saved = prefs(context)
        val owners = saved.all.filterKeys { it.startsWith("install-owner:") }.values
        val old =
            wm.getWorkInfosForUniqueWork(CHAIN).get().filter {
                it.state.isFinished && it.id.toString() !in owners && target(context, it.id)?.packageName == packageName
            }
        val edit = saved.edit()
        old.forEach { edit.remove("job:${it.id}") }
        edit.commit()
    }

    fun notification(
        context: Context,
        title: String,
        text: String,
    ): Notification {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "ダウンロード", NotificationManager.IMPORTANCE_LOW),
        )
        val intent = Intent(context, MainActivity::class.java).putExtra("downloads", true)
        val pending =
            PendingIntent.getActivity(
                context,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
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
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val context = applicationContext
            val app = context as StoreApplication
            val file =
                runCatching {
                    Json.decodeFromString<BuildFile>(checkNotNull(inputData.getString("file")))
                }.getOrElse { return@withContext Result.success(workDataOf("message" to "データが不正です")) }
            val pkg = inputData.getString("package") ?: return@withContext Result.success(workDataOf("message" to "データが不正です"))
            val self = inputData.getBoolean("self", false)
            val fingerprint = inputData.getString("session")

            fun sameSession() =
                self || fingerprint != null &&
                    fingerprint == DownloadJobs.sessionFingerprint(context)
            val part = DownloadJobs.file(context, file.release_file_id)

            fun outcome(message: String): Result {
                if (self) DownloadJobs.forgetSelfAsked(context)
                return Result.success(workDataOf("message" to message))
            }
            var lastCheck = 0L
            var validSession = sameSession()

            fun stopped(): Boolean {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastCheck >= 250) {
                    validSession = sameSession()
                    lastCheck = now
                }
                return isStopped || Thread.currentThread().isInterrupted ||
                    DownloadJobs.command(context, id).isNotEmpty() || !validSession
            }

            fun stopOutcome(): Result {
                val command = DownloadJobs.command(context, id)
                if (command == "cancel" || !sameSession()) {
                    part.delete()
                    return outcome("取消")
                }
                return outcome("一時停止")
            }
            if (stopped()) return@withContext stopOutcome()
            if (!context.packageManager.canRequestPackageInstalls()) {
                return@withContext outcome("インストールの許可が必要です")
            }
            // 署名がまだの版は、落としても入れられない。通信を使う前に止める。
            if (SelfUpdatePolicy.unsigned(file.signoff, app.releaseTrust.pending)) {
                return@withContext outcome(DownloadJobs.SIGNOFF_MESSAGE)
            }
            val notification = DownloadJobs.notification(context, "ダウンロード中", pkg)
            val info =
                if (Build.VERSION.SDK_INT >= 29) {
                    ForegroundInfo(202, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    ForegroundInfo(202, notification)
                }
            try {
                setForeground(info)
                if (self) {
                    require(pkg == context.packageName)
                    if (!Packages.installed(context, pkg)?.signer.equals(file.signer_sha256, true)) {
                        part.delete()
                        android.util.Log.w("AStore", "自己更新の署名不一致")
                        return@withContext outcome("自己更新の署名を確認できません")
                    }
                }
                val installed = Packages.installed(context, pkg)
                require(installed == null || installed.signer.equals(file.signer_sha256, true))
                if (installed != null && installed.version >= (file.version_code ?: Long.MIN_VALUE)) {
                    part.delete()
                    return@withContext outcome(DownloadJobs.LATEST_MESSAGE)
                }
                var reported = 0L
                val owner = app.vault.identity()
                if (!self && !sameSession()) return@withContext stopOutcome()
                val jobSession =
                    object : Session {
                        override fun snapshot(): SessionSnapshot =
                            app.vault.snapshot().takeIf { it.identity == owner } ?: SessionSnapshot(null, null)

                        override fun token() = snapshot().token

                        override fun identity() = snapshot().identity

                        override fun afterRotation() = app.vault.afterRotation().takeIf { app.vault.identity() == owner }

                        override fun invalidate(expected: String?) = app.vault.invalidate(expected)
                    }
                val jobApi = StoreApi(jobSession, app.api.origin, app.api.client)
                Downloader(jobApi, inspect = { Packages.inspect(context, it) }).run(
                    file,
                    pkg,
                    self,
                    part,
                    ::stopped,
                ) { bytes ->
                    if (bytes - reported >= 262144 || bytes == file.size_bytes) {
                        reported = bytes
                        setProgressAsync(workDataOf("bytes" to bytes, "size" to file.size_bytes))
                    }
                }
                if (stopped() || !sameSession()) return@withContext stopOutcome()
                DownloadJobs.heal(context)
                var front = false
                if (self) {
                    val required = app.driven.config().min_store_version_code > BuildConfig.VERSION_CODE
                    val asked = DownloadJobs.selfAsked(context, file.release_file_id)
                    front = required || asked
                    val busy = DownloadJobs.installBusy(context) || DownloadJobs.otherDownloads(context, id)
                    when (SelfUpdatePolicy.step(required, asked, StoreApplication.inForeground, busy)) {
                        SelfStep.INSTALL -> Unit
                        // 前面中は完了ファイルを残し、通常のダウンロード列を塞がない。
                        // ON_STOP・起動時・定期確認・「今すぐ更新」で同じ版を再検証して入れる。
                        SelfStep.PREPARED -> return@withContext outcome("更新を準備しました")
                        SelfStep.WAIT -> return@withContext Result.retry()
                    }
                } else if (DownloadJobs.installBusy(context)) {
                    return@withContext Result.retry()
                }
                val signoffError = app.releaseTrust.verify(file, pkg, Packages.inspect(context, part))
                if (signoffError != null) {
                    part.delete()
                    android.util.Log.w("PenACE", signoffError)
                    return@withContext outcome(DownloadJobs.SIGNOFF_MESSAGE)
                }
                // 最初のインストールは案内を確認してから。バックグラウンドから画面を強制起動しない。
                val guidePrefs = DownloadJobs.prefs(context)
                if (!PlayProtectGuide.hasSeen(guidePrefs.getString(PlayProtectGuide.SEEN, null))) {
                    val firstRequest = guidePrefs.getLong(PlayProtectGuide.PENDING, 0L) == 0L
                    check(
                        guidePrefs.edit()
                            .putLong(PlayProtectGuide.PENDING, System.currentTimeMillis())
                            .commit(),
                    )
                    if (firstRequest && !StoreApplication.inForeground &&
                        app.vault.setting("notifications", true)
                    ) {
                        runCatching {
                            context.getSystemService(NotificationManager::class.java).notify(
                                203,
                                DownloadJobs.notification(
                                    context,
                                    "インストール前の確認",
                                    "${context.getString(R.string.app_name)} を開いて案内を確認してください",
                                ),
                            )
                        }
                    }
                    return@withContext Result.retry()
                }
                if (!DownloadJobs.beginInstall(context, id, file.release_file_id)) {
                    return@withContext stopOutcome()
                }
                try {
                    install(context, part, pkg, file.release_file_id, inputData.getBoolean("confirm", false) || front, front)
                } catch (e: Exception) {
                    DownloadJobs.finishInstall(context, id, file.release_file_id, "インストール失敗", InstallCode.FAILED)
                    throw e
                }
                outcome("インストール確認待ち")
            } catch (e: InterruptedException) {
                stopOutcome()
            } catch (e: DownloadFailure) {
                if (e.message == "ファイルの確認に失敗しました") part.delete()
                outcome(e.message ?: "失敗")
            } catch (e: ApiException) {
                if (e.code == "consent_required" && !self) {
                    Result.success(
                        workDataOf(
                            "message" to DownloadJobs.CONSENT_MESSAGE,
                            "consent_required" to true,
                        ),
                    )
                } else if (e.code == "email_unverified" && !self) {
                    Result.success(workDataOf("message" to "メールアドレスを確認してください", "email_unverified" to true))
                } else if (e.status == 401 && !self) {
                    stopOutcome()
                } else if (ProfileRequired.matches(e.code) && !self) {
                    Result.success(
                        workDataOf(
                            "message" to ProfileRequired.MESSAGE,
                            "profile_required" to true,
                        ),
                    )
                } else if (e.code == "not_current") {
                    outcome("配信版が変わりました。詳細を開き直してください")
                } else {
                    outcome(e.message ?: "ダウンロードに失敗しました")
                }
            } catch (_: Exception) {
                if (stopped()) {
                    stopOutcome()
                } else {
                    outcome("ダウンロードまたはインストールに失敗しました")
                }
            }
        }

    private fun install(
        context: Context,
        part: File,
        pkg: String,
        release: String,
        confirm: Boolean,
        front: Boolean,
    ) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(pkg)
        params.setSize(part.length())
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(
                if (confirm) {
                    PackageInstaller.SessionParams.USER_ACTION_REQUIRED
                } else {
                    PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                },
            )
        }
        if (Build.VERSION.SDK_INT >= 34) {
            params.setRequestUpdateOwnership(true)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, part.length()).use { out ->
                    part.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent =
                    Intent(context, InstallReceiver::class.java)
                        .putExtra("release", release)
                        .putExtra("package", pkg)
                        .putExtra("job", id.toString())
                        .putExtra("front", front)
                val flags =
                    PendingIntent.FLAG_UPDATE_CURRENT or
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
