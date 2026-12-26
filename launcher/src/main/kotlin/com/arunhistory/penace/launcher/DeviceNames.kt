package com.arunhistory.penace.launcher

import java.time.Duration
import java.time.Instant

/** ログイン中の端末の見せ方（Android の DeviceNames と同じ決まり）。label はブラウザの名乗りのことがある。 */
object DeviceNames {
    data class Parsed(val browser: String?, val os: String?)

    const val STORE_APP = "store-app"

    fun parse(agent: String): Parsed {
        val ua = agent.trim()
        val os =
            when {
                ua.contains("Windows") -> "Windows"
                ua.contains("iPhone") -> "iPhone"
                ua.contains("iPad") -> "iPad"
                ua.contains("Android") -> "Android"
                ua.contains("CrOS") -> "ChromeOS"
                ua.contains("Macintosh") || ua.contains("Mac OS X") -> "Mac"
                ua.contains("Linux") -> "Linux"
                else -> null
            }
        val browser =
            when {
                ua.startsWith("okhttp", ignoreCase = true) || ua.startsWith("Dalvik") || ua.contains("PenACE", ignoreCase = true) -> STORE_APP
                ua.contains("Edg/") || ua.contains("EdgA/") -> "Edge"
                ua.contains("OPR/") -> "Opera"
                ua.contains("Firefox/") || ua.contains("FxiOS/") -> "Firefox"
                ua.contains("Chrome/") || ua.contains("CriOS/") -> "Chrome"
                ua.contains("Safari/") -> "Safari"
                else -> null
            }
        return Parsed(browser, os)
    }

    fun platformName(platform: String): String =
        when (platform.lowercase()) {
            "android" -> "Android"
            "windows" -> "Windows"
            "web" -> "Web"
            else -> platform
        }

    fun title(
        label: String,
        platform: String,
    ): String {
        val p = parse(label)
        return when {
            p.browser == STORE_APP -> t("launcher.devices.store_app")
            p.browser != null && p.os != null -> t("launcher.devices.browser_on", p.browser, p.os)
            p.browser != null -> p.browser
            platform == "windows" -> t("launcher.devices.launcher")
            p.os != null -> p.os
            platform.isNotBlank() -> platformName(platform)
            else -> t("launcher.devices.unknown")
        }
    }

    /** 「たった今」「5分前」「3時間前」「2日前」、30 日を超えたら日付。 */
    fun ago(
        lastSeen: String,
        now: Instant,
    ): String {
        val seen = runCatching { Instant.parse(lastSeen) }.getOrNull() ?: return lastSeen.take(10)
        val d = Duration.between(seen, now).coerceAtLeast(Duration.ZERO)
        return when {
            d.toMinutes() < 1 -> t("launcher.time.now")
            d.toHours() < 1 -> t("launcher.time.minutes", d.toMinutes())
            d.toDays() < 1 -> t("launcher.time.hours", d.toHours())
            d.toDays() < 30 -> t("launcher.time.days", d.toDays())
            else -> dateText(lastSeen)
        }
    }
}
