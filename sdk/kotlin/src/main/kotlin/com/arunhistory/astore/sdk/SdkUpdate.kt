package com.arunhistory.astore.sdk

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SdkVersion(
    @SerialName("version_name") val versionName: String,
    @SerialName("version_code") val versionCode: Long?
)

@Serializable
data class SdkNotice(val title: String, val url: String)

@Serializable
data class SdkUpdate(
    val latest: SdkVersion?,
    @SerialName("update_available") val updateAvailable: Boolean,
    val required: Boolean,
    val changelog: String,
    @SerialName("store_url") val storeUrl: String,
    val notice: SdkNotice?,
    val error: String? = null,
    val skipped: Boolean = false
) {
    companion object {
        internal fun failure(message: String) =
            SdkUpdate(null, false, false, "", "", null, error = message)

        internal fun skipped() =
            SdkUpdate(null, false, false, "", "", null, skipped = true)
    }
}
