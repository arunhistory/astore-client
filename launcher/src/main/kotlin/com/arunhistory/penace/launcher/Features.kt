package com.arunhistory.penace.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ---- レビュー（20 §5） ----

@Serializable
data class ReviewSummary(val average: Double? = null, val count: Int = 0, val histogram: List<Int> = List(5) { 0 })

@Serializable
data class ReviewReply(val body: String, val created_at: String)

@Serializable
data class Review(
    val id: String,
    val rating: Int,
    val body: String = "",
    val version_name: String? = null,
    val author_name: String = "",
    val created_at: String = "",
    val edited: Boolean = false,
    val helpful_count: Int = 0,
    val reply: ReviewReply? = null,
    val mine: Boolean = false,
    val voted: Boolean = false,
)

@Serializable
data class ReviewPage(val summary: ReviewSummary = ReviewSummary(), val items: List<Review> = emptyList(), val next_cursor: String? = null)

object ReviewPolicy {
    const val MAX_BODY = 1000
    val sorts = listOf("helpful", "new", "rating_desc", "rating_asc")
    val reportReasons = listOf("offensive", "personal_info", "spam", "unrelated", "other")

    /** 公開が 3 件未満なら平均を出さない（20 §5.6）。 */
    fun average(summary: ReviewSummary): String? =
        summary.average?.takeIf { summary.count >= 3 }?.let { String.format(java.util.Locale.ROOT, "%.1f", it) }

    fun refusal(
        code: String,
        reason: String?,
    ): String? =
        when {
            code == "not_eligible" && reason == "not_entitled" -> "launcher.review.no_entitlement"
            code == "not_eligible" -> "launcher.review.inactive"
            code == "review_blocked" -> "launcher.review.blocked"
            code == "account_suspended" -> "launcher.review.suspended"
            code == "blocked_by_parent" -> "launcher.review.parent"
            code == "staff_review" -> "launcher.review.staff"
            else -> null
        }

    fun canSubmit(
        rating: Int,
        body: String,
    ) = rating in 1..5 && body.length <= MAX_BODY
}

// ---- ほしいもの・事前登録（20 §7） ----

@Serializable
data class WishItem(val slug: String)

@Serializable
data class WishPage(val items: List<WishItem> = emptyList())

@Serializable
data class PreregistrationChoice(val android_action: String = "notify", val age_ack: Boolean = false)

@Serializable
data class PreregistrationApp(
    val slug: String,
    val name: String,
    val icon_url: String? = null,
    val status: String,
    val release_date_text: String? = null,
)

@Serializable
data class PreregistrationItem(
    val app: PreregistrationApp,
    val android_action: String,
    val notified_at: String? = null,
    val created_at: String,
)

// ---- 受信箱（20 §6） ----

@Serializable
data class InboxItem(
    val id: Long,
    val kind: String,
    val app_slug: String? = null,
    val title: String,
    val body: String,
    val deep_link: String? = null,
    val created_at: String,
)

@Serializable
data class InboxPage(val items: List<InboxItem>, val last_id: Long)

// ---- 端末・リモートインストール（20 §4） ----

@Serializable
data class AccountDevice(
    val id: String,
    val platform: String,
    val label: String,
    val model: String? = null,
    val os_version: String? = null,
    val current: Boolean,
    val sessions: Int,
    val remote_install_enabled: Boolean = false,
    val last_seen: String,
)

@Serializable
data class RemoteInstallRequest(
    val id: String,
    val device_id: String,
    val device_name: String,
    val app_slug: String,
    val app_name: String,
    val status: String,
    val source: String,
    val created_at: String,
    val updated_at: String,
    val error: String? = null,
)

@Serializable
data class RemoteInstallPage(val items: List<RemoteInstallRequest>)

// ---- 問い合わせ ----

@Serializable
data class DeviceInfo(val model: String, val os_version: String, val app_version: String)

@Serializable
data class InquiryInput(val category: String, val app_slug: String = "", val body: String, val device_info: DeviceInfo? = null)

