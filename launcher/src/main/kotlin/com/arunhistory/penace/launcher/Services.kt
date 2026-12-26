package com.arunhistory.penace.launcher

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** 15 §6 と同じ符号（Android の ServiceCodes）。 */
object ServiceCodes {
    const val OK = 0
    const val NOT_SIGNED_IN = 1
    const val NOT_PENACE_APP = 2
    const val OFFLINE = 3
    const val NOT_ENTITLED = 4
    const val DISABLED = 5
    const val TOO_MANY = 6
    const val OTHER = 7
    const val NOT_FOUND = 10
    const val OUT_OF_RANGE = 11
    const val API_VERSION = 2
}

/** 起動の券（20 §9.3）：乱数 32 バイト。どのソフトか・どのプロセスかに結び付け、プロセスが終わったら消す。 */
class LaunchTokens(private val random: SecureRandom = SecureRandom()) {
    data class Holder(val slug: String, val pid: Long?)

    private val tokens = ConcurrentHashMap<String, Holder>()

    fun issue(slug: String): String {
        val raw = ByteArray(32).also(random::nextBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        tokens[token] = Holder(slug, null)
        return token
    }

    fun bind(
        token: String,
        pid: Long,
    ) {
        tokens.computeIfPresent(token) { _, h -> h.copy(pid = pid) }
    }

    fun revoke(token: String) {
        tokens.remove(token)
    }

    /** 券が無い・違う・終わったプロセスのもの → null。 */
    fun holder(
        header: String?,
        alive: (Long) -> Boolean = { pid -> ProcessHandle.of(pid).map { it.isAlive }.orElse(false) },
    ): Holder? {
        val token = header?.removePrefix("Penace ")?.takeIf { header.startsWith("Penace ") && it.length == 43 } ?: return null
        val match = tokens.entries.firstOrNull { MessageDigest.isEqual(it.key.toByteArray(), token.toByteArray()) } ?: return null
        val h = match.value
        if (h.pid != null && !alive(h.pid)) {
            tokens.remove(match.key)
            return null
        }
        return h
    }
}

/** ソフトの回数の上限（1 分 60 回）。 */
class RateLimit(private val perMinute: Int = 60) {
    private val hits = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(
        key: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        val q = hits.getOrPut(key) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - q.first() > 60_000) q.removeFirst()
            if (q.size >= perMinute) return false
            q.addLast(now)
            return true
        }
    }
}

data class Reply(val code: Int, val json: String? = null, val resolution: String? = null) {
    fun body(): String =
        buildJsonObject {
            put("code", code)
            put("json", json?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() } ?: JsonObject(emptyMap()))
            put("resolution", resolution?.let(::JsonPrimitive) ?: JsonNull)
        }.toString()
}

/** サーバーへの中継（ランチャーのセッションで呼び、X-Penace-App でどのソフトの分かを伝える。20 §9.4）。 */
interface ServiceBackend {
    fun signedIn(): Boolean

    fun enabled(): Boolean

    fun accountToken(
        slug: String,
        scope: String,
    ): String

    fun license(slug: String): String?

    fun checkUpdate(slug: String): String

    fun keys(): String?

    fun post(
        path: String,
        body: String,
        slug: String,
    ): String

    fun get(
        path: String,
        slug: String,
        query: Map<String, String> = emptyMap(),
    ): String

    fun crash(
        slug: String,
        body: String,
    )

    fun launchFromOther(slug: String)

    /** 画面を前に出す（link があれば開く）。 */
    fun open(link: String?)
}

/** penaceoc:// は 2 つだけ（23 §2.3）：penaceoc://app/{slug} と penaceoc://library。ほかは無視。 */
object DeepLink {
    sealed interface Target

    data class App(val slug: String) : Target

    data object Library : Target

    fun parse(value: String): Target? {
        if (value.length > 200) return null
        if (value == "penaceoc://library" || value == "penaceoc://library/") return Library
        val m = Regex("penaceoc://app/([a-z0-9-]{1,64})/?").matchEntire(value) ?: return null
        return App(m.groupValues[1])
    }
}

/**
 * 20 §9.3：127.0.0.1 のランダムなポートで待ち受ける（ほかの所には bind しない）。
 * 応答は常に 200 で {"code","json","resolution"}。/launcher/launch はランチャー同士だけ（launcher.secret）。
 */
