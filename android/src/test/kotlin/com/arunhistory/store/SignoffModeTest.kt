package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignoffModeTest {
    private fun error(block: () -> Unit): String? =
        try {
            block()
            null
        } catch (e: IllegalArgumentException) {
            e.message
        }

    // 1.2.0：鍵 0 本の登録待ちだけ確かめを飛ばす。
    @Test
    fun pendingOnlyWithoutKeys() {
        assertTrue(SignoffMode.pending(testOnly = false, pending = true, keyCount = 0))
        assertFalse(SignoffMode.pending(testOnly = false, pending = false, keyCount = 1))
        assertFalse(SignoffMode.pending(testOnly = true, pending = false, keyCount = 1))
    }

    // 鍵があるのに待ち・試験用で待ち・鍵 0 本で待ちでない、は読み込みで止める。
    @Test
    fun badCombinationsStop() {
        assertEquals("bad_signoff_keys", error { SignoffMode.pending(false, true, 1) })
        assertEquals("bad_signoff_keys", error { SignoffMode.pending(true, true, 0) })
        assertEquals("no_key", error { SignoffMode.pending(false, false, 0) })
    }
}