@Serializable
data class TicketItem(val number: Long, val category: String, val status: String, val updated_at: String, val unread: Boolean = false)

@Serializable
data class TicketList(val items: List<TicketItem> = emptyList())

@Serializable
data class TicketMessage(val author: String, val body: String, val created_at: String)

@Serializable
data class TicketThread(
    val number: Long,
    val category: String,
    val subject: String = "",
    val status: String,
    val messages: List<TicketMessage> = emptyList(),
)

object SupportPolicy {
    val categories = listOf("bug", "request", "payment", "report", "account", "privacy_request", "other")

    fun categoriesFor(status: String?) = if (status == "suspended") listOf("account") else categories

    fun valid(body: String) = body.isNotBlank() && body.length <= 4000
}

// ---- アカウント（22） ----

@Serializable
data class Enrollment(val secret_b32: String, val otpauth_uri: String)

@Serializable
data class Recovery(val recovery_codes: List<String>)

@Serializable
data class DataExport(
    val id: String,
    val status: String,
    val size_bytes: Long? = null,
    val created_at: String,
    val ready_at: String? = null,
    val expires_at: String? = null,
)

@Serializable
data class ExportList(val items: List<DataExport> = emptyList())

@Serializable
data class DeletionResult(val purge_at: String? = null)

/** 画面を開いた時点と同じログインに限る（identity は券の指紋）。 */
class FeatureApi(private val api: StoreApi) {
    private val identity get() = api.session.identity() ?: throw ApiException(401, "unauthenticated", "")

    private fun me(
        path: String,
        method: String = "GET",
        body: String? = null,
    ) = api.call("/v1/me$path", body = body, method = method, retryTransient = false, expectedIdentity = identity)

    private fun mePost(
        path: String,
        values: Map<String, String>,
    ) = me(path, "POST", api.json.encodeToString(values))

    // レビュー
    fun reviews(
        slug: String,
        sort: String,
        cursor: String?,
    ): ReviewPage =
        api.json.decodeFromString(
            api.call(
                "/v1/apps/$slug/reviews",
                buildMap {
                    put("sort", sort)
                    cursor?.let { put("cursor", it) }
                },
                authenticated = api.session.token() != null,
            ),
        )

    fun saveReview(
        slug: String,
        rating: Int,
        body: String,
        version: String?,
    ) {
        val payload =
            buildJsonObject {
                put("rating", rating)
                put("body", body)
                version?.let { put("version_name", it) }
            }.toString()
        api.call("/v1/apps/$slug/reviews/mine", method = "PUT", body = payload)
    }

    fun removeReview(slug: String) {
        api.call("/v1/apps/$slug/reviews/mine", method = "DELETE")
    }

    fun helpful(
        id: String,
        on: Boolean,
    ) {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        api.call("/v1/reviews/$id/helpful", method = if (on) "PUT" else "DELETE")
    }

    fun report(
        id: String,
        reason: String,
    ) {
        require(id.matches(Regex("[0-9a-f-]{36}")) && reason in ReviewPolicy.reportReasons)
        api.call("/v1/reviews/$id/report", body = buildJsonObject { put("reason", reason) }.toString())
    }

    // ほしいもの・事前登録
    fun wished(slug: String): Boolean = api.json.decodeFromString<WishPage>(api.call("/v1/wishlist")).items.any { it.slug == slug }

    fun wish(
        slug: String,
        on: Boolean,
    ) {
        api.call("/v1/wishlist/$slug", method = if (on) "PUT" else "DELETE")
    }

    fun preregistrations(): List<PreregistrationItem> = api.get<Items<PreregistrationItem>>("/v1/preregistrations").items

    fun preregister(
        slug: String,
        on: Boolean,
        ageAck: Boolean,
    ) {
        api.call(
            "/v1/preregistrations/$slug",
            body = if (on) api.json.encodeToString(PreregistrationChoice("notify", ageAck)) else null,
            method = if (on) "PUT" else "DELETE",
        )
    }

