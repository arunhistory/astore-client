package com.arunhistory.store

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * ログイン中の端末の見せ方。サーバーの label はブラウザの名乗り（User-Agent）そのままなので、
 * 人が読める「Chrome（Windows）」「Pixel 10a」などに直す。
 */
object DeviceNames {
    /** 名乗りから分かったもの。browser が STORE_APP ならストアアプリ。 */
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
                ua.startsWith("okhttp", ignoreCase = true) || ua.startsWith("Dalvik") -> STORE_APP
                ua.contains("PenACE", ignoreCase = true) -> STORE_APP
                ua.contains("Edg/") || ua.contains("EdgA/") -> "Edge"
                ua.contains("OPR/") -> "Opera"
                ua.contains("SamsungBrowser/") -> "Samsung Internet"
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
            "ios" -> "iOS"
            else -> platform
        }

    /** どれくらい前か。単位と数。DAYS を超えたら DATE（日付で出す）。 */
    enum class Unit { NOW, MINUTES, HOURS, DAYS, DATE }

    data class Ago(val unit: Unit, val amount: Long)

    fun ago(
        lastSeen: Instant,
        now: Instant,
    ): Ago {
        val passed = Duration.between(lastSeen, now).coerceAtLeast(Duration.ZERO)
        return when {
            passed.toMinutes() < 1 -> Ago(Unit.NOW, 0)
            passed.toHours() < 1 -> Ago(Unit.MINUTES, passed.toMinutes())
            passed.toDays() < 1 -> Ago(Unit.HOURS, passed.toHours())
            passed.toDays() < 30 -> Ago(Unit.DAYS, passed.toDays())
            else -> Ago(Unit.DATE, 0)
        }
    }

    fun ago(
        lastSeen: String,
        now: Instant,
    ): Ago? = runCatching { ago(Instant.parse(lastSeen), now) }.getOrNull()

    fun date(
        lastSeen: String,
        pattern: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String =
        runCatching {
            DateTimeFormatter.ofPattern(pattern).withZone(zone).format(Instant.parse(lastSeen))
        }.getOrDefault(lastSeen.take(10))
}
