package com.arunhistory.store

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.serialization.encodeToString

// 20 §4：パソコン（ランチャー）から送られたアプリを受け取る。
// 状態：requested → downloading → waiting_user → installed | failed | cancelled

enum class RemoteAction { CANCEL, WAIT_WIFI, UPDATE_SILENTLY, DOWNLOAD_AND_NOTIFY, NOTHING }

object RemotePolicy {
    private val open = setOf("requested", "downloading", "waiting_user")

    fun decide(
        status: String,
        receiving: Boolean,
        installed: Boolean,
        wifiOnly: Boolean,
        onWifi: Boolean,
    ): RemoteAction =
        when {
            status !in open -> RemoteAction.NOTHING
            // 受け取りをオフにしたら、未完了のものは取り消す。
            !receiving -> RemoteAction.CANCEL
            status != "requested" -> RemoteAction.NOTHING
            wifiOnly && !onWifi -> RemoteAction.WAIT_WIFI
            // 入っているアプリの更新は確認なし、新しいアプリは本人のタップが要る（Android の決まり）。
            installed -> RemoteAction.UPDATE_SILENTLY
            else -> RemoteAction.DOWNLOAD_AND_NOTIFY
        }

    fun nextStatus(action: RemoteAction): String? =
        when (action) {
            RemoteAction.CANCEL -> "cancelled"
            RemoteAction.UPDATE_SILENTLY, RemoteAction.DOWNLOAD_AND_NOTIFY -> "downloading"
            else -> null
        }
}

internal fun StoreApi.updateRemote(
    id: String,
    status: String,
    error: String? = null,
) {
    require(id.matches(Regex("[0-9a-fA-F-]{36}")))
    val body =
        json.encodeToString(
            buildMap {
                put("status", status)
                error?.let { put("error", it) }
            },
        )
    call("/v1/remote-installs/$id", method = "PATCH", body = body, retryTransient = false)
}

internal fun onWifi(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

/** 受信箱の仕事の中で呼ぶ。毎回「パソコンから <アプリ名> が送られてきました」を出す。 */
internal fun receiveRemote(
    app: StoreApplication,
    requests: List<RemoteInstallRequest>,
    receiving: Boolean,
) {
    val wifiOnly = app.vault.setting("wifi_only", true)
    val wifi = onWifi(app)
    val manager = app.getSystemService(NotificationManager::class.java)
    requests.forEach { request ->
        val library by lazy { loadLibrary(app, app.api).firstOrNull { it.detail.slug == request.app_slug } }
        val installed = library?.state == AppState.UPDATE || library?.state == AppState.OPEN
        val action = RemotePolicy.decide(request.status, receiving, installed, wifiOnly, wifi)
        if (action == RemoteAction.NOTHING || action == RemoteAction.WAIT_WIFI) return@forEach
        if (action != RemoteAction.CANCEL) {
            val entry = library
            if (entry == null || entry.build == null) {
                app.api.updateRemote(request.id, "failed", "not_available")
                return@forEach
            }
            app.api.updateRemote(request.id, checkNotNull(RemotePolicy.nextStatus(action)))
            notifyRemote(app, manager, request)
            entry.detail.android_package?.let { RemoteTracker.track(app, it, request.id) }
            if (entry.state == AppState.UPDATE || entry.state == AppState.INSTALL) {
                enqueueUpdate(app, entry)
            } else {
                RemoteTracker.finish(app, entry.detail.android_package, PackageInstallerStatus.SUCCESS)
            }
        } else {
            app.api.updateRemote(request.id, "cancelled")
        }
    }
}

private fun notifyRemote(
    app: Context,
    manager: NotificationManager,
    request: RemoteInstallRequest,
) {
    if (!manager.areNotificationsEnabled()) return
    val intent =
        PendingIntent.getActivity(
            app,
            703,
            Intent(app, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val notice =
        Notification.Builder(app, "inbox-remote")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("PenACE.oc")
            .setContentText(Words.get(R.string.remote_received, request.app_name))
            .setContentIntent(intent).setAutoCancel(true).build()
    manager.notify("remote:${request.id}", 704, notice)
}

enum class PackageInstallerStatus { SUCCESS, NEEDS_USER, FAILURE }

/** 送られた依頼と、入れる package を結び、インストールの結果を送り先に知らせる。 */
internal object RemoteTracker {
    private fun prefs(context: Context) = context.getSharedPreferences("remote_installs", Context.MODE_PRIVATE)

    fun track(
        context: Context,
        pkg: String,
        id: String,
    ) {
        prefs(context).edit().putString(pkg, id).apply()
    }

    fun statusFor(result: PackageInstallerStatus) =
        when (result) {
            PackageInstallerStatus.SUCCESS -> "installed"
            PackageInstallerStatus.NEEDS_USER -> "waiting_user"
            PackageInstallerStatus.FAILURE -> "failed"
        }

    /** 結果を送る（通信は呼び出し側で別スレッド）。終わりの状態なら結びを消す。 */
    fun finish(
        context: Context,
        pkg: String?,
        result: PackageInstallerStatus,
    ) {
        pkg ?: return
        val id = prefs(context).getString(pkg, null) ?: return
        val app = context.applicationContext as StoreApplication
        runCatching { app.api.updateRemote(id, statusFor(result)) }
        if (result != PackageInstallerStatus.NEEDS_USER) prefs(context).edit().remove(pkg).apply()
    }
}
