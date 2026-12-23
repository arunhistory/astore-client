package com.arunhistory.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
data class HomeMore(
    val list: String,
    val sort: String? = null,
    val genre: String? = null,
) {
    fun valid(): Boolean =
        when (list) {
            "featured" -> sort == null && genre == null
            "apps" -> sort == "popular" || sort == "new"
            else -> false
        }

    fun query(): Map<String, String> =
        buildMap {
            sort?.let { put("sort", it) }
            genre?.let { put("genre", it) }
        }
}

@Serializable
data class HomeSection(
    val id: String,
    val kind: String,
    val title: String,
    val caption: String? = null,
    val items: List<JsonObject> = emptyList(),
    val more: HomeMore? = null,
    val limit: Int = 10,
)

@Serializable
data class DrivenHome(val version: String, val sections: List<HomeSection>)

@Serializable
data class Maintenance(val enabled: Boolean = false, val message: String = "")

@Serializable
data class Announcement(val text: String, val url: String, val level: String)

@Serializable
data class DrivenConfig(
    val version: String = "",
    val maintenance: Maintenance = Maintenance(),
    val announcement: Announcement? = null,
    val min_store_version_code: Long = 0,
    val latest_store_version_code: Long = 0,
    val texts: Map<String, String> = emptyMap(),
    val payments: PurchaseSettings = PurchaseSettings(),
    val services: ServicesSwitch = ServicesSwitch(),
)

@Serializable
data class ServicesSwitch(val enabled: Boolean = true)

enum class AccessMode { NORMAL, MAINTENANCE, REQUIRED }

object DrivenPolicy {
    private val kinds = setOf("banner", "featured", "ranking", "new", "genre", "apps", "notice", "age_popular")
    val defaults =
        mapOf(
            "home.title" to "PenACE.oc",
            "search.placeholder" to "アプリやゲームを検索",
            "library.empty" to "入手済みのアプリはありません",
            "library.update_all" to "すべて更新",
            "update.required" to "更新が必要です",
            "update.available" to "新しい版を準備しています",
            "login.lead" to "PenACE.oc にログイン",
            "get_app.headline" to "PenACE.oc アプリ",
            "get_app.lead" to "Android アプリを入手できます",
            "legal.offline" to "ネットにつながっていないため、保存してある版を表示しています",
            "legal.consent_banner" to "規約が新しくなりました。確認して同意してください",
            "legal.consent_offline" to "ネットにつないでから同意してください",
        )

    fun sections(home: DrivenHome): List<HomeSection> = home.sections.filter { it.kind in kinds }

    fun home(
        fresh: DrivenHome?,
        saved: DrivenHome?,
    ): DrivenHome? = fresh ?: saved

    fun text(
        config: DrivenConfig,
        key: String,
    ): String? = defaults[key]?.let { config.texts[key]?.takeIf(String::isNotEmpty) ?: it }

    fun access(
        config: DrivenConfig,
        version: Long,
    ): AccessMode =
        when {
            config.min_store_version_code > version -> AccessMode.REQUIRED
            config.maintenance.enabled -> AccessMode.MAINTENANCE
            else -> AccessMode.NORMAL
        }

    fun installAllowed(
        required: Boolean,
        foreground: Boolean,
        busy: Boolean,
    ): Boolean = !busy && (required || !foreground)

    fun confirmationTitle(self: Boolean): String = if (self) "タップして PenACE.oc を更新" else "タップしてインストール"

    fun verifiedPart(
        file: java.io.File,
        valid: Boolean,
    ): Boolean {
        if (!valid) file.delete()
        return valid
    }

    fun apps(section: HomeSection): List<AppSummary> =
        section.items.mapNotNull {
            runCatching {
                Json { ignoreUnknownKeys = true }.decodeFromJsonElement<AppSummary>(it)
            }.getOrNull()
        }
}