class LocalServices(
    private val backend: ServiceBackend,
    val tokens: LaunchTokens,
    private val dir: File,
    private val limit: RateLimit = RateLimit(),
) {
    private var server: HttpServer? = null
    val port: Int get() = server?.address?.port ?: 0
    private val key = Regex("[a-z0-9_.-]{1,64}")

    fun start() {
        val s = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 16)
        s.executor = Executors.newFixedThreadPool(2)
        s.createContext("/") { ex -> runCatching { handle(ex) }.onFailure { runCatching { send(ex, 500, "{}") } } }
        s.start()
        server = s
        val secret = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))
        AtomicFile.write(File(dir, "launcher.port"), "${s.address.port}\n$secret".toByteArray())
        this.secret = secret
    }

    @Volatile private var secret: String = ""

    fun stop() = server?.stop(0)

    private fun send(
        ex: HttpExchange,
        status: Int,
        text: String,
    ) {
        val bytes = text.toByteArray()
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.responseHeaders.add("Cache-Control", "no-store")
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun body(ex: HttpExchange): String {
        val bytes = ex.requestBody.readNBytes(64 * 1024 + 1)
        require(bytes.size <= 64 * 1024)
        return bytes.toString(Charsets.UTF_8)
    }

    private fun handle(ex: HttpExchange) {
        // ブラウザからの呼び出し（Origin 付き）は受けない。
        if (ex.requestHeaders.getFirst("Origin") != null || !ex.remoteAddress.address.isLoopbackAddress) {
            send(ex, 403, "{}")
            return
        }
        val path = ex.requestURI.rawPath
        if (path == "/launcher/launch" && ex.requestMethod == "POST") {
            val given = ex.requestHeaders.getFirst("X-Launcher-Secret").orEmpty()
            if (!MessageDigest.isEqual(given.toByteArray(), secret.toByteArray()) || secret.isEmpty()) {
                send(ex, 401, "{}")
                return
            }
            val obj = runCatching { Json.parseToJsonElement(body(ex)).jsonObject }.getOrNull()
            val slug = obj?.get("slug")?.jsonPrimitive?.content
            val link = obj?.get("link")?.jsonPrimitive?.content
            when {
                slug != null && slug.matches(Regex("[a-z0-9-]{1,64}")) -> backend.launchFromOther(slug)
                link != null && DeepLink.parse(link) != null -> backend.open(link)
                obj?.get("show") != null -> backend.open(null)
                else -> {
                    send(ex, 400, "{}")
                    return
                }
            }
            send(ex, 200, "{}")
            return
        }
        if (!path.startsWith("/services/v1/")) {
            send(ex, 404, "{}")
            return
        }
        val holder = tokens.holder(ex.requestHeaders.getFirst("Authorization"))
        if (holder == null) {
            send(ex, 401, "{}")
            return
        }
        if (!limit.allow(holder.slug)) {
            send(ex, 200, Reply(ServiceCodes.TOO_MANY).body())
            return
        }
        val reply = route(ex.requestMethod, path.removePrefix("/services/v1"), holder.slug, ex)
        send(ex, 200, reply.body())
    }

    private fun store(slug: String) = "penaceoc://app/$slug"

    private fun route(
        method: String,
        path: String,
        slug: String,
        ex: HttpExchange,
    ): Reply {
        if (path == "/api-version" && method == "GET") return Reply(ServiceCodes.OK, """{"api_version":${ServiceCodes.API_VERSION}}""")
        if (!backend.enabled()) return Reply(ServiceCodes.DISABLED)
        return try {
            when {
                path == "/keys" && method == "GET" -> backend.keys()?.let { Reply(ServiceCodes.OK, it) } ?: Reply(ServiceCodes.OFFLINE)
                path == "/check-update" && method == "POST" -> {
                    val raw = backend.checkUpdate(slug)
                    val available =
                        runCatching {
                            Json.parseToJsonElement(raw).jsonObject["update_available"]?.jsonPrimitive?.content == "true"
                        }.getOrDefault(false)
                    Reply(ServiceCodes.OK, raw, if (available) store(slug) else null)
                }
                !backend.signedIn() -> Reply(ServiceCodes.NOT_SIGNED_IN, resolution = "penaceoc://library")
                path == "/account-token" && method == "POST" -> {
                    val scope = runCatching { Json.parseToJsonElement(body(ex)).jsonObject["scope"]?.jsonPrimitive?.content }.getOrNull() ?: "id"
                    if (scope !in setOf("id", "profile")) return Reply(ServiceCodes.OUT_OF_RANGE)
                    Reply(ServiceCodes.OK, backend.accountToken(slug, scope))
                }
                path == "/license" && method == "POST" ->
                    backend.license(slug)?.let { Reply(ServiceCodes.OK, it) } ?: Reply(ServiceCodes.NOT_ENTITLED, resolution = store(slug))
                path == "/achievements" && method == "GET" -> Reply(ServiceCodes.OK, backend.get("/v1/games/$slug/achievements", slug))
                path.startsWith("/achievements/") && path.endsWith("/unlock") && method == "POST" -> {
                    val k = path.removePrefix("/achievements/").removeSuffix("/unlock")
                    if (!key.matches(k)) return Reply(ServiceCodes.NOT_FOUND)
                    Reply(ServiceCodes.OK, backend.post("/v1/games/$slug/achievements/$k/unlock", "{}", slug))
                }
                path.startsWith("/leaderboards/") && path.endsWith("/scores") && method == "POST" -> {
                    val k = path.removePrefix("/leaderboards/").removeSuffix("/scores")
                    if (!key.matches(k)) return Reply(ServiceCodes.NOT_FOUND)
                    val score =
                        runCatching { Json.parseToJsonElement(body(ex)).jsonObject["score"]?.jsonPrimitive?.longOrNull }.getOrNull()
                            ?: return Reply(ServiceCodes.OUT_OF_RANGE)
                    Reply(ServiceCodes.OK, backend.post("/v1/games/$slug/leaderboards/$k/scores", """{"score":$score}""", slug))
                }
                path.startsWith("/leaderboards/") && method == "GET" -> {
                    val k = path.removePrefix("/leaderboards/")
                    if (!key.matches(k)) return Reply(ServiceCodes.NOT_FOUND)
                    val scope = queryParam(ex, "scope")?.takeIf { it in setOf("global", "friends", "around") } ?: "global"
                    Reply(ServiceCodes.OK, backend.get("/v1/games/$slug/leaderboards/$k", slug, mapOf("scope" to scope)))
                }
                path == "/crash" && method == "POST" -> {
                    backend.crash(slug, body(ex))
                    Reply(ServiceCodes.OK)
                }
                else -> Reply(ServiceCodes.NOT_FOUND)
            }
        } catch (e: ApiException) {
            when {
                e.status == 0 -> Reply(ServiceCodes.OFFLINE)
                e.status == 401 -> Reply(ServiceCodes.NOT_SIGNED_IN, resolution = "penaceoc://library")
                e.status == 403 || e.code == "not_entitled" -> Reply(ServiceCodes.NOT_ENTITLED, resolution = store(slug))
                e.status == 404 -> Reply(ServiceCodes.NOT_FOUND)
                e.status == 429 -> Reply(ServiceCodes.TOO_MANY)
                else -> Reply(ServiceCodes.OTHER)
            }
        } catch (_: IllegalArgumentException) {
            Reply(ServiceCodes.OUT_OF_RANGE)
        }
    }

    private fun queryParam(
        ex: HttpExchange,
        name: String,
    ): String? =
        ex.requestURI.rawQuery?.split('&')?.firstNotNullOfOrNull {
            val (k, v) = it.split('=', limit = 2).let { p -> p[0] to p.getOrElse(1) { "" } }
            if (k == name) java.net.URLDecoder.decode(v, Charsets.UTF_8) else null
        }

    companion object {
        /** 2 つ目のランチャーから 1 つ目に「起動して」と頼む（20 §3.6）。 */
        fun forward(
            dir: File,
            body: String,
        ): Boolean =
            runCatching {
                val (port, secret) = File(dir, "launcher.port").readLines().let { it[0].toInt() to it[1] }
                val req =
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:$port/launcher/launch"))
                        .header("X-Launcher-Secret", secret)
                        .header("Content-Type", "application/json")
                        .POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build()
                java.net.http.HttpClient.newBuilder().proxy(java.net.http.HttpClient.Builder.NO_PROXY).build()
                    .send(req, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode() == 200
            }.getOrDefault(false)
    }
}

/** check-update の答え（Android の UpdateCheck と同じ形）。 */
object UpdateCheck {
    fun json(
        installed: Long,
        latest: Long?,
        minimum: Long?,
    ): String =
        buildJsonObject {
            put("installed_version_code", installed)
            put("latest_version_code", latest?.let(::JsonPrimitive) ?: JsonNull as JsonElement)
            put("update_available", latest != null && latest > installed)
            put("update_required", minimum != null && minimum > installed)
        }.toString()
}
