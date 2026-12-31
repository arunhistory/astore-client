package com.arunhistory.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64

interface NativeSession : Session {
    fun deviceKey(): String

    fun rotatedAt(): Long

    fun saveToken(
        value: String,
        at: Long,
    )

    fun replaceToken(
        expected: String,
        value: String,
        at: Long,
    ): Boolean

    fun <T> rotating(action: () -> T): T
}

object AuthPolicy {
    const val ROTATION_MS = 86_400_000L
    const val RESEND_MS = 60_000L

    fun deviceKey(existing: String?): String =
        existing?.also {
            require(it.length == 43 && it.matches(Regex("[A-Za-z0-9_-]{43}")))
            require(Base64.getUrlDecoder().decode(it).size == 32)
        } ?: Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))

    fun fingerprint(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun due(
        now: Long,
        last: Long,
    ): Boolean = last <= 0 || now < last || now - last >= ROTATION_MS

    fun resendReady(
        now: Long,
        sent: Long,
    ): Boolean = now >= sent && now - sent >= RESEND_MS

    fun code(value: String): Boolean = value.matches(Regex("[0-9]{6}"))

    /** 形だけの確認（細かい判定はサーバー）。前後の空白は呼ぶ側で落とす。 */
    fun email(value: String): Boolean = value.length <= 254 && value.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))

    fun factor(value: String): Boolean = code(value) || value.matches(Regex("[0-9]{8}"))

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
        val text = java.text.Normalizer.normalize(answer, java.text.Normalizer.Form.NFKC)
        val normalized = text.filterNot { it.isWhitespace() }
        return question.isNotBlank() && question.codePointCount(0, question.length) in 5..60 &&
            normalized.codePointCount(0, normalized.length) in 4..60
    }

    fun password(value: String): Boolean = value.codePointCount(0, value.length) in 10..128

    /** 新しいパスワードの欄の下に出す案内。押せない理由を必ず見せる（何も出さないと「二段階認証の欄のせい」に見える）。 */
    fun newPasswordHint(
        value: String,
        confirmation: String,
    ): String {
        val n = value.codePointCount(0, value.length)
        return when {
            n < 10 -> Words.get(R.string.pw_short, n)
            n > 128 -> Words.get(R.string.pw_long, n)
            confirmation.isEmpty() -> Words.get(R.string.pw_confirm_empty)
            value != confirmation -> Words.get(R.string.pw_confirm_differs)
            else -> Words.get(R.string.pw_ok)
        }
    }

    fun age(
        birth: String,
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Tokyo")),
    ): Int? {
        val date = runCatching { LocalDate.parse(birth) }.getOrNull() ?: return null
        if (date.year < 1900 || !date.isBefore(today)) return null
        val n =
            today.year - date.year -
                if (today.monthValue < date.monthValue ||
                    (today.monthValue == date.monthValue && today.dayOfMonth < date.dayOfMonth)
                ) {
                    1
                } else {
                    0
                }
        return n.takeIf { it in 0..120 }
    }

    fun profileValid(
        input: ProfileRequest,
        today: LocalDate = LocalDate.now(ZoneId.of("Asia/Tokyo")),
    ): Boolean {
        val age = age(input.birth_date, today) ?: return false
        return input.gender in setOf("male", "female", "other", "none") &&
            (age >= 18 || input.guardian_consent)
    }

    fun signedInScreen(
        me: Me,
        signup: Boolean,
    ): Screen =
        when {
            signup -> Screen.CODE
            me.profile_required -> Screen.PROFILE
            else -> Screen.HOME
        }

    fun loginScreen(result: LoginOutcome): Screen =
        when (result) {
            is LoginOutcome.SignedIn -> signedInScreen(result.me, false)
            is LoginOutcome.Challenge ->
                if (result.value.purpose == InitialPassword.PURPOSE) Screen.INITIAL_PASSWORD else Screen.CODE
        }

    fun signupIds(model: ConsentModel): List<String>? =
        if (model.kinds.toSet() == setOf("terms", "privacy") && model.canSubmit) {
            model.kinds.map { requireNotNull(model.views[it]).doc.document_id }
        } else {
            null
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
    val secret_question: String? = null,
    val secret_answer: String? = null,
    val promo_inbox: Boolean? = null,
    val crash_reports: Boolean? = null,
    val model: String? = null,
    val os_version: String? = null,
)

sealed interface LoginOutcome {
    data class SignedIn(val me: Me) : LoginOutcome

    data class Challenge(val value: NativeChallenge) : LoginOutcome
}

