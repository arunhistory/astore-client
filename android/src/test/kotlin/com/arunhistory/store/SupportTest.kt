package com.arunhistory.store

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportTest {
    private val device = DeviceInfo("Pixel 10a", "Android 16", "1.2.0")

    // 22 §14.2：問い合わせの往復と追記・端末情報は本人が選んだときだけ付く。
    @Test
    fun inquiryDeviceOnlyWhenChosen() {
        assertNull(SupportPolicy.input("bug", "", " 落ちます ", false, device).device_info)
        val with = SupportPolicy.input("bug", "kingdom30", "落ちます", true, device)
        assertEquals(device, with.device_info)
        val expected =
            """{"category":"bug","app_slug":"kingdom30","body":"落ちます",""" +
                """"device_info":{"model":"Pixel 10a","os_version":"Android 16","app_version":"1.2.0"}}"""
        assertEquals(expected, Json.encodeToString(with))
        val text =
            """{"number":7,"category":"bug","status":"waiting","messages":[""" +
                """{"author":"user","body":"a","created_at":"2026-12-23T00:00:00Z"},""" +
                """{"author":"staff","body":"b","created_at":"2026-12-23T01:00:00Z"}]}"""
        val thread = Json { ignoreUnknownKeys = true }.decodeFromString(TicketThread.serializer(), text)
        assertEquals(listOf("user", "staff"), thread.messages.map { it.author })
    }

    // 22 §14.2：停止中はライブラリ（開く・更新）と異議の問い合わせだけ押せる。
    @Test
    fun suspendedLimits() {
        val allowed = StoreAction.entries.filter { SupportPolicy.allowed("suspended", it) }
        assertEquals(listOf(StoreAction.BROWSE, StoreAction.OPEN, StoreAction.UPDATE, StoreAction.APPEAL), allowed)
        assertTrue(StoreAction.entries.all { SupportPolicy.allowed("active", it) })
        assertFalse(SupportPolicy.allowed("suspended", StoreAction.ACQUIRE))
        assertEquals(listOf("account"), SupportPolicy.categoriesFor("suspended"))
    }
}
