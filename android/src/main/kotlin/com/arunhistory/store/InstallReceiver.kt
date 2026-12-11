package com.arunhistory.store

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE,
        )
        val release = intent.getStringExtra("release") ?: return
        val file = runCatching { DownloadJobs.file(context, release) }.getOrNull() ?: return
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = release.hashCode()
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmation = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            } ?: return
            confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (StoreApplication.inForeground) {
                try {
                    context.startActivity(confirmation)
                    return
                } catch (_: Exception) {
                    // バックグラウンドへの移行と競合した場合は通知へ。
                }
            }
            val pending = PendingIntent.getActivity(
                context, id, confirmation, PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE,
            )
            manager.notify(
                id,
                Notification.Builder(context, DownloadJobs.CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("タップしてインストール")
                    .setContentIntent(pending)
                    .setAutoCancel(true)
                    .build(),
            )
            return
        }
        file.delete()
        val text = if (status == PackageInstaller.STATUS_SUCCESS) {
            "インストール完了"
        } else {
            "インストールに失敗しました（$status）"
        }
        manager.notify(id, DownloadJobs.notification(context, text, "A Store"))
    }
}
