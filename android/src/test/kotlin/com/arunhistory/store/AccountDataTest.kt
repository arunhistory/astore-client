package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AccountDataTest {
    private val now = Instant.parse("2026-12-23T00:00:00Z")

    // 22 §14.2：データの書き出しの状態（作成中・できた・期限切れ）。
    @Test
    fun exportStates() {
        fun item(
            status: String,
            expires: String?,
        ) = DataExport("00000000-0000-4000-8000-000000000001", status, null, "2026-12-20T00:00:00Z", null, expires)
        assertEquals(ExportState.MAKING, AccountDataPolicy.state(item("pending", null), now))
        assertEquals(ExportState.READY, AccountDataPolicy.state(item("ready", "2026-12-27T00:00:00Z"), now))
        assertEquals(ExportState.EXPIRED, AccountDataPolicy.state(item("ready", "2026-12-22T00:00:00Z"), now))
        assertEquals(ExportState.EXPIRED, AccountDataPolicy.state(item("expired", null), now))
        assertFalse(AccountDataPolicy.canRequest(listOf(item("pending", null)), now))
        assertTrue(AccountDataPolicy.canRequest(listOf(item("ready", "2026-12-27T00:00:00Z")), now))
        assertEquals(R.string.export_making, AccountDataPolicy.label(ExportState.MAKING))
    }

    // 22 §14.2：退会の確認は 2 回。
    @Test
    fun deleteTwice() {
        assertEquals(1, AccountDataPolicy.deleteStep(false, false))
        assertEquals(2, AccountDataPolicy.deleteStep(true, false))
        assertEquals(3, AccountDataPolicy.deleteStep(true, true))
        assertEquals(1, AccountDataPolicy.deleteStep(false, true))
    }
}
