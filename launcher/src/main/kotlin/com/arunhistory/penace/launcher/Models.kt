package com.arunhistory.penace.launcher

import kotlinx.serialization.Serializable

@Serializable
data class Page<T>(val items: List<T>, val next_cursor: String? = null)

@Serializable
data class Items<T>(val items: List<T>)

@Serializable
data class AppSummary(
    val slug: String,
    val name: String,
    val summary: String = "",
    val icon_url: String? = null,
    val genre: String = "",
    val platforms: List<String> = emptyList(),
    val is_free: Boolean = false,
    val price_from_jpy: Long? = null,
    val age_rating: String = "all",
    val updated_at: String = "",
)

@Serializable
data class Featured(val featured: List<AppSummary>, val new_arrivals: List<AppSummary>)

@Serializable
data class Genre(val id: String, val name: String)

@Serializable
data class OperatorSignature(val statement: String, val signature: String, val key_id: String)

@Serializable
data class BuildFile(
    val release_file_id: String,
    val arch: String,
    val size_bytes: Long,
    val sha256: String,
    val version_code: Long? = null,
    val signer_sha256: String? = null,
    val signoff: OperatorSignature? = null,
    val app_slug: String? = null,
)

@Serializable
data class Build(
    val platform: String,
    val status: String,
    val files: List<BuildFile> = emptyList(),
    val version_name: String? = null,
    val min_os: String? = null,
    val permissions: List<String> = emptyList(),
    val updated_at: String? = null,
    val channel: String? = null,
    val signoff: OperatorSignature? = null,
    val min_supported_version_code: Long? = null,
)

@Serializable
data class Product(
    val id: String,
    val sku: String,
    val name: String,
    val kind: String,
    val platforms: List<String>,
    val price_jpy: Long? = null,
    val owned: Boolean = false,
    val allow_bank_transfer: Boolean = false,
)

@Serializable
data class Media(val kind: String, val url: String, val platform: String? = null)

@Serializable
data class Changelog(
    val version_name: String,
    val platform: String,
    val body: String,
    val released_at: String,
)

@Serializable
data class AppDetail(
    val slug: String,
    val name: String,
    val summary: String = "",
    val icon_url: String? = null,
    val genre: String = "",
    val platforms: List<String> = emptyList(),
    val is_free: Boolean = false,
    val age_rating: String = "all",
    val price_from_jpy: Long? = null,
    val updated_at: String = "",
    val description_md: String = "",
    val media: List<Media> = emptyList(),
    val builds: List<Build> = emptyList(),
    val products: List<Product> = emptyList(),
    val changelog: List<Changelog> = emptyList(),
    val help_url: String? = null,
    val android_package: String? = null,
    val status: String = "published",
    val release_date_text: String? = null,
    val preregistration_band: Int = 0,
    val data_safety: kotlinx.serialization.json.JsonObject? = null,
)

@Serializable
data class LibraryApp(val slug: String, val name: String, val icon_url: String? = null)

@Serializable
data class LibraryProduct(val id: String, val sku: String, val name: String, val platforms: List<String>)

@Serializable
data class LibraryItem(
    val app: LibraryApp,
    val products: List<LibraryProduct>,
    val builds: List<Build>,
    val acquired_at: String,
)

@Serializable
data class Me(
    val id: String,
    val email: String,
    val email_verified: Boolean,
    val display_name: String,
    val identities: List<String> = emptyList(),
    val has_password: Boolean = false,
    val birth_date: String? = null,
    val marketing_email: Boolean = false,
    val is_tester: Boolean = false,
    val status: String = "active",
    val purge_at: String? = null,
    val reauth_valid_until: String? = null,
    val consent_required: List<String> = emptyList(),
    val pending_email: String? = null,
    val created_at: String = "",
    val profile_required: Boolean = false,
    val settings: NotificationSettings? = null,
    val two_factor: Boolean = false,
    val google_linked: Boolean = false,
    val recovery_remaining: Int = 0,
)

@Serializable
data class Device(
    val install_id: String,
    val label: String,
    val model: String,
    val android_version: String,
)

@Serializable
data class TokenRequest(val code: String, val verifier: String, val device: Device)

@Serializable
data class TokenResult(val token: String, val expires_at: String, val me: Me)

@Serializable
data class Ticket(
    val url: String,
    val expires_at: String,
    val sha256: String,
    val size_bytes: Long,
    val filename: String,
    val ticket_id: String? = null,
)

@Serializable
data class StoreBuild(
    val version_name: String,
    val version_code: Long,
    val release_file_id: String,
    val size_bytes: Long,
    val sha256: String,
    val signer_sha256: String,
    val min_os: String? = null,
    val signoff: OperatorSignature? = null,
    val min_supported_version_code: Long? = null,
    val app_slug: String? = null,
) {
    fun file() =
        BuildFile(
            release_file_id,
            "universal",
            size_bytes,
            sha256,
            version_code,
            signer_sha256,
            signoff,
            app_slug,
        )
}

@Serializable
data class Config(
    val store_name: String,
    val signup_enabled: Boolean,
    val google_login_enabled: Boolean,
    val mail_enabled: Boolean,
    val host: String,
)

@Serializable
data class Notice(
    val id: String,
    val kind: String,
    val title: String,
    val body_md: String,
    val published_at: String,
    val app_slug: String? = null,
)

@Serializable
data class ErrorDetail(
    val code: String,
    val message: String,
    val retry_after: Long? = null,
    val fields: Map<String, String>? = null,
    val remaining_attempts: Int? = null,
    val price_jpy: Long? = null,
    val birth_date: String? = null,
    val reason: String? = null,
)

@Serializable
data class ErrorBody(val error: ErrorDetail)

@Serializable
data class DownloadRequest(val release_file_id: String)

@Serializable
data class AcquireRequest(
    val product_id: String,
    val age_ack: Boolean = false,
    val adult_attest: Boolean = false,
)

@Serializable
data class Acquisition(val entitlement_id: String, val product_id: String, val acquired_at: String)
