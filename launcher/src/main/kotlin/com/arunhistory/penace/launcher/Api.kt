package com.arunhistory.penace.launcher

import com.arunhistory.penace.shared.Words
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlin.random.Random

const val STORE_ORIGIN = "https://penaceoc.com"

/** ランチャーの版（MSIX の版と同じ）。サーバーへ X-Launcher-Version で送る。 */
const val LAUNCHER_VERSION = "1.0.0"

class ApiException(
    val status: Int,
    val code: String,
    message: String,
    val remainingAttempts: Int? = null,
    val reason: String? = null,
) : Exception(message)

data class SessionSnapshot(val token: String?, val identity: String?)

/** ログインの券の持ち主。identity は券の指紋（ユーザー ID ではない）。 */
interface Session {
    fun token(): String?

    fun identity(): String?

    fun invalidate(expected: String?)

    fun afterRotation() = Unit

    fun snapshot(): SessionSnapshot = SessionSnapshot(token(), identity())
}

@Serializable
data class NotificationSettings(
    val promo_inbox: Boolean = false,
    val crash_reports: Boolean = false,
    val marketing_email: Boolean = false,
)

object RetryPolicy {
    const val MAX = 3

    fun mayRetry(retry: Int) = retry < MAX

    /** 待ち時間（秒）にゆらぎを足す。最大 60 秒。 */
    fun millis(
        seconds: Long,
        random: Double,
    ): Long = (seconds.coerceIn(1, 60) * 1000 * (1.0 + random * 0.2)).toLong()
}

