package com.arunhistory.store

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountShelfTest {
    private class MemorySession(var value: String?) : Session {
        override fun token() = value

        override fun invalidate(expected: String?) {
            if (value == expected) value = null
        }
    }

    @Test
    fun wp18a01() {
        MockWebServer().use { server ->
            server.start()
            val api = StoreApi(MemorySession("token"), server.url("/"))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"items":[{"slug":"a","name":"A"},{"slug":"b","name":"B"},{"slug":"c","name":"C"}]}""",
                ),
            )
            val marker = HomeSection("age", "age_popular", "同じ年代")
            assertEquals(listOf(marker), DrivenPolicy.sections(DrivenHome("v", listOf(marker))))
            assertEquals(listOf("a", "b", "c"), api.agePopular().map { it.slug })
            val request = server.takeRequest()
            assertEquals("Bearer token", request.getHeader("Authorization"))
            assertEquals("/v1/me/age-popular?platform=android&limit=10", request.path)
        }
    }

    @Test
    fun wp18a02() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse().setResponseCode(204))
            assertTrue(StoreApi(MemorySession("token"), server.url("/")).agePopular().isEmpty())
        }
    }

    @Test
    fun wp18a03() {
        MockWebServer().use { server ->
            server.start()
            assertTrue(StoreApi(MemorySession(null), server.url("/")).agePopular().isEmpty())
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun wp18a04() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(
                MockResponse().setResponseCode(403).setBody(
                    """{"error":{"code":"profile_required","message":"プロフィールを入力してください"}}""",
                ),
            )
            val api = StoreApi(MemorySession("token"), server.url("/"))
            val error = runCatching { api.acquire("product") }.exceptionOrNull() as ApiException
            assertTrue(ProfileRequired.matches(error.code))
            assertEquals("プロフィールを入力してください", ProfileRequired.MESSAGE)
            assertEquals(Screen.PROFILE, ProfileRequired.destination)
        }
    }
}
