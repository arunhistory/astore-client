package com.arunhistory.penace.launcher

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

    // 既定の言葉は辞書（launcher.driven.*）。サーバーの config.texts があればそちらを出す。
    private val keys =
        setOf(
            "home.title",
            "search.placeholder",
            "library.empty",
            "library.update_all",
            "update.required",
            "update.available",
            "login.lead",
        )

    fun text(
        config: DrivenConfig?,
        key: String,
    ): String {
        require(key in keys)
        return config?.texts?.get(key)?.takeIf(String::isNotEmpty) ?: com.arunhistory.penace.shared.Words.text("launcher.driven.$key")
    }

    fun sections(home: DrivenHome): List<HomeSection> = home.sections.filter { it.kind in kinds }

    fun home(
        fresh: DrivenHome?,
        saved: DrivenHome?,
    ): DrivenHome? = fresh ?: saved

    fun access(
        config: DrivenConfig,
        version: Long,
    ): AccessMode =
        when {
            config.min_store_version_code > version -> AccessMode.REQUIRED
            config.maintenance.enabled -> AccessMode.MAINTENANCE
            else -> AccessMode.NORMAL
        }

    fun apps(section: HomeSection): List<AppSummary> =
        section.items.mapNotNull {
            runCatching {
                Json { ignoreUnknownKeys = true }.decodeFromJsonElement<AppSummary>(it)
            }.getOrNull()
        }
}
