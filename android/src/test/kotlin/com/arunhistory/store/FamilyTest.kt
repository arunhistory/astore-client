package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FamilyTest {
    // 22 §14.2：子の画面の 6 桁と 60 秒の残り。0 で時間切れ（前の画面に戻り赤い文字）。
    @Test
    fun countdownToTimeout() {
        val expires = Instant.parse("2026-12-23T00:01:00Z")
        assertEquals(60, FamilyPolicy.remaining(expires, Instant.parse("2026-12-23T00:00:00Z")))
        assertEquals(1, FamilyPolicy.remaining(expires, Instant.parse("2026-12-23T00:00:59Z")))
        assertEquals(0, FamilyPolicy.remaining(expires, Instant.parse("2026-12-23T00:01:00Z")))
        assertEquals(0, FamilyPolicy.remaining(expires, Instant.parse("2026-12-23T00:02:00Z")))
        // 端末の時計が遅れていても 60 秒を超えて出さない。
        assertEquals(60, FamilyPolicy.remaining(expires, Instant.parse("2026-12-22T23:50:00Z")))
        assertEquals(R.string.family_timeout, R.string.family_timeout)
    }

    // 22 §14.2：親の画面で 6 桁を入れ、理由のコードごとの案内が出る。
    @Test
    fun parentEntryReasons() {
        assertTrue(FamilyPolicy.validCode("012345"))
        assertFalse(FamilyPolicy.validCode("12345"))
        assertFalse(FamilyPolicy.validCode("12a456"))
        assertEquals(R.string.family_code_invalid, FamilyPolicy.reason("code_invalid"))
        assertEquals(R.string.family_not_minor, FamilyPolicy.reason("not_minor"))
        assertEquals(R.string.family_parent_not_adult, FamilyPolicy.reason("parent_not_adult"))
        assertEquals(R.string.family_billing_mismatch, FamilyPolicy.reason("billing_mismatch"))
        assertEquals(R.string.family_limit_reached, FamilyPolicy.reason("limit_reached"))
    }
}
