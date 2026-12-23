package com.arunhistory.store

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object InboxJobs {
    private val constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun periodic(
        context: Context,
        remote: Boolean = false,
    ) {
        val request =
            PeriodicWorkRequestBuilder<InboxWorker>(
                InboxPolicy.intervalMinutes(remote),
                TimeUnit.MINUTES,
            ).setInitialDelay(InboxPolicy.initialDelayMinutes(ZonedDateTime.now(), remote), TimeUnit.MINUTES)
                .setConstraints(constraints).build()
        val prefs = context.getSharedPreferences("inbox_schedule", Context.MODE_PRIVATE)
        val changed = prefs.getBoolean("remote", false) != remote
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "penace-inbox",
            if (changed) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
        prefs.edit().putBoolean("remote", remote).apply()
    }

    fun now(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "penace-inbox-now",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<InboxWorker>().setConstraints(constraints).build(),
        )
    }

    // 定期取得と起動時取得が同じ通知を二重発行しない。
    internal val lock = Any()
}

class InboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val app = applicationContext as StoreApplication
            try {
                val snapshot = app.vault.snapshot()
                val signedIn = snapshot.token != null
                val owner = if (signedIn) app.api.get<Me>("/v1/me").id else null
                if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                if (signedIn) {
                    try {
                        // 一覧は端末本人向けだけ。受取設定・アカウントを再確認する。
                        val requests = app.api.remoteInstalls()
                        if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                        val device = app.api.accountDevices().singleOrNull { it.current }
                        if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                        InboxJobs.periodic(app, device?.remote_install_enabled == true)
                        require(requests.size <= 100)
                        if (device != null) {
                            receiveRemote(app, requests.filter { it.device_id == device.id }, device.remote_install_enabled)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 依頼一覧の一時障害で既存の受信箱を止めない。
                    }
                } else {
                    InboxJobs.periodic(app, false)
                }
                if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                val local = InboxLocal(app, owner)
                local.prune()
                val manager = app.getSystemService(NotificationManager::class.java)
                InboxPolicy.channels.forEach { (key, name) ->
                    manager.createNotificationChannel(
                        NotificationChannel("inbox-$key", name, NotificationManager.IMPORTANCE_DEFAULT),
                    )
                }
                var after = 0L
                // 公開対象や同意が後から変化しても受信できるよう30日分を再確認する。
                repeat(8) {
                    if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                    val page = app.api.inboxPage(after, signedIn)
                    if (app.vault.identity() != snapshot.identity) return@withContext Result.success()
                    synchronized(InboxJobs.lock) {
                        page.items.forEach { item ->
                            if (app.vault.identity() == snapshot.identity &&
                                !local.contains("notified", item.id) &&
                                !local.contains("read", item.id) &&
                                app.vault.setting("notifications", true) && manager.areNotificationsEnabled()
                            ) {
                                val channel = "inbox-" + InboxPolicy.channel(item.kind)
                                val intent =
                                    PendingIntent.getActivity(
                                        app,
                                        702,
                                        Intent(app, MainActivity::class.java),
                                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                                    )
                                val notice =
                                    Notification.Builder(app, channel)
                                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                                        .setContentTitle("PenACE.oc")
                                        .setContentText(Words.get(R.string.w_inbox_worker_1))
                                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                                        .setContentIntent(intent).setAutoCancel(true).build()
                                manager.notify("inbox:$owner:${item.id}", 701, notice)
                                local.mark("notified", item.id)
                            }
                        }
                    }
                    if (page.items.size < 100 || page.last_id <= after) return@withContext Result.success()
                    after = page.last_id
                }
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Result.retry()
            }
        }
}
