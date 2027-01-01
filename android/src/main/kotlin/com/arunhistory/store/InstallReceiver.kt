package com.arunhistory.store

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val status =
            intent.getIntExtra(
                PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE,
            )
        val release = intent.getStringExtra("release") ?: return
        val job =
            runCatching { UUID.fromString(intent.getStringExtra("job")) }.getOrNull()
                ?: return
        val owner = DownloadJobs.prefs(context).getString("install-owner:$release", null)
        if (owner != job.toString()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = release.hashCode()
        val pkg = intent.getStringExtra("package")
        CoroutineScope(Dispatchers.IO).launch {
            RemoteTracker.finish(
                context,
                pkg,
                when (status) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> PackageInstallerStatus.NEEDS_USER
                    PackageInstaller.STATUS_SUCCESS -> PackageInstallerStatus.SUCCESS
                    else -> PackageInstallerStatus.FAILURE
                },
            )
        }
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            DownloadJobs.confirming(context, job)
            val confirmation =
                if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                } ?: return
            confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val self = intent.getStringExtra("package") == context.packageName
            // ストア自身は、本人が「今すぐ更新」を押したとき（と更新が必須のとき）だけ、その場で確認を出す。
            if (StoreApplication.inForeground && (!self || intent.getBooleanExtra("front", false))) {
                try {
                    context.startActivity(confirmation)
                    return
                } catch (_: Exception) {
                    // バックグラウンドへの移行と競合した場合は通知へ。
                }
            }
            val pending =
                PendingIntent.getActivity(
                    context,
                    id,
                    confirmation,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE,
                )
            // 見逃すとインストールが進まないので、音と画面の上への表示が出る通知にする。
            manager.createNotificationChannel(
                NotificationChannel(
                    DownloadJobs.CONFIRM_CHANNEL,
                    context.getString(R.string.ui_install_confirm_channel),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            )
            manager.notify(
                id,
                Notification.Builder(context, DownloadJobs.CONFIRM_CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(DrivenPolicy.confirmationTitle(self))
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build(),
            )
            return
        }
        val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirmed = DownloadJobs.confirmed(context, job)
        val code = InstallSync.code(status, confirmed, detail)
        if (code != InstallCode.DONE) Log.w("PenACE", "install $pkg status=$status confirmed=$confirmed $detail")
        val text = InstallSync.text(status, code)
        DownloadJobs.finishInstall(context, job, release, text, code)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as StoreApplication
                if (app.vault.setting("notifications", true)) {
                    manager.notify(
                        id,
                        DownloadJobs.notification(context, text, context.getString(R.string.app_name)),
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
