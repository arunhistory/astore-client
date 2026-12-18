package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRedactionTest {
    @Test
    fun personalDataIsRedacted() {
        val raw = "C:\\Users\\Taro\\game\\main.gd\nc:/users/taro/x\n" +
            "/storage/emulated/0/Private folder/name.txt\n" +
            "user@example.com https://example.com/path?token=abc 12345678"
        val result = CrashRedaction.redact(raw)
        for (value in listOf("Taro", "taro", "Private folder", "name.txt",
            "user@example.com", "token=abc", "12345678")) {
            assertFalse(result.contains(value))
        }
        assertTrue(result.contains("main.gd"))
        assertEquals(result, CrashRedaction.redact(result))
    }

    @Test
    fun godotUsesOnlyLastTwentyErrors() {
        val log = (0..24).joinToString("\n") {
            "ERROR: error_$it\n  at: game.gd:$it\nprivate log_$it"
        }
        val stack = CrashRedaction.godotStack(log)
        assertEquals(20, stack.lines().count { it.startsWith("ERROR:") })
        assertFalse(stack.contains("error_0\n"))
        assertFalse(stack.contains("private log"))
        assertTrue(stack.contains("error_24\n"))
    }
}