    // 受信箱
    fun inbox(after: Long): InboxPage =
        api.json.decodeFromString(
            api.call(
                "/v1/app/inbox",
                mapOf("after" to after.toString()),
                authenticated = api.session.token() != null,
                retryTransient = false,
            ),
        )

    // 端末
    fun devices(): List<AccountDevice> = api.get("/v1/me/devices")

    fun logoutDevice(id: String) {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        api.call("/v1/me/devices/$id/logout", body = "{}", retryTransient = false)
    }

    fun remoteInstalls(): List<RemoteInstallRequest> =
        api.json.decodeFromString<RemoteInstallPage>(
            api.call("/v1/remote-installs", retryTransient = false),
        ).items

    fun sendToAndroid(
        slug: String,
        deviceId: String,
    ) {
        api.call(
            "/v1/remote-installs",
            body =
                buildJsonObject {
                    put("app_slug", slug)
                    put("device_id", deviceId)
                }.toString(),
            retryTransient = false,
        )
    }

    // 問い合わせ
    fun tickets(): List<TicketItem> = api.json.decodeFromString<TicketList>(api.call("/v1/me/tickets", expectedIdentity = identity)).items

    fun thread(number: Long): TicketThread = api.json.decodeFromString(api.call("/v1/support/tickets/$number", expectedIdentity = identity))

    fun createTicket(input: InquiryInput) {
        api.call("/v1/support/tickets", body = api.json.encodeToString(input), retryTransient = false, expectedIdentity = identity)
    }

    fun reply(
        number: Long,
        body: String,
    ) {
        api.call(
            "/v1/support/tickets/$number/messages",
            body =
                buildJsonObject {
                    put("body", body)
                }.toString(),
            retryTransient = false,
            expectedIdentity = identity,
        )
    }

    // 本人確認（大事な操作の前）
    fun reauth(password: String): NativeChallenge =
        api.json.decodeFromString(mePost("/reauth", if (password.isEmpty()) emptyMap() else mapOf("password" to password)))

    fun reauthVerify(
        id: String,
        code: String,
    ) {
        mePost("/reauth/verify", mapOf("challenge_id" to id, "code" to code))
    }

    fun password(
        current: String,
        next: String,
    ) {
        mePost("/password", mapOf("current_password" to current, "new_password" to next))
    }

    fun setupFactor(): Enrollment =
        api.json.decodeFromString<Enrollment>(mePost("/2fa/setup", emptyMap())).also {
            require(com.arunhistory.penace.shared.FactorSetup.matches(it.otpauth_uri, it.secret_b32))
        }

    fun enableFactor(code: String): List<String> {
        require(AuthPolicy.code(code))
        return api.json.decodeFromString<Recovery>(mePost("/2fa/enable", mapOf("code" to code))).recovery_codes
            .map(com.arunhistory.penace.shared.FactorSetup::formatted)
    }

    fun disableFactor(code: String) {
        mePost("/2fa/disable", AuthPolicy.factorFields(code, false))
    }

    fun requestEmail(email: String) {
        require(AuthPolicy.email(email))
        mePost("/email", mapOf("new_email" to email))
    }

    fun exports(): List<DataExport> = api.json.decodeFromString<ExportList>(me("/exports")).items

    fun requestExport() {
        me("/exports", "POST", "{}")
    }

    fun scheduleDeletion(): DeletionResult = api.json.decodeFromString(me("/delete", "POST", "{}"))

    fun cancelDeletion() {
        me("/delete/cancel", "POST", "{}")
    }

    fun settings(changes: Map<String, Boolean>) {
        require(changes.keys.all { it in setOf("promo_inbox", "crash_reports", "marketing_email") })
        me("/settings", "PATCH", api.json.encodeToString(changes))
    }

    fun logout() {
        val token = api.session.token()
        try {
            api.call("/v1/app/session/logout", body = "{}")
        } finally {
            api.session.invalidate(token)
        }
    }
}
