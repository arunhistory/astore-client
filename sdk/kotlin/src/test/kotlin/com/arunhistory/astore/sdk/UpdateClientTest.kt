package com.arunhistory.astore.sdk

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class UpdateClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: UpdateClient

    @Before fun setup() {
        server = MockWebServer()
        server.start()
        client = UpdateClient(server.url("/"))
    }

    @After fun close() {
        server.shutdown()
    }

    private fun runCheck(): SdkUpdate {
        val done = CountDownLatch(1)
        var result: Result<SdkUpdate>? = null
        val block: suspend () -> SdkUpdate = { client.check("kingdom", 1) }
        block.startCoroutine(object : Continuation<SdkUpdate> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<SdkUpdate>) {
                result = value
                done.countDown()
            }
        })
        assertTrue(done.await(12, TimeUnit.SECONDS))
        return checkNotNull(result).getOrThrow()
    }

    private fun payload(available: Boolean, required: Boolean) =
        """{"latest":{"version_name":"2.0.0","version_code":2},"update_available":$available,"required":$required,"changelog":"更新","store_url":"astore://app/kingdom","notice":null}"""

    @Test fun updateAvailable() {
        server.enqueue(MockResponse().setBody(payload(true, false)))
        val result = runCheck()
        assertTrue(result.updateAvailable)
        assertFalse(result.required)
        assertEquals(2L, result.latest?.versionCode)
        val request = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("/v1/sdk/update?app=kingdom&platform=android&version_code=1", request.path)
    }

    @Test fun noUpdate() {
        server.enqueue(MockResponse().setBody(payload(false, false)))
        val result = runCheck()
        assertNull(result.error)
        assertFalse(result.updateAvailable)
        assertFalse(result.required)
    }

    @Test fun required() {
        server.enqueue(MockResponse().setBody(payload(true, true)))
        val result = runCheck()
        assertNull(result.error)
        assertTrue(result.required)
    }

    @Test fun failure() {
        server.enqueue(MockResponse().setResponseCode(503))
        assertNotNull(runCheck().error)
    }

    @Test fun rateLimit() {
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals("確認回数の上限に達しました", runCheck().error)
        assertEquals(1, server.requestCount)
    }

    @Test fun invalidResponse() {
        server.enqueue(MockResponse().setBody("{broken"))
        assertNotNull(runCheck().error)
    }
}
