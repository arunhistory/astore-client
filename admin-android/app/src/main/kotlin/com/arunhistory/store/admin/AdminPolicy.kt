package com.arunhistory.store.admin

import java.net.InetAddress
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.util.Locale

internal enum class Navigation {
    ADMIN,
    CUSTOM_TAB,
    BLOCK,
}

internal class AdminPolicy(
    val adminHost: String,
    val storeHost: String,
) {
    val origin = "https://$adminHost:8443"
    val home = "$origin/admin/"

    private fun parse(value: String): URI? =
        try {
            URI(value).takeIf {
                it.isAbsolute && !it.isOpaque && it.rawUserInfo == null && it.host != null &&
                    it.scheme == "https" && it.rawAuthority == it.host +
                    (if (it.port == -1) "" else ":${it.port}")
            }
        } catch (_: Exception) {
            null
        }

    private fun safePath(uri: URI): Boolean {
        val raw = uri.rawPath ?: return false
        val lower = raw.lowercase(Locale.ROOT)
        return raw.startsWith("/") && uri.normalize().rawPath == raw &&
            !lower.contains("%2e") && !lower.contains("%2f") &&
            !lower.contains("%5c") && !lower.contains("%25") &&
            !lower.contains("%00") && !raw.contains("\\")
    }

    fun adminResource(value: String): Boolean {
        val uri = parse(value) ?: return false
        return uri.host == adminHost && uri.port == 8443 && safePath(uri) &&
            (uri.rawPath == "/admin" || uri.rawPath.startsWith("/admin/"))
    }

    fun external(value: String): Boolean {
        val uri = parse(value) ?: return false
        if (!safePath(uri) || uri.port !in listOf(-1, 443) || uri.rawFragment != null) {
            return false
        }
        return when (uri.host) {
            storeHost ->
                uri.rawPath == "/v1/github/manifest-start" &&
                    uri.rawQuery?.matches(Regex("state=[A-Za-z0-9_-]{43}")) == true
            "github.com" ->
                uri.rawQuery == null &&
                    uri.rawPath.matches(Regex("/apps/[A-Za-z0-9-]{1,100}/installations/new"))
            else -> false
        }
    }

    fun navigation(
        value: String,
        current: String?,
        mainFrame: Boolean,
    ): Navigation {
        if (adminResource(value)) return Navigation.ADMIN
        if (mainFrame && current != null && adminResource(current) &&
            URI(current).path.trimEnd('/') == "/admin/github" && external(value)
        ) {
            return Navigation.CUSTOM_TAB
        }
        return Navigation.BLOCK
    }
}

internal object DevicePolicy {
    const val AUTH_MS = 300_000L

    fun validCode(value: String): Boolean = value.matches(Regex("[0-9]{8}"))

    fun needsRenewal(
        now: Instant,
        expiry: Instant,
    ): Boolean = now.isBefore(expiry) && !now.isBefore(expiry.minus(Duration.ofDays(30)))

    fun needsUnlock(
        backgroundAt: Long?,
        now: Long,
    ): Boolean = backgroundAt != null && (now < backgroundAt || now - backgroundAt >= AUTH_MS)

    fun authenticated(
        at: Long?,
        now: Long,
    ): Boolean = at != null && now >= at && now - at < AUTH_MS

    fun tailnetAddress(address: InetAddress): Boolean {
        val b = address.address.map { it.toInt() and 255 }
        return (b.size == 4 && b[0] == 100 && b[1] in 64..127) ||
            (b.size == 16 && b.take(6) == listOf(0xfd, 0x7a, 0x11, 0x5c, 0xa1, 0xe0))
    }

    fun tailnetAvailable(
        vpn: Boolean,
        addresses: List<InetAddress>,
        verified: Boolean,
    ): Boolean = vpn && addresses.isNotEmpty() && addresses.all(::tailnetAddress) && verified
}
