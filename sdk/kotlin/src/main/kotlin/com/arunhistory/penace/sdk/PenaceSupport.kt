package com.arunhistory.penace.sdk

import android.content.Context
import android.content.Intent
import android.net.Uri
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
 * 20 §9.7：落ちたときの記録を端末に残し、次の起動でストアアプリ経由で送る。
 * 記録は 1 件だけ（新しいもので上書き）。中身は種類・場所・版だけで、個人の情報は入れない。
 */
object PenaceCrash {
    internal fun file(dir: File) = File(dir, "penace-crash.json")

    internal fun record(
        dir: File,
        error: Throwable,
        version: String,
        nowSec: Long,
    ) {
        val top = error.stackTrace.take(30).joinToString("\\n") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        val type = error.javaClass.name.replace("\"", "")
        val text = """{"kind":"crash","type":"$type","stack":"${top.replace("\"", "")}","version":"${version.replace("\"", "")}","at":$nowSec}"""
        file(dir).writeText(text)
    }

    /** アプリの起動のときに呼ぶ。落ちたら記録し、前の記録があれば送る。 */
    fun install(
        context: Context,
        version: String,
    ) {
        val dir = context.filesDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(dir, error, version, System.currentTimeMillis() / 1000) }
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
}
