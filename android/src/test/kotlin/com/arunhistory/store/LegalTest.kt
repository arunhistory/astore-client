package com.arunhistory.store

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LegalTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var api: StoreApi
    private lateinit var store: LegalStore
    private lateinit var directory: File
    private val assets = mutableMapOf<String, String>()

    private fun file(kind: String) = directory.resolve("$kind.json")

    private fun doc(
        kind: String = "terms",
        id: String = "bundled",
        day: String = "12",
        body: String = "本文",
    ) = LegalDoc(id, kind, "1.0", body, "2026-12-${day}T00:00:00Z", true)

    private fun raw(doc: LegalDoc) = Json.encodeToString(doc)

    private fun bundled(doc: LegalDoc) {
        assets["legal/${doc.kind}.json"] = raw(doc)
    }

    private fun saved(doc: LegalDoc) {
        file(doc.kind).writeText(raw(doc))
    }

    private fun response(
        code: Int,
        body: String = "",
    ) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private fun disconnect() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
    }

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val session =
            object : Session {
                override fun token() = "fixture-token"

                override fun invalidate(expected: String?) = Unit
            }
        api =
            StoreApi(
                session,
                server.url("/"),
                OkHttpClient.Builder().retryOnConnectionFailure(false).build(),
                sleep = {},
                random = { 0.0 },
            )
        directory = temporary.newFolder()
        val files =
            object : LegalFiles {
                override fun read(kind: String): String? = file(kind).takeIf { it.exists() }?.readText()

                override fun write(
                    kind: String,
                    text: String,
                ) {
                    file(kind).writeText(text)
                }

                override fun delete(kind: String) {
                    file(kind).delete()
                }
            }
        store = LegalStore(files, api, assets::get)
    }

    @After
    fun close() = server.shutdown()

    @Test
    fun wp16_u01() {
        bundled(doc())
        disconnect()
        val result = store.refresh("terms")
        assertEquals(LegalSource.BUNDLED, result?.source)
        assertEquals("bundled", result?.doc?.document_id)
    }

    @Test
    fun wp16_u02() {
        bundled(doc())
        saved(doc(id = "saved"))
        assertEquals(LegalSource.SAVED, store.local("terms")?.source)
    }

    @Test
    fun wp16_u03() {
        bundled(doc())
        saved(doc(id = "saved", day = "01"))
        assertEquals(LegalSource.BUNDLED, store.local("terms")?.source)
    }

    @Test
    fun wp16_u04() {
        saved(doc(id = "old", day = "01"))
        val latest = doc(id = "new")
        response(200, raw(latest))
        assertEquals(LegalView(latest, LegalSource.LATEST), store.refresh("terms"))
        assertEquals(latest, Json.decodeFromString<LegalDoc>(file("terms").readText()))
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun wp16_u05() {
        val old = doc(id = "saved")
        saved(old)
        assertTrue(file("terms").setLastModified(1_600_000_000_000L))
        val before = file("terms").lastModified()
        response(200, raw(old))
        assertEquals(LegalSource.LATEST, store.refresh("terms")?.source)
        assertEquals(before, file("terms").lastModified())
    }

    @Test
    fun wp16_u06() {
        saved(doc(id = "saved"))
        response(404)
        assertEquals(LegalSource.SAVED, store.refresh("terms")?.source)
        assertTrue(file("terms").exists())
    }

    @Test
    fun wp16_u07() {
        saved(doc(id = "saved"))
        response(200, raw(doc(kind = "privacy")))
        assertEquals(LegalView(doc(id = "saved"), LegalSource.SAVED), store.refresh("terms"))
    }

    @Test
    fun wp16_u08() {
        response(200, raw(doc(body = "")))
        assertNull(store.refresh("terms"))
        assertFalse(file("terms").exists())
    }

    @Test
    fun wp16_u09() {
        response(200, raw(doc(body = "あ".repeat(90_000))))
        assertNull(store.refresh("terms"))
        assertFalse(file("terms").exists())
    }

    @Test
    fun wp16_u10() {
        bundled(doc())
        file("terms").writeText("{broken")
        assertEquals(LegalSource.BUNDLED, store.local("terms")?.source)
        assertFalse(file("terms").exists())
    }

    @Test
    fun wp16_u11() {
        disconnect()
        assertNull(store.refresh("terms"))
    }

    @Test
    fun wp16_u12() {
        LegalKinds.names.keys.forEach { response(200, raw(doc(kind = it))) }
        store.prefetchAll()
        assertEquals(4, server.requestCount)
        assertTrue(LegalKinds.names.keys.all { file(it).exists() })
        LegalKinds.names.keys.forEach {
            assertEquals("/v1/legal/$it", server.takeRequest().path)
        }
    }

    @Test
    fun wp16_u13() {
        response(200, raw(doc(kind = "terms")))
        repeat(6) { response(503) }
        response(200, raw(doc(kind = "license")))
        response(200, raw(doc(kind = "guidelines")))
        store.prefetchAll()
        assertFalse(file("privacy").exists())
        assertTrue(listOf("terms", "license", "guidelines").all { file(it).exists() })
        assertEquals(9, server.requestCount)
    }

    @Test
    fun wp16_u14() {
        val legal = mutableListOf<String>()
        val web = mutableListOf<String>()
        LegalRouter.open("/legal/privacy", { legal.add(it) }, { web.add(it) })
        assertEquals(listOf("privacy"), legal)
        assertTrue(web.isEmpty())
    }

    @Test
    fun wp16_u15() {
        val legal = mutableListOf<String>()
        val web = mutableListOf<String>()
        listOf("/legal/refund", "/help").forEach {
            LegalRouter.open(it, { kind -> legal.add(kind) }, { path -> web.add(path) })
        }
        assertTrue(legal.isEmpty())
        assertEquals(listOf("/legal/refund", "/help"), web)
    }

    private fun checkedModel(): ConsentModel {
        response(200, raw(doc(id = "terms-id")))
        response(200, raw(doc(kind = "privacy", id = "privacy-id")))
        return ConsentModel(listOf("terms", "privacy")).refresh(store)
            .check("terms", true).check("privacy", true)
    }

    @Test
    fun wp16_u16() {
        val model = checkedModel()
        assertTrue(model.canSubmit)
        val me = Me("id", "fixture@example.test", true, "Fixture")
        response(200, Json.encodeToString(me))
        val result = model.submit(api, store)
        assertEquals(me, result.me)
        assertTrue(result.me!!.consent_required.isEmpty())
        repeat(2) { server.takeRequest() }
        val request = server.takeRequest()
        assertEquals("/v1/me/consents", request.path)
        assertEquals("POST", request.method)
        assertEquals("Bearer fixture-token", request.getHeader("Authorization"))
        val input = Json.decodeFromString<ConsentRequest>(request.body.readUtf8())
        assertEquals(listOf("terms-id", "privacy-id"), input.document_ids)
    }

    @Test
    fun wp16_u17() {
        val model =
            checkedModel().update(
                "privacy",
                LegalView(doc(kind = "privacy", id = "privacy-id"), LegalSource.SAVED),
            )
        assertFalse(model.canSubmit)
        assertFalse(model.check("privacy", true).canSubmit)
    }

    @Test
    fun wp16_u18() {
        val model = checkedModel()
        response(409)
        response(200, raw(doc(id = "terms-new")))
        response(200, raw(doc(kind = "privacy", id = "privacy-new")))
        val result = model.submit(api, store)
        assertTrue(result.changed)
        assertNull(result.me)
        assertTrue(result.model.checked.isEmpty())
        assertFalse(result.model.canSubmit)
        assertEquals("terms-new", result.model.views["terms"]?.doc?.document_id)
        assertEquals("privacy-new", result.model.views["privacy"]?.doc?.document_id)
        assertEquals(5, server.requestCount)
    }

    @Test
    fun wp16_u19() {
        val model = checkedModel()
        response(500)
        val result = model.submit(api, store)
        assertFalse(result.changed)
        assertNull(result.me)
        assertEquals(model.checked, result.model.checked)
        assertTrue(result.model.canSubmit)
    }

    @Test
    fun wp16_u20() {
        val model = checkedModel()
        response(400, """{"error":{"code":"invalid_input","message":"x"}}""")
        response(200, raw(doc(id = "terms-new")))
        response(200, raw(doc(kind = "privacy", id = "privacy-new")))
        val result = model.submit(api, store)
        assertTrue(result.changed)
        assertTrue(result.model.checked.isEmpty())
        assertEquals("terms-new", result.model.views["terms"]?.doc?.document_id)
    }
}
