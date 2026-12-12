package com.arunhistory.store

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class ApiTest {
    private class MemorySession(var value: String? = "token") : Session {
        override fun token() = value

        override fun invalidate(expected: String?) {
            if (expected == value) value = null
        }
    }

    private lateinit var server: MockWebServer
    private lateinit var session: MemorySession
    private lateinit var api: StoreApi
    private val waits = mutableListOf<Long>()

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        session = MemorySession()
        api = StoreApi(session, server.url("/"), sleep = { waits.add(it) }, random = { 0.0 })
    }

    @After
    fun close() = server.shutdown()

    private fun response(
        code: Int,
        body: String = "",
    ) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    @Test
    fun wp9_u04() {
        response(200, """{"items":[],"next_cursor":null}""")
        api.apps()
        val request = server.takeRequest()
        assertEquals("Bearer token", request.getHeader("Authorization"))
        assertEquals("/v1/apps?os=android", request.path)
    }

    @Test
    fun wp9_u05() {
        response(401)
        assertThrows(ApiException::class.java) { api.apps() }
        assertNull(session.value)
    }

    @Test
    fun wp9_u06() {
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "10"))
        response(200, """{"items":[]}""")
        api.apps()
        assertEquals(listOf(10_000L), waits)
    }

    @Test
    fun wp9_u07() {
        api = StoreApi(session, server.url("/"), sleep = { waits.add(it) }, random = { 1.0 })
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "10"))
        response(200, """{"items":[]}""")
        api.apps()
        assertEquals(listOf(12_000L), waits)
    }

    @Test
    fun wp9_u08() {
        repeat(6) { response(503) }
        assertThrows(ApiException::class.java) { api.apps() }
        assertEquals(5, waits.size)
        assertEquals(6, server.requestCount)
    }

    private val hash =
        MessageDigest.getInstance("SHA-256").digest("abcdef".toByteArray())
            .joinToString("") { "%02x".format(it) }
    private val file = BuildFile("id", "universal", 6, hash, 2, "signer")

    private fun ticket() =
        response(
            200,
            """{"url":"/dl/ticket","expires_at":"date","sha256":"$hash","size_bytes":6,"filename":"a.apk"}""",
        )

    private fun download(part: File) {
        Downloader(api, space = { 1000 }, inspect = {
            ApkFacts(
                it.length(),
                MessageDigest.getInstance("SHA-256").digest(it.readBytes())
                    .joinToString("") { b -> "%02x".format(b) },
                ApkMetadata("com.example.app", 2, "signer"),
            )
        }).run(file, "com.example.app", false, part, { false }, {})
    }

    @Test
    fun wp9_u15() {
        val part = File.createTempFile("apk", ".part")
        try {
            part.writeText("abc")
            ticket()
            server.enqueue(
                MockResponse().setResponseCode(206)
                    .setHeader("Content-Range", "bytes 3-5/6").setBody("def"),
            )
            download(part)
            server.takeRequest()
            assertEquals("bytes=3-", server.takeRequest().getHeader("Range"))
            assertEquals("abcdef", part.readText())
        } finally {
            part.delete()
        }
    }

    @Test
    fun wp9_u16() {
        val part = File.createTempFile("apk", ".part")
        try {
            part.writeText("bad")
            ticket()
            response(200, "abcdef")
            download(part)
            server.takeRequest()
            assertEquals("bytes=3-", server.takeRequest().getHeader("Range"))
            assertEquals("abcdef", part.readText())
        } finally {
            part.delete()
        }
    }

    @Test
    fun wp9_u17() {
        val part = File.createTempFile("apk", ".part")
        try {
            ticket()
            response(403)
            ticket()
            response(200, "abcdef")
            download(part)
            assertEquals(4, server.requestCount)
            assertEquals("abcdef", part.readText())
        } finally {
            part.delete()
        }
    }

    @Test
    fun wp9_u18() {
        val part = File.createTempFile("apk", ".part")
        try {
            repeat(4) {
                ticket()
                response(403)
            }
            assertThrows(DownloadFailure::class.java) { download(part) }
            assertEquals(8, server.requestCount)
        } finally {
            part.delete()
        }
    }

    // 指示書は30件表記だが列挙は31件。統合試験を削らず追加IDで保持する。
    @Test
    fun wp9_x01_tokenToCatalog() {
        session.value = null
        response(
            200,
            """{"token":"new","expires_at":"date","me":{"id":"id","email":"a@example.test","email_verified":true,"display_name":"A"}}""",
        )
        response(
            200,
            """{"items":[{"slug":"app","name":"App","platforms":["android"]}],"next_cursor":null}""",
        )
        val token = api.exchange(TokenRequest("code", "verifier", Device("id", "A", "A", "17")))
        session.value = token.token
        val catalog = api.apps()
        assertEquals("App", catalog.items.single().name)
        assertEquals("/v1/app/token", server.takeRequest().path)
        val req = server.takeRequest()
        assertEquals("Bearer new", req.getHeader("Authorization"))
        assertTrue(req.path!!.contains("os=android"))
    }
}
