package com.arunhistory.store

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import java.time.Duration
import java.time.ZonedDateTime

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

@Serializable
data class AccountDevice(
    val id: String,
    val platform: String,
    val label: String,
    val model: String? = null,
    val os_version: String? = null,
    val current: Boolean,
    val sessions: Int,
    val remote_install_enabled: Boolean,
    val last_seen: String,
)

object InboxPolicy {
    fun intervalMinutes(remote: Boolean): Long = if (remote) 15 else 180

    fun initialDelayMinutes(
        now: ZonedDateTime,
        remote: Boolean,
    ): Long {
        val interval = intervalMinutes(remote)
        val minute = now.hour * 60 + now.minute
        val next =
            now.toLocalDate().atStartOfDay(now.zone)
                .plusMinutes((minute / interval + 1) * interval)
        return Duration.between(now, next).toMinutes().coerceAtLeast(0)
    }

    fun channel(kind: String): String =
        when (kind) {
            "update" -> "update"
            "new_app", "sale", "release_prereg" -> "news"
            "review_reply", "review_hidden", "review_warning" -> "review"
            "remote_install" -> "remote"
            "account" -> "account"
            else -> "notice"
        }

    val channels
        get() =
            mapOf(
                "notice" to Words.get(R.string.w_inbox_1),
                "update" to Words.get(R.string.w_inbox_2),
                "news" to Words.get(R.string.w_inbox_3),
                "review" to Words.get(R.string.w_inbox_4),
                "remote" to Words.get(R.string.w_inbox_5),
                "account" to Words.get(R.string.support_cat_account),
            )
}

class InboxLocal(context: Context, owner: String?) {
    private val prefs = context.getSharedPreferences("inbox_local", Context.MODE_PRIVATE)
    private val namespace = owner ?: "guest"

    fun contains(
        kind: String,
        id: Long,
    ): Boolean = prefs.getLong("$namespace:$kind:$id", 0) > 0

    fun mark(
        kind: String,
        id: Long,
    ) {
        prefs.edit().putLong("$namespace:$kind:$id", System.currentTimeMillis()).apply()
    }

    fun prune() {
        val cutoff = System.currentTimeMillis() - 31L * 24 * 60 * 60 * 1000
        val edit = prefs.edit()
        prefs.all.forEach { (key, value) ->
            if (value is Long && value < cutoff) edit.remove(key)
        }
        edit.apply()
    }
}

fun StoreApi.inboxPage(
    after: Long = 0,
    signedIn: Boolean,
): InboxPage =
    json.decodeFromString(
        call(
            "/v1/app/inbox",
            mapOf("after" to after.toString()),
            authenticated = signedIn,
            retryTransient = false,
        ),
    )

fun StoreApi.accountDevices(): List<AccountDevice> = get("/v1/me/devices")

fun StoreApi.logoutDevice(id: String) {
    require(id.matches(Regex("[0-9a-fA-F-]{36}")))
    call("/v1/me/devices/$id/logout", body = "{}", retryTransient = false)
}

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

fun StoreApi.remoteInstalls(): List<RemoteInstallRequest> =
    json.decodeFromString<RemoteInstallPage>(
        call("/v1/remote-installs", retryTransient = false),
    ).items
