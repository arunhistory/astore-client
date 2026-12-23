package com.arunhistory.store

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

// 20 §6.4：「常に」のときの自作のすぐ届く通知。前面サービスで /v1/app/push につなぎっぱなしにする。

enum class InboxMode { EVERY_3_HOURS, ALWAYS }

object PushPolicy {
    private val backoff = listOf(5L, 30L, 120L, 300L, 600L, 900L)

    fun serviceWanted(
        mode: InboxMode,
        signedIn: Boolean,
    ) = mode == InboxMode.ALWAYS && signedIn

    /** 切れたあとのつなぎ直しまでの秒（5 秒・30 秒・2 分…最大 15 分）。 */
    fun retrySeconds(failures: Int): Long = backoff[failures.coerceIn(0, backoff.size - 1)]

    /** サーバーからの {"type":"inbox","last_id":n} を見分ける。 */
    fun isInbox(text: String): Boolean = Regex("^\\{\"type\":\"inbox\",\"last_id\":\\d+\\}$").matches(text.trim())

    fun mode(always: Boolean) = if (always) InboxMode.ALWAYS else InboxMode.EVERY_3_HOURS
}

class PushService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var failures = 0
    private var stopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, Words.get(R.string.push_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val notice =
            Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(Words.get(R.string.push_connected))
                .setOngoing(true)
                .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
        } else {
            startForeground(ID, notice)
        }
        connect()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int = START_STICKY

    private fun connect() {
        if (stopped) return
        val app = application as StoreApplication
        val token = app.vault.snapshot().token
        if (token == null) {
            stopSelf()
            return
        }
        val url = app.api.url("/v1/app/push").newBuilder().scheme("https").build().toString().replaceFirst("https://", "wss://")
        val request =
            Request.Builder().url(url)
                .header("Authorization", "Bearer $token")
                .header("X-Client", "android")
                .build()
        val client = app.api.client.newBuilder().pingInterval(30, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()
        socket =
            client.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(
                        webSocket: WebSocket,
                        response: Response,
                    ) {
                        failures = 0
                        InboxJobs.now(app)
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String,
                    ) {
                        if (PushPolicy.isInbox(text)) InboxJobs.now(app)
                    }

                    override fun onClosed(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) = retry()

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        if (response?.code == 401) {
                            stopSelf()
                            return
                        }
                        retry()
                    }
                },
            )
    }

    private fun retry() {
        if (stopped) return
        val wait = PushPolicy.retrySeconds(failures++)
        handler.postDelayed({ connect() }, wait * 1000)
    }

    override fun onDestroy() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        socket?.close(1000, null)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "push"
        private const val ID = 705

        /** 設定に合わせてサービスを始める・止める（「3 時間ごと」に戻したら止める）。 */
        fun apply(
            context: Context,
            mode: InboxMode,
            signedIn: Boolean,
        ) {
            val intent = Intent(context, PushService::class.java)
            if (PushPolicy.serviceWanted(mode, signedIn)) {
                context.startForegroundService(intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
