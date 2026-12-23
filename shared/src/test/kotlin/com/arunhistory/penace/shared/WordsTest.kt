package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    // 20 §13：辞書のキーは英小文字とドット・重複なし、英語に無いキーは日本語。
    @Test fun dictionary() {
        assertTrue(Words.keys("ja").contains("crash.omitted"))
        assertTrue(Words.keys("ja").containsAll(Words.keys("en")))
        assertThrows(IllegalArgumentException::class.java) { Words.parse("""{"a.b":"x","a.b":"y"}""") }
        assertThrows(IllegalArgumentException::class.java) { Words.parse("""{"A.B":"x"}""") }
        assertEquals(mapOf("a.b" to "x\"y", "c.d" to "あ"), Words.parse("""{"a.b":"x\"y", "c.d":"\u3042"}"""))
        Words.language = "en"
        try {
            assertEquals("（税込）", Words.text("price.tax_included"))
        } finally {
            Words.language = "ja"
        }
    }
}
