package com.arunhistory.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant

// 15 §6〜§7・20 §9.2・24 §6.2：PenACE サービスの中身（Android の部品から分けて試験する）。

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
    const val API_VERSION = 4
}

@Serializable
data class RegistryApp(val `package`: String, val slug: String, val signers: List<String> = emptyList())

@Serializable
data class Registry(val apps: List<RegistryApp> = emptyList())

/** 呼んだアプリの確かめ（15 §6.2）。packages は UID の全部、hasCert は指紋（SHA-256 のバイト列）の一致。 */
object CallerCheck {
    fun verify(
        packages: List<String>,
        registry: Registry,
        storePackage: String,
        hasCert: (String, ByteArray) -> Boolean,
    ): RegistryApp? {
        if (packages.isEmpty() || storePackage in packages) return null
        val apps = packages.map { pkg -> registry.apps.firstOrNull { it.`package` == pkg } ?: return null }
        val ok =
            apps.all { app ->
                app.signers.any {
                        hex ->
                    hex.matches(Regex("[0-9a-f]{64}")) && hasCert(app.`package`, hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
                }
            }
        return if (ok) apps.first() else null
    }
}

/** 1 つのアプリ（UID）から 1 分に 60 回まで。超えたら次の 1 分の始まりまでの秒を返す。 */
class CallLimit(private val perMinute: Int = 60) {
    private val counts = HashMap<Int, Pair<Long, Int>>()

    @Synchronized
    fun take(
        uid: Int,
        nowMs: Long,
    ): Long? {
        val minute = nowMs / 60_000
        val (seen, count) = counts[uid] ?: (minute to 0)
        val used = if (seen == minute) count else 0
        if (used >= perMinute) return (minute + 1) * 60 - nowMs / 1000
        counts[uid] = minute to used + 1
        return null
    }
}

/** サーバーの答え → code（15 §6.1・20 §9.2）。 */
object ServiceErrors {
    fun code(
        status: Int,
        error: String,
    ): Int =
        when {
            status == 401 -> ServiceCodes.NOT_SIGNED_IN
            error == "not_entitled" -> ServiceCodes.NOT_ENTITLED
            error == "services_unavailable" -> ServiceCodes.DISABLED
            status == 429 -> ServiceCodes.TOO_MANY
            error == "out_of_range" -> ServiceCodes.OUT_OF_RANGE
            error == "not_found" || error == "unknown_app" -> ServiceCodes.NOT_FOUND
            status == 0 || status >= 500 -> ServiceCodes.OFFLINE
            else -> ServiceCodes.OTHER
        }

    fun json(
        code: Int,
        error: String,
        retryAfter: Long?,
    ): String =
        when (code) {
            ServiceCodes.TOO_MANY -> buildJsonObject { put("retry_after_sec", retryAfter ?: 60) }.toString()
            ServiceCodes.OTHER -> buildJsonObject { put("reason", error.ifEmpty { "failed" }) }.toString()
            else -> "{}"
        }
}

/** 券の覚え方：アカウントの券は exp まで 60 秒以上、ライセンスは 1 日以上残っていれば同じものを返す。 */
class TokenCache(private val json: Json = Json { ignoreUnknownKeys = true }) {
    private val items = HashMap<String, Pair<String, Instant>>()

    @Synchronized
    fun get(
        key: String,
        now: Instant,
        margin: Long,
    ): String? = items[key]?.takeIf { it.second.minusSeconds(margin).isAfter(now) }?.first

    @Synchronized
    fun put(
        key: String,
        raw: String,
    ) {
        val expires = json.decodeFromString<JsonObject>(raw)["expires_at"]?.jsonPrimitive?.content ?: return
        items[key] = raw to Instant.parse(expires)
    }

    @Synchronized
    fun clear() = items.clear()

    companion object {
        const val ACCOUNT_MARGIN = 60L
        const val LICENSE_MARGIN = 86_400L
    }
}

/** 更新の確認（15 §6.6）の答え。 */
object UpdateCheck {
    fun json(
        installed: Long,
        latest: Long?,
        minimum: Long?,
    ): String =
        buildJsonObject {
            put("installed_version_code", installed)
            put("latest_version_code", latest)
            put("update_available", latest != null && latest > installed)
            put("update_required", minimum != null && minimum > installed)
        }.toString()

    fun available(raw: String) = Json.decodeFromString<JsonObject>(raw)["update_available"]?.jsonPrimitive?.content == "true"
}

/** 入力の形（AIDL から来る文字はそのまま信じない）。 */
object ServiceInput {
    fun scope(value: String?) = value.takeIf { it == "id" || it == "profile" }

    fun key(value: String?) = value?.takeIf { it.matches(Regex("[a-z0-9_]{1,64}")) }

    fun boardScope(value: String?) = value.takeIf { it == "top" || it == "around_me" }

    fun skus(value: String?): List<String>? =
        value?.split(',')?.filter { it.isNotEmpty() }?.takeIf {
                list ->
            list.size <= 50 && list.all { it.matches(Regex("[a-z0-9_.-]{1,64}")) }
        }

    fun currency(value: String?) = value?.takeIf { it.matches(Regex("[a-z0-9_]{1,32}")) }

    fun requestId(value: String?) = value?.takeIf { it.matches(Regex("[A-Za-z0-9-]{8,64}")) }

    fun crash(value: String?): JsonObject? =
        value?.takeIf { it.length <= 64 * 1024 }?.let { runCatching { Json.decodeFromString<JsonObject>(it) }.getOrNull() }

    fun amount(value: Long) = value.takeIf { it in 1..9_000_000_000_000_000_000 }

    fun score(raw: JsonObject): Long? = raw["score"]?.jsonPrimitive?.longOrNull
}
