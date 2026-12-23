package com.arunhistory.store

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.random.Random

const val STORE_ORIGIN = "https://penaceoc.com"

class ApiException(
    val status: Int,
    val code: String,
    message: String,
    val remainingAttempts: Int? = null,
    val priceJpy: Long? = null,
    val birthDate: String? = null,
    val reason: String? = null,
) : Exception(message)

data class SessionSnapshot(val token: String?, val identity: String?)

interface Session {
    fun token(): String?

    fun invalidate(expected: String?)

    fun identity(): String? = token()

    fun afterRotation(): String? = token()

    fun snapshot(): SessionSnapshot = SessionSnapshot(token(), identity())
}

class StoreApi(
    val session: Session,
    val origin: HttpUrl = STORE_ORIGIN.toHttpUrl(),
    val client: OkHttpClient =
        OkHttpClient.Builder().followRedirects(false)
            .followSslRedirects(false).build(),
    val sleep: (Long) -> Unit = Thread::sleep,
    val random: () -> Double = { Random.nextDouble() },
) {
    val json = Json { ignoreUnknownKeys = true }
    private val media = "application/json".toMediaType()

    fun url(
        path: String,
        query: Map<String, String> = emptyMap(),
    ): HttpUrl {
        require(path.startsWith("/v1/") && !path.contains(".."))
        val builder = origin.newBuilder().encodedPath(path).query(null)
        query.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build()
    }

    // 認証つきのファイル（データの書き出しの zip）。つなぎ直しはしない。
    fun bytes(
        path: String,
        expectedIdentity: String,
        limit: Long = 512L * 1024 * 1024,
    ): ByteArray {
        val snapshot = session.snapshot()
        if (snapshot.identity != expectedIdentity || snapshot.token == null) {
            throw ApiException(401, "unauthenticated", "ログインし直してください")
        }
        val req =
            Request.Builder().url(url(path))
                .header("Authorization", "Bearer ${snapshot.token}")
                .header("X-Client", "android")
                .header("X-Store-Version-Code", BuildConfig.VERSION_CODE.toString())
                .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val err = runCatching { json.decodeFromString<ErrorBody>(res.body?.string().orEmpty()).error }.getOrNull()
                throw ApiException(res.code, err?.code.orEmpty(), err?.message ?: "通信に失敗しました")
            }
            val body = res.body ?: throw ApiException(res.code, "", "通信に失敗しました")
            if (body.contentLength() > limit) throw ApiException(413, "too_large", "ファイルが大きすぎます")
            return body.bytes()
        }
    }

    fun call(
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
        authenticated: Boolean = true,
        allowAnySuccess: Boolean = false,
        retryTransient: Boolean = true,
        method: String? = null,
        expectedIdentity: String? = null,
        app: String? = null,
    ): String {
        require(app == null || app.matches(Regex("[a-z0-9-]{1,64}")))
        var retry = 0
        val initial = if (authenticated) session.snapshot() else SessionSnapshot(null, null)
        if (expectedIdentity != null &&
            (initial.identity != expectedIdentity || initial.token == null)
        ) {
            throw ApiException(401, "unauthenticated", "ログインし直してください")
        }
        var token = initial.token
        val owner = initial.identity
        var rotatedRetry = false
        while (true) {
            if (authenticated && session.identity() != owner) {
                throw ApiException(401, "unauthenticated", "ログインし直してください")
            }
            val req =
                Request.Builder().url(url(path, query)).apply {
                    if (token != null) header("Authorization", "Bearer $token")
                    header("X-Client", "android")
                    header("X-Store-Version-Code", BuildConfig.VERSION_CODE.toString())
                    if (app != null) header("X-Penace-App", app)
                    if (method != null) {
                        this.method(method, body?.toRequestBody(media))
                    } else if (body != null) {
                        post(body.toRequestBody(media))
                    }
                }.build()
            var wait: Long? = null
            var rotated = false
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (res.code == 202) {
                    val error = runCatching { json.decodeFromString<ErrorBody>(text).error }.getOrNull()
                    if (error != null) throw ApiException(res.code, error.code, error.message)
                }
                if (res.isSuccessful) {
                    if (authenticated && session.identity() != owner) {
                        throw ApiException(401, "unauthenticated", "ログインし直してください")
                    }
                    if (!authenticated && !allowAnySuccess && res.code != 200) {
                        throw ApiException(res.code, "", "通信に失敗しました")
                    }
                    return text
                }
                val err = runCatching { json.decodeFromString<ErrorBody>(text).error }.getOrNull()
                if (res.code == 401 && authenticated && err?.code == "token_rotated" && !rotatedRetry) {
                    rotated = true
                } else if (retryTransient &&
                    (res.code == 503 || res.code == 429) && StorePolicy.mayRetry(retry)
                ) {
                    val seconds =
                        res.header("Retry-After")?.toLongOrNull()
                            ?: err?.retry_after ?: 5L
                    wait = StorePolicy.retryMillis(seconds, random())
                } else {
                    if (res.code == 401 && authenticated &&
                        err?.code != "token_rotated" && err?.code != "invalid_credentials"
                    ) {
                        session.invalidate(token)
                    }
                    throw ApiException(
                        res.code,
                        err?.code.orEmpty(),
                        err?.message ?: "通信に失敗しました",
                        err?.remaining_attempts,
                        err?.price_jpy,
                        err?.birth_date,
                        err?.reason,
                    )
                }
            }
            if (rotated) {
                rotatedRetry = true
                session.afterRotation()
                val latest = session.snapshot()
                val next = latest.token
                if (next == null || latest.identity != owner) {
                    throw ApiException(401, "token_rotated", "ログインし直してください")
                }
                token = next
                continue
            }
            retry++
            sleep(checkNotNull(wait))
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

    fun exchange(input: TokenRequest): TokenResult = post("/v1/app/token", input)

    fun logout() {
        val token = session.token()
        try {
            call("/v1/app/session/logout", body = "{}")
        } finally {
            session.invalidate(token)
        }
    }

    fun apps(query: Map<String, String> = emptyMap()): Page<AppSummary> = get("/v1/apps", query + ("os" to "android"))

    // 個人向けの棚は公開ホームとは別に取得し、保存しない。
    fun agePopular(limit: Int = 10): List<AppSummary> {
        require(limit in 5..20)
        if (session.token() == null) return emptyList()
        val raw = call("/v1/me/age-popular", mapOf("platform" to "android", "limit" to limit.toString()))
        if (raw.isBlank()) return emptyList()
        return json.decodeFromString<Items<AppSummary>>(raw).items.takeIf { it.size >= 3 }.orEmpty()
    }

    fun homeMore(more: HomeMore): Page<AppSummary> {
        require(more.valid())
        return if (more.list == "featured") {
            Page(featured().featured)
        } else {
            apps(more.query())
        }
    }

    fun featured(): Featured {
        val data = get<Featured>("/v1/apps/featured", mapOf("os" to "android"))
        return Featured(
            data.featured.filter { "android" in it.platforms },
            data.new_arrivals.filter { "android" in it.platforms },
        )
    }

    fun detail(slug: String): AppDetail {
        require(slug.matches(Regex("[a-z0-9-]+")))
        return get("/v1/apps/$slug")
    }

    fun library(): List<LibraryItem> =
        get<Items<LibraryItem>>("/v1/library").items.filter {
                item ->
            item.builds.any { it.platform == "android" && it.status != "none" }
        }

    fun acquire(
        id: String,
        ageAck: Boolean = false,
        adultAttest: Boolean = false,
    ): Acquisition = post("/v1/acquire", AcquireRequest(id, ageAck, adultAttest))

    fun ticket(
        id: String,
        self: Boolean,
    ): Ticket =
        if (self) {
            json.decodeFromString(call("/v1/store-app/download", body = "{}"))
        } else {
            post("/v1/downloads", DownloadRequest(id))
        }

    fun completeDownload(ticketId: String) {
        call("/v1/downloads/complete", body = json.encodeToString(CompleteDownload(ticketId)))
    }

    fun preregistration(
        slug: String,
        input: PreregistrationChoice?,
    ) {
        require(slug.matches(Regex("[a-z0-9-]+")))
        call(
            "/v1/preregistrations/$slug",
            body = input?.let { json.encodeToString(it) },
            method = if (input == null) "DELETE" else "PUT",
        )
    }

    fun preregistrations(): Items<PreregistrationItem> = get("/v1/preregistrations")

    fun downloadUrl(value: String): HttpUrl {
        val url = origin.resolve(value) ?: error("券のURLが不正です")
        require(url.scheme == origin.scheme && url.host == origin.host && url.port == origin.port)
        require(url.username.isEmpty() && url.password.isEmpty() && url.encodedPath.startsWith("/dl/"))
        return url
    }
}
