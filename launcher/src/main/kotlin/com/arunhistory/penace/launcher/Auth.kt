package com.arunhistory.penace.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.ZoneId

/** 14 アプリ内ログインの決まり（Android の AuthPolicy と同じ）。 */
object AuthPolicy {
    const val ROTATION_MS = 86_400_000L
    const val RESEND_MS = 60_000L

    fun due(
        now: Long,
        last: Long,
    ): Boolean = last <= 0 || now < last || now - last >= ROTATION_MS

    fun code(value: String): Boolean = value.matches(Regex("[0-9]{6}"))

    fun factor(value: String): Boolean = code(value) || value.matches(Regex("[0-9]{8}"))

    fun email(value: String): Boolean = value.length <= 254 && value.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))

    fun password(value: String): Boolean = value.codePointCount(0, value.length) in 10..128

    fun factorFields(
        value: String,
        reset: Boolean,
    ): Map<String, String> {
        if (reset && value.isEmpty()) return emptyMap()
        require(factor(value))
        val key =
            when {
                value.length == 8 -> "recovery_code"
                reset -> "totp_code"
                else -> "code"
            }
        return mapOf(key to value)
    }

    fun questionValid(
        question: String,
        answer: String,
    ): Boolean {
        val text = java.text.Normalizer.normalize(answer, java.text.Normalizer.Form.NFKC).filterNot { it.isWhitespace() }
        return question.isNotBlank() && question.codePointCount(0, question.length) in 5..60 &&
            text.codePointCount(0, text.length) in 4..60
    }

    fun age(
        birth: String,
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Tokyo")),
    ): Int? {
        val date = runCatching { LocalDate.parse(birth) }.getOrNull() ?: return null
        if (date.year < 1900 || !date.isBefore(today)) return null
        val before = today.monthValue < date.monthValue || (today.monthValue == date.monthValue && today.dayOfMonth < date.dayOfMonth)
        return (today.year - date.year - if (before) 1 else 0).takeIf { it in 0..120 }
    }

    fun profileValid(
        input: ProfileRequest,
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Tokyo")),
    ): Boolean {
        val age = age(input.birth_date, today) ?: return false
        return input.gender in setOf("male", "female", "other", "none") && (age >= 18 || input.guardian_consent)
    }
}

@Serializable
data class ProfileRequest(val birth_date: String, val gender: String, val guardian_consent: Boolean)

@Serializable
data class NativeChallenge(
    val challenge_id: String,
    val purpose: String = "",
    val email_hint: String? = null,
    val method: String? = null,
)

@Serializable
data class NativeGrant(val token: String, val expires_at: String)

@Serializable
data class VerifiedMe(val me: Me)

@Serializable
data class SignupRequest(
    val email: String,
    val password: String,
    val display_name: String,
    val birth_date: String,
    val gender: String,
    val guardian_consent: Boolean,
    val consents: List<String>,
    val marketing_email: Boolean,
    val device_key: String,
    val device_label: String,
    val platform: String = "windows",
    val secret_question: String? = null,
    val secret_answer: String? = null,
    val promo_inbox: Boolean? = null,
    val crash_reports: Boolean? = null,
)

@Serializable
data class LegalDoc(
    val document_id: String,
    val kind: String,
    val version: String,
    val body_md: String,
    val published_at: String,
    val requires_consent: Boolean,
)

@Serializable
data class ConsentRequest(val document_ids: List<String>)

sealed interface LoginOutcome {
    data class SignedIn(val me: Me) : LoginOutcome

    data class Challenge(val value: NativeChallenge) : LoginOutcome
}

/** ランチャーのログイン。端末名は送らない（サーバーも Windows の PC 名・機種名は集めない）。 */
class AuthApi(
    private val api: StoreApi,
    private val vault: Vault,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val device = mapOf("device_label" to "Windows", "platform" to "windows")

    private fun publicCall(
        path: String,
        body: Map<String, String>,
    ): String = api.call(path, body = api.json.encodeToString(body), authenticated = false, retryTransient = false)

    private fun save(raw: String): Me {
        val grant = api.json.decodeFromString<TokenResult>(raw)
        require(grant.token.isNotBlank())
        vault.saveToken(grant.token, now())
        return grant.me
    }

    private fun outcome(raw: String): LoginOutcome =
        if (api.json.decodeFromString<JsonObject>(raw)["token"]?.jsonPrimitive?.contentOrNull != null) {
            LoginOutcome.SignedIn(save(raw))
        } else {
            LoginOutcome.Challenge(api.json.decodeFromString<NativeChallenge>(raw))
        }

    fun login(
        email: String,
        password: String,
    ): LoginOutcome =
        outcome(
            publicCall(
                "/v1/app/auth/login",
                mapOf("email" to email, "password" to password, "device_key" to vault.deviceKey()) + device,
            ),
        )

    fun verifyFactor(
        id: String,
        value: String,
    ): Me =
        save(
            publicCall(
                "/v1/app/auth/login/totp",
                mapOf("challenge_id" to id, "device_key" to vault.deviceKey(), "platform" to "windows") + AuthPolicy.factorFields(value, false),
            ),
        )

    fun verifyLogin(
        id: String,
        code: String,
    ): Me {
        require(AuthPolicy.code(code))
        return save(
            publicCall(
                "/v1/app/auth/login/verify",
                mapOf("challenge_id" to id, "code" to code, "device_key" to vault.deviceKey(), "platform" to "windows"),
            ),
        )
    }

    fun signup(input: SignupRequest): Me =
        save(
            api.call("/v1/app/auth/signup", body = api.json.encodeToString(input), authenticated = false, retryTransient = false),
        )

    fun verifyEmail(code: String): Me {
        require(AuthPolicy.code(code))
        return api.post<Map<String, String>, VerifiedMe>("/v1/app/auth/verify-email", mapOf("code" to code)).me
    }

    fun resendEmail() {
        api.call("/v1/app/auth/verify-email/resend", body = "{}", retryTransient = false)
    }

    fun resetRequest(email: String): NativeChallenge =
        api.json.decodeFromString(publicCall("/v1/app/auth/reset/request", mapOf("email" to email, "device_key" to vault.deviceKey())))

    fun resetConfirm(
        id: String,
        code: String,
        password: String,
        factor: String,
    ): Me {
        require(AuthPolicy.code(code) && AuthPolicy.password(password))
        return save(
            publicCall(
                "/v1/app/auth/reset/confirm",
                mapOf("challenge_id" to id, "code" to code, "new_password" to password, "device_key" to vault.deviceKey()) +
                    device + AuthPolicy.factorFields(factor, true),
            ),
        )
    }

    fun profile(input: ProfileRequest): Me = api.post("/v1/me/profile", input)

    fun legal(kind: String): LegalDoc {
        require(kind.matches(Regex("[a-z_]{2,32}")))
        return api.json.decodeFromString(api.call("/v1/legal/$kind", authenticated = false))
    }

    fun consent(ids: List<String>): Me = api.post("/v1/me/consents", ConsentRequest(ids))

    fun me(): Me = api.get("/v1/me")

    /** 1 日 1 回、券を新しくする（使っている限りログインは続く）。 */
    fun refreshIfDue() {
        val old = vault.token() ?: return
        if (!AuthPolicy.due(now(), vault.rotatedAt())) return
        val grant = api.json.decodeFromString<NativeGrant>(api.call("/v1/app/session/refresh", body = "", retryTransient = false))
        vault.replaceToken(old, grant.token, now())
    }
}
