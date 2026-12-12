package com.arunhistory.astore.sdk

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class DomainTest {
    @Test
    fun wp17cS01DefaultUrl() {
        assertEquals("https://penaceoc.com/", AStore.DEFAULT_BASE_URL)
        assertEquals("penaceoc.com", AStore.DEFAULT_BASE_URL.toHttpUrl().host)
    }
}
