package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

// ログイン中の端末：ブラウザの名乗りを人の読める名前にし、最終利用を「〇分前」で出す。メールの形の確認。
class DeviceNamesTest {
    @Test
    fun namesFromAgents() {
        val cases =
            mapOf(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36" to
                    DeviceNames.Parsed("Chrome", "Windows"),
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36 Edg/131.0" to
                    DeviceNames.Parsed("Edge", "Windows"),
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36" to
                    DeviceNames.Parsed("Chrome", "Android"),
                "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Version/18.0 Mobile Safari/604.1" to
                    DeviceNames.Parsed("Safari", "iPhone"),
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) Gecko/20100101 Firefox/133.0" to DeviceNames.Parsed("Firefox", "Mac"),
                "okhttp/4.12.0" to DeviceNames.Parsed(DeviceNames.STORE_APP, null),
                "Web" to DeviceNames.Parsed(null, null),
            )
        cases.forEach { (agent, expected) -> assertEquals(agent, expected, DeviceNames.parse(agent)) }
        assertEquals(7, cases.size)
    }

    @Test
    fun agoUnits() {
        val now = Instant.parse("2026-12-25T12:00:00Z")
        val cases =
            listOf(
                "2026-12-25T11:59:30Z" to DeviceNames.Ago(DeviceNames.Unit.NOW, 0),
                "2026-12-25T11:15:00Z" to DeviceNames.Ago(DeviceNames.Unit.MINUTES, 45),
                "2026-12-25T07:00:00Z" to DeviceNames.Ago(DeviceNames.Unit.HOURS, 5),
                "2026-12-22T12:00:00Z" to DeviceNames.Ago(DeviceNames.Unit.DAYS, 3),
                "2026-10-01T12:00:00Z" to DeviceNames.Ago(DeviceNames.Unit.DATE, 0),
                // 端末の時計が遅れていても「たった今」。
                "2026-12-25T12:05:00Z" to DeviceNames.Ago(DeviceNames.Unit.NOW, 0),
            )
        cases.forEach { (seen, expected) -> assertEquals(seen, expected, DeviceNames.ago(seen, now)) }
        assertEquals(null, DeviceNames.ago("broken", now))
        assertEquals("2026/10/1", DeviceNames.date("2026-10-01T12:00:00Z", "yyyy/M/d", ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun emailShape() {
        listOf("a@b.jp", "taro.yamada+store@example.co.jp").forEach { assertTrue(it, AuthPolicy.email(it)) }
        listOf("", "a@b", "a b@c.jp", "@c.jp", "a@@c.jp", "a".repeat(250) + "@b.jp").forEach { assertFalse(it, AuthPolicy.email(it)) }
    }
}
