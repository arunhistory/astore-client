package com.arunhistory.store

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

// 家族・お問い合わせ・パスキーは、ユーザー ID ではなくログインの持ち主（AccountApi.identity）で照合する。
// ユーザー ID を渡すと、サーバーへ送る前に必ず「ログインし直して」で止まっていた（1.3.0 の不具合）。
class AccountIdentityTest {
    private class MemorySession(val value: String = "token-a") : Session {
        override fun token() = value

        override fun identity() = "fingerprint-of-$value"

        override fun invalidate(expected: String?) = Unit
    }

    private lateinit var server: MockWebServer
    private lateinit var api: StoreApi
    private val session = MemorySession()

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        api = StoreApi(session, server.url("/"), sleep = {}, random = { 0.0 })
    }

    @After
    fun close() = server.shutdown()

    @Test
    fun familyUsesLoginIdentity() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"parents":[],"children":[]}"""))
        val account = AccountApi(api, requireNotNull(session.identity()))
        val family = FamilyApi(api, account.identity).family()
        assertEquals(0, family.children.size)
        assertEquals("/v1/me/family", server.takeRequest().path)
    }

    @Test
    fun supportUsesLoginIdentity() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"items":[]}"""))
        val account = AccountApi(api, requireNotNull(session.identity()))
        SupportApi(api, account.identity).list()
        assertEquals("/v1/me/tickets", server.takeRequest().path)
    }

    @Test
    fun userIdIsNotAnIdentity() {
        val failure = assertThrows(ApiException::class.java) { FamilyApi(api, "user-uuid").family() }
        assertEquals("unauthenticated", failure.code)
        assertEquals(0, server.requestCount)
    }
}
