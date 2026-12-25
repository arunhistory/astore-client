package com.arunhistory.store

import com.arunhistory.penace.shared.FactorSetup
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class NotificationSettings(
    val marketing_email: Boolean,
    val promo_inbox: Boolean,
    val crash_reports: Boolean,
    val promo_inbox_asked: Boolean,
    val crash_reports_asked: Boolean,
) {
    val needsChoice get() = !promo_inbox_asked || !crash_reports_asked

    fun changes(
        promo: Boolean?,
        crash: Boolean?,
        marketing: Boolean,
    ): Map<String, Boolean> {
        require(promo != null && crash != null)
        return buildMap {
            if (!promo_inbox_asked || promo != promo_inbox) put("promo_inbox", promo)
            if (!crash_reports_asked || crash != crash_reports) put("crash_reports", crash)
            if (marketing != marketing_email) put("marketing_email", marketing)
        }
    }
}

@Serializable
class Enrollment(val secret_b32: String, val otpauth_uri: String)

@Serializable
private class Recovery(val recovery_codes: List<String>)

@Serializable
private class UserQuestion(val question: String?)

@Serializable
data class PostalAddress(
    val name: String = "",
    val postal_code: String = "",
    val prefecture: String = "",
    val address1: String = "",
    val address2: String = "",
) {
    val complete
        get() =
            name.isNotBlank() && postal_code.matches(Regex("[0-9]{7}")) &&
                prefecture.isNotBlank() && address1.isNotBlank()

    override fun toString() = "PostalAddress"
}

// 画面を開いた時点と同じログインに限る。鍵の定期更新では識別子は変わらない。
internal class AccountApi(
    private val api: StoreApi,
    /** ログインの持ち主（トークンの指紋）。ユーザー ID ではない。 */
    val identity: String,
) {
    private fun call(
        path: String,
        method: String = "GET",
        body: String? = null,
    ) = api.call(
        "/v1/me$path",
        body = body,
        retryTransient = false,
        method = method,
        expectedIdentity = identity,
    )

    private fun post(
        path: String,
        values: Map<String, String>,
    ) = call(path, "POST", api.json.encodeToString(values))

    fun settings(changes: Map<String, Boolean>) {
        require(changes.isNotEmpty())
        call("/settings", "PATCH", api.json.encodeToString(changes))
    }

    fun start(password: String): NativeChallenge =
        api.json.decodeFromString(
            post("/reauth", if (password.isEmpty()) emptyMap() else mapOf("password" to password)),
        )

    fun confirm(
        id: String,
        code: String,
    ) {
        post("/reauth/verify", mapOf("challenge_id" to id, "code" to code))
    }

    fun question(): String = api.json.decodeFromString<UserQuestion>(call("/secret-question")).question.orEmpty()

    fun saveQuestion(
        question: String,
        answer: String,
        password: String,
    ) {
        val fields = mapOf("current_password" to password, "question" to question, "answer" to answer)
        call("/secret-question", "PUT", api.json.encodeToString(fields))
    }

    fun password(
        current: String,
        next: String,
    ) {
        post("/password", mapOf("current_password" to current, "new_password" to next))
    }

    fun setup(): Enrollment =
        api.json.decodeFromString<Enrollment>(post("/2fa/setup", emptyMap())).also {
            require(FactorSetup.matches(it.otpauth_uri, it.secret_b32))
        }

    fun issue(
        code: String,
        renew: Boolean,
    ): List<String> {
        require(AuthPolicy.code(code))
        val path = if (renew) "/2fa/recovery-codes" else "/2fa/enable"
        val reply = api.json.decodeFromString<Recovery>(post(path, mapOf("code" to code)))
        return reply.recovery_codes.map(FactorSetup::formatted).also {
            require(it.size == 10 && it.distinct().size == it.size)
        }
    }

    fun disable(code: String) {
        post("/2fa/disable", AuthPolicy.factorFields(code, reset = false))
    }

    fun currentDevice(): AccountDevice =
        api.json.decodeFromString<List<AccountDevice>>(call("/devices"))
            .single { it.current && it.platform == "android" }

    fun remote(
        device: AccountDevice,
        enabled: Boolean,
        code: String,
    ) {
        require(device.current && device.platform == "android")
        require(device.id.matches(Regex("[0-9a-fA-F-]{36}")))
        require(!enabled || AuthPolicy.code(code))
        val body =
            buildJsonObject {
                put("enabled", enabled)
                if (enabled) put("code", code)
            }
        call("/devices/${device.id}/remote-install", "PUT", body.toString())
    }

    fun address(): PostalAddress? =
        api.json.decodeFromString<PostalAddress?>(call("/billing")).also {
            check(it == null || it.complete)
        }

    fun saveAddress(address: PostalAddress?) {
        if (address == null) {
            call("/billing", "DELETE")
        } else {
            require(address.complete)
            call("/billing", "PUT", api.json.encodeToString(address))
        }
    }

    /** 新しいアドレスへ確認のメールを送る。リンクを開いたときに変わる。 */
    fun requestEmail(email: String) {
        require(AuthPolicy.email(email))
        post("/email", mapOf("new_email" to email))
    }

    fun exports(): List<DataExport> = api.json.decodeFromString<ExportList>(call("/exports")).items

    fun requestExport() {
        call("/exports", "POST", "{}")
    }

    fun exportFile(id: String): ByteArray {
        require(id.matches(Regex("[0-9a-fA-F-]{36}")))
        return api.bytes("/v1/me/exports/$id/file", identity)
    }

    fun scheduleDeletion(): DeletionResult = api.json.decodeFromString(call("/delete", "POST", "{}"))

    fun cancelDeletion() {
        call("/delete/cancel", "POST", "{}")
    }

    fun passkeys(): List<PasskeyItem> = api.json.decodeFromString<PasskeyList>(call("/passkeys")).items

    fun removePasskey(id: String) {
        require(id.matches(Regex("[0-9a-fA-F-]{36}")))
        api.call("/v1/me/passkeys/$id", method = "DELETE", retryTransient = false, allowAnySuccess = true, expectedIdentity = identity)
    }
}