/** サーバー（/v1/…）との通信。Android の StoreApi と同じ決まり（X-Client: windows）。 */
class StoreApi(
    val session: Session,
    val origin: String = System.getProperty("penace.origin") ?: STORE_ORIGIN,
    private val client: HttpClient =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(15))
            .build(),
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val random: () -> Double = { Random.nextDouble() },
) {
    val json = Json { ignoreUnknownKeys = true }

    fun url(
        path: String,
        query: Map<String, String> = emptyMap(),
    ): URI {
        require(path.startsWith("/v1/") && !path.contains("..") && !path.contains("?"))
        val q =
            query.entries.joinToString("&") {
                URLEncoder.encode(it.key, Charsets.UTF_8) + "=" + URLEncoder.encode(it.value, Charsets.UTF_8)
            }
        return URI.create(origin + path + if (q.isEmpty()) "" else "?$q")
    }

    private fun failed() = Words.text("launcher.error.network")

    private fun relogin() = Words.text("launcher.error.relogin")

    private fun base(
        uri: URI,
        token: String?,
        app: String?,
    ): HttpRequest.Builder =
        HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).apply {
            if (token != null) header("Authorization", "Bearer $token")
            header("X-Client", "windows")
            header("X-Launcher-Version", LAUNCHER_VERSION)
            header("Accept", "application/json")
            if (app != null) header("X-Penace-App", app)
        }

    fun call(
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
        authenticated: Boolean = true,
        method: String? = null,
        retryTransient: Boolean = true,
        expectedIdentity: String? = null,
        app: String? = null,
    ): String {
        require(app == null || app.matches(Regex("[a-z0-9-]{1,64}")))
        val initial = if (authenticated) session.snapshot() else SessionSnapshot(null, null)
        if (expectedIdentity != null && (initial.identity != expectedIdentity || initial.token == null)) {
            throw ApiException(401, "unauthenticated", relogin())
        }
        var token = initial.token
        val owner = initial.identity
        var retry = 0
        var rotatedRetry = false
        while (true) {
            if (authenticated && session.identity() != owner) throw ApiException(401, "unauthenticated", relogin())
            val builder = base(url(path, query), token, app)
            val verb = method ?: if (body != null) "POST" else "GET"
            if (body != null) {
                builder.header("Content-Type", "application/json")
                builder.method(verb, HttpRequest.BodyPublishers.ofString(body))
            } else {
                builder.method(verb, HttpRequest.BodyPublishers.noBody())
            }
            val res =
                try {
                    client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
                } catch (e: java.io.IOException) {
                    throw ApiException(0, "offline", failed())
                }
            val text = res.body().orEmpty()
            val err = runCatching { json.decodeFromString<ErrorBody>(text).error }.getOrNull()
            if (res.statusCode() in 200..299) {
                if (res.statusCode() == 202 && err != null) throw ApiException(202, err.code, err.message)
                if (authenticated && session.identity() != owner) throw ApiException(401, "unauthenticated", relogin())
                return text
            }
            if (res.statusCode() == 401 && authenticated && err?.code == "token_rotated" && !rotatedRetry) {
                rotatedRetry = true
                session.afterRotation()
                val latest = session.snapshot()
                if (latest.token == null || latest.identity != owner) {
                    throw ApiException(401, "token_rotated", relogin())
                }
                token = latest.token
                continue
            }
            if (retryTransient && (res.statusCode() == 503 || res.statusCode() == 429) && RetryPolicy.mayRetry(retry)) {
                val seconds =
                    res.headers().firstValue("Retry-After").orElse(null)?.toLongOrNull()
                        ?: err?.retry_after ?: 5L
                retry++
                sleep(RetryPolicy.millis(seconds, random()))
                continue
            }
            if (res.statusCode() == 401 && authenticated && err?.code != "invalid_credentials") session.invalidate(token)
            throw ApiException(res.statusCode(), err?.code.orEmpty(), err?.message ?: failed(), err?.remaining_attempts, err?.reason)
        }
    }

    inline fun <reified T> get(
        path: String,
        query: Map<String, String> = emptyMap(),
    ): T = json.decodeFromString(call(path, query))

    inline fun <reified I, reified O> post(
        path: String,
        input: I,
    ): O = json.decodeFromString(call(path, body = json.encodeToString(input)))

    /** 認証つきのファイル（データの書き出しの zip）。512 MiB まで。 */
    fun bytes(
        path: String,
        limit: Long = 512L * 1024 * 1024,
    ): ByteArray {
        val snapshot = session.snapshot()
        val token = snapshot.token ?: throw ApiException(401, "unauthenticated", relogin())
        val res =
            try {
                client.send(base(url(path), token, null).GET().build(), HttpResponse.BodyHandlers.ofInputStream())
            } catch (e: java.io.IOException) {
                throw ApiException(0, "offline", failed())
            }
        if (res.statusCode() != 200) {
            res.body().close()
            throw ApiException(res.statusCode(), "", failed())
        }
        return res.body().use { input ->
            val data = input.readNBytes((limit + 1).toInt().coerceAtMost(Int.MAX_VALUE - 8))
            if (data.size > limit) throw ApiException(413, "too_large", failed())
            data
        }
    }

    /** 公開のファイル（アイコン・スクリーンショット）。/media だけ。 */
    fun media(url: String): ByteArray? {
        val full = if (url.startsWith("/")) origin + url else url
        if (!full.startsWith("$origin/media/")) return null
        return runCatching {
            val res =
                client.send(
                    HttpRequest.newBuilder(URI.create(full)).timeout(Duration.ofSeconds(30)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray(),
                )
            res.body().takeIf { res.statusCode() == 200 && it.size <= 8 * 1024 * 1024 }
        }.getOrNull()
    }

    /** ダウンロード（券の URL）。Range で続きから。 */
    fun download(
        url: String,
        from: Long,
    ): HttpResponse<java.io.InputStream> {
        val full = if (url.startsWith("/")) origin + url else url
        require(full.startsWith("$origin/"))
        val req =
            HttpRequest.newBuilder(URI.create(full)).timeout(Duration.ofMinutes(30)).GET().apply {
                header("X-Client", "windows")
                if (from > 0) header("Range", "bytes=$from-")
            }.build()
        return try {
            client.send(req, HttpResponse.BodyHandlers.ofInputStream())
        } catch (e: java.io.IOException) {
            throw ApiException(0, "offline", failed())
        }
    }
}
