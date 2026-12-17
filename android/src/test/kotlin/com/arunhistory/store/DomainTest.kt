package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainTest {
    @Test
    fun wp17cU01StoreOrigin() {
        assertEquals("https://penaceoc.com", STORE_ORIGIN)
        val session =
            object : Session {
                override fun token(): String? = null

                override fun invalidate(expected: String?) = Unit
            }
        assertEquals("https://penaceoc.com/v1/config", StoreApi(session).url("/v1/config").toString())
    }
}
