package com.arunhistory.penace.sdk

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/** 20 §12：ゲームの中から、ストアアプリの問い合わせ画面を開く（対象アプリの slug と版つき）。 */
object PenaceSupport {
    /** ストアアプリが受ける形：astore://support/<slug>?version=<版>。 */
    fun inquiryUri(
        slug: String,
        version: String,
    ): String {
        require(slug.matches(Regex("[a-z0-9-]{1,64}")) && version.length in 1..40)
        return "astore://support/$slug?version=" + java.net.URLEncoder.encode(version, "UTF-8").replace("+", "%20")
    }

    fun inquiryIntent(
        slug: String,
        version: String,
    ): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(inquiryUri(slug, version)))
            .setPackage(PenaceServices.STORE_PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openInquiry(
        context: Context,
        slug: String,
        version: String,
    ): Boolean = runCatching { context.startActivity(inquiryIntent(slug, version)) }.isSuccess
}

/**
 * 20 §9.7：落ちたときの記録を端末に残し、次の起動でストアアプリ経由で送る（その場では送らない）。
 * 送る中身は版・OS・機種・メッセージ（200 文字）・スタック（20000 文字）・日時だけ。slug はストアアプリが付ける。
 * 送るかどうかは本人の「クラッシュレポートを送る」の設定でサーバーが決める。
 */
object PenaceCrash {
    internal fun file(dir: File) = File(dir, "penace-crash.json")

    internal fun body(
        error: Throwable,
        versionCode: Long,
        os: String,
        model: String?,
        occurredAt: java.time.Instant,
    ): String {
        val stack =
            buildString {
                var current: Throwable? = error
                var depth = 0
                while (current != null && depth < 5) {
                    if (depth > 0) append("Caused by: ")
                    append(current.javaClass.name).append('\n')
                    current.stackTrace.take(60).forEach { append("  at ").append(it.className).append('.').append(it.methodName).append(':').append(it.lineNumber).append('\n') }
                    current = current.cause
                    depth++
                }
            }.take(20_000)
        val values =
            buildJsonObject {
                put("version_code", versionCode)
                put("os", os.take(40))
                model?.let { put("model", it.take(60)) }
                put("message", (error.message ?: error.javaClass.simpleName).take(200))
                put("stack", stack)
                put("occurred_at", occurredAt.toString())
            }
        return values.toString()
    }

    /** アプリの起動のときに呼ぶ。捕まえていない例外を記録する（前の処理にも渡す）。 */
    fun install(
        context: Context,
        versionCode: Long,
    ) {
        val dir = context.filesDir
        val os = "android " + android.os.Build.VERSION.RELEASE
        val model = android.os.Build.MODEL
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(dir).writeText(body(error, versionCode, os, model, java.time.Instant.now())) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** 前の起動の記録があれば送り、送れたら消す。send は Connection.reportCrash。 */
    suspend fun sendPending(
        dir: File,
        send: suspend (String) -> PenaceResult<Unit>,
    ): Boolean {
        val pending = file(dir).takeIf { it.exists() } ?: return false
        val ok = send(pending.readText()) is PenaceResult.Ok
        if (ok) pending.delete()
        return ok
    }

    suspend fun sendPending(
        context: Context,
        connection: Connection,
    ) = sendPending(context.filesDir) { connection.reportCrash(it) }

    /** Godot など、中身をほかで作ったものをそのまま送る。 */
    suspend fun sendRaw(
        connection: Connection,
        json: String,
    ) = connection.reportCrash(json)
}