class NativeAuthApi(
    private val api: StoreApi,
    private val vault: NativeSession,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private fun publicCall(
        path: String,
        body: String,
    ): String = api.call(path, body = body, authenticated = false, allowAnySuccess = true, retryTransient = false)

    private fun payload(values: Map<String, String>): String = api.json.encodeToString(values)

    private fun loginResult(raw: String): LoginOutcome {
        val objectValue = api.json.decodeFromString<JsonObject>(raw)
        return if (objectValue["token"]?.jsonPrimitive?.contentOrNull != null) {
            LoginOutcome.SignedIn(save(raw))
        } else {
            LoginOutcome.Challenge(api.json.decodeFromString<NativeChallenge>(raw))
        }
    }

    private fun save(raw: String): Me {
        val grant = api.json.decodeFromString<TokenResult>(raw)
        require(grant.token.isNotBlank())
        vault.saveToken(grant.token, now())
        return grant.me
    }

    fun login(
        email: String,
        password: String,
        label: String,
        device: Map<String, String> = emptyMap(),
    ): LoginOutcome =
        loginResult(
            publicCall(
                "/v1/app/auth/login",
                payload(
                    mapOf(
                        "email" to email,
                        "password" to password,
                        "device_key" to vault.deviceKey(),
                        "device_label" to label,
                    ) + device.filterKeys { it == "model" || it == "os_version" },
                ),
            ),
        )

    fun verifyFactor(
        id: String,
        value: String,
    ): Me {
        val fields = mapOf("challenge_id" to id, "device_key" to vault.deviceKey())
        return save(
            publicCall(
                "/v1/app/auth/login/totp",
                payload(fields + AuthPolicy.factorFields(value, reset = false)),
            ),
        )
    }

    fun verifyLogin(
        id: String,
        code: String,
    ): Me {
        require(AuthPolicy.code(code))
        return save(
            publicCall(
                "/v1/app/auth/login/verify",
                payload(
                    mapOf(
                        "challenge_id" to id,
                        "code" to code,
                        "device_key" to vault.deviceKey(),
                    ),
                ),
            ),
        )
    }

    fun initialPassword(
        id: String,
        password: String,
        email: String,
    ): Me {
        require(AuthPolicy.password(password))
        val fields = mapOf("challenge_id" to id, "new_password" to password, "device_key" to vault.deviceKey())
        return save(
            publicCall(
                "/v1/app/auth/login/initial-password",
                payload(if (email.isEmpty()) fields else fields + ("new_email" to email)),
            ),
        )
    }

    fun passkeys(bridge: PasskeyBridge): PasskeyClient = api.passkeyClient(bridge, null)

    /** パスキーの finish の結果（token と me）を保存する。 */
    fun signedIn(raw: String): Me = save(raw)

    fun signup(input: SignupRequest): Me = save(publicCall("/v1/app/auth/signup", api.json.encodeToString(input)))

    fun verifyEmail(code: String): Me {
        require(AuthPolicy.code(code))
        return api.post<Map<String, String>, VerifiedMe>("/v1/app/auth/verify-email", mapOf("code" to code)).me
    }

    fun resendEmail() {
        api.call("/v1/app/auth/verify-email/resend", body = "{}", retryTransient = false)
    }

    fun resetRequest(email: String): NativeChallenge =
        api.json.decodeFromString(
            publicCall(
                "/v1/app/auth/reset/request",
                payload(
                    mapOf(
                        "email" to email,
                        "device_key" to vault.deviceKey(),
                    ),
                ),
            ),
        )

    fun resetConfirm(
        id: String,
        code: String,
        password: String,
        label: String,
        factor: String = "",
        device: Map<String, String> = emptyMap(),
    ): Me {
        require(AuthPolicy.code(code) && AuthPolicy.password(password))
        return save(
            publicCall(
                "/v1/app/auth/reset/confirm",
                payload(
                    mapOf(
                        "challenge_id" to id,
                        "code" to code,
                        "new_password" to password,
                        "device_key" to vault.deviceKey(),
                        "device_label" to label,
                    ) + AuthPolicy.factorFields(factor, reset = true) +
                        device.filterKeys { it == "model" || it == "os_version" },
                ),
            ),
        )
    }

    fun profile(input: ProfileRequest): Me = api.post("/v1/me/profile", input)

    fun deviceKey(): String = vault.deviceKey()

    fun logout() = vault.rotating { api.logout() }

    fun refreshIfDue() =
        vault.rotating {
            val old = vault.token() ?: return@rotating
            if (!AuthPolicy.due(now(), vault.rotatedAt())) return@rotating
            val grant =
                api.json.decodeFromString<NativeGrant>(
                    api.call("/v1/app/session/refresh", body = "", retryTransient = false),
                )
            vault.replaceToken(old, grant.token, now())
            Unit
        }
}
