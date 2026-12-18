package com.arunhistory.store

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

class NativeAuthTest {
    private class MemoryVault : NativeSession {
        var value: String? = null
        var owner: String? = null
        var rotated = 0L
        var key: String? = null

        override fun token() = value

        override fun identity() = owner

        override fun deviceKey(): String = AuthPolicy.deviceKey(key).also { key = it }

        override fun rotatedAt() = rotated

        override fun saveToken(
            value: String,
            at: Long,
        ) {
            this.value = value
            owner = AuthPolicy.fingerprint(value)
            rotated = at
        }

        override fun replaceToken(
            expected: String,
            value: String,
            at: Long,
        ): Boolean {
            if (this.value != expected) return false
            this.value = value
            rotated = at
            return true
        }

        override fun <T> rotating(action: () -> T) = action()

        override fun invalidate(expected: String?) {
            if (value == expected) {
                value = null
                owner = null
            }
        }
    }

    private lateinit var server: MockWebServer
    private lateinit var vault: MemoryVault
    private lateinit var api: StoreApi
    private lateinit var auth: NativeAuthApi
    private var now = 200_000_000L
    private val me = """{"id":"id","email":"user@example.test","email_verified":false,"display_name":"A"}"""

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        vault = MemoryVault()
        api = StoreApi(vault, server.url("/"), sleep = {}, random = { 0.0 })
        auth = NativeAuthApi(api, vault) { now }
    }

    @After
    fun close() = server.shutdown()

    private fun response(
        code: Int,
        body: String,
    ) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    private fun grant(
        status: Int = 200,
        token: String = "new",
    ) {
        response(status, """{"token":"$token","expires_at":"date","me":$me}""")
    }

    @Test
    fun wp19a01() {
        val first = vault.deviceKey()
        val restarted = MemoryVault().apply { key = vault.key }
        assertEquals(43, first.length)
        assertEquals(first, restarted.deviceKey())
        assertNotEquals(first, MemoryVault().deviceKey())
    }

    @Test
    fun wp19a02() {
        grant()
        val result = auth.login("user@example.test", "fixture-password", "fixture")
        assertTrue(result is LoginOutcome.SignedIn)
        assertEquals("new", vault.token())
        assertEquals(Screen.HOME, AuthPolicy.loginScreen(result))
        assertEquals("/v1/app/auth/login", server.takeRequest().path)
    }

    @Test
    fun wp19a03() {
        response(200, """{"challenge_id":"id","purpose":"new_device","email_hint":"u***@example.test"}""")
        val result = auth.login("user@example.test", "fixture-password", "fixture")
        assertEquals("new_device", (result as LoginOutcome.Challenge).value.purpose)
        assertEquals(Screen.CODE, AuthPolicy.loginScreen(result))
        assertNull(vault.token())
    }

    @Test
    fun wp19a04() {
        for (value in listOf("12345", "1234567", "12a456", "１２３４５６")) {
            assertFalse(AuthPolicy.code(value))
            assertTrue(runCatching { auth.verifyLogin("id", value) }.isFailure)
        }
        assertTrue(AuthPolicy.code("000000"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun wp19a05() {
        assertFalse(AuthPolicy.resendReady(60_999, 1000))
        assertTrue(AuthPolicy.resendReady(61_000, 1000))
    }

    @Test
    fun wp19a06() {
        val today = LocalDate.parse("2026-12-13")
        val input = ProfileRequest("2009-12-13", "female", false)
        assertEquals(17, AuthPolicy.age(input.birth_date, today))
        assertFalse(AuthPolicy.profileValid(input, today))
        assertTrue(AuthPolicy.profileValid(input.copy(guardian_consent = true), today))
        assertTrue(AuthPolicy.profileValid(input.copy(birth_date = "2008-12-13"), today))
    }

    private fun consentModel(): ConsentModel {
        val kinds = listOf("terms", "privacy")
        return ConsentModel(
            kinds,
            kinds.associateWith {
                LegalView(
                    LegalDoc("$it-latest", it, "2", "body", "2026-12-13T00:00:00Z", true),
                    LegalSource.LATEST,
                )
            },
        )
    }

    @Test
    fun wp19a07() {
        val model = consentModel()
        assertNull(AuthPolicy.signupIds(model))
        assertNull(AuthPolicy.signupIds(model.check("terms", true)))
        val ids = AuthPolicy.signupIds(model.check("terms", true).check("privacy", true))
        assertEquals(listOf("terms-latest", "privacy-latest"), ids)
    }

    @Test
    fun wp19a08() {
        grant(201)
        val ids = requireNotNull(AuthPolicy.signupIds(consentModel().check("terms", true).check("privacy", true)))
        val result =
            auth.signup(
                SignupRequest(
                    "user@example.test", "fixture-password", "A", "2000-01-01", "none", false,
                    ids, false, vault.deviceKey(), "fixture",
                ),
            )
        assertEquals("new", vault.token())
        assertEquals(Screen.CODE, AuthPolicy.signedInScreen(result, true))
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("terms-latest") && body.contains("privacy-latest"))
    }

    @Test
    fun wp19a09() {
        vault.saveToken("old", now - AuthPolicy.ROTATION_MS)
        val owner = vault.identity()
        response(200, """{"token":"new","expires_at":"date"}""")
        auth.refreshIfDue()
        assertEquals("new", vault.token())
        assertEquals(now, vault.rotatedAt())
        assertEquals(owner, vault.identity())
        response(200, me)
        api.get<Me>("/v1/me")
        assertEquals("/v1/app/session/refresh", server.takeRequest().path)
        assertEquals("Bearer new", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun wp19a10() {
        vault.saveToken("old", now - AuthPolicy.ROTATION_MS + 1)
        auth.refreshIfDue()
        assertEquals("old", vault.token())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun wp19a11() {
        vault.saveToken("old", now)
        val rotating =
            object : Session by vault {
                override fun afterRotation(): String? {
                    vault.replaceToken("old", "new", now)
                    return vault.token()
                }
            }
        val client = StoreApi(rotating, server.url("/"), sleep = {})
        response(401, """{"error":{"code":"token_rotated","message":"retry"}}""")
        response(401, """{"error":{"code":"token_rotated","message":"retry"}}""")
        assertTrue(runCatching { client.get<Me>("/v1/me") }.isFailure)
        assertEquals("Bearer old", server.takeRequest().getHeader("Authorization"))
        assertEquals("Bearer new", server.takeRequest().getHeader("Authorization"))
        assertEquals(2, server.requestCount)
        assertEquals("new", vault.token())
    }

    @Test
    fun wp19a12() {
        vault.saveToken("old", now)
        response(401, """{"error":{"code":"unauthenticated","message":"login"}}""")
        val error = runCatching { api.get<Me>("/v1/me") }.exceptionOrNull() as ApiException
        assertEquals(401, error.status)
        assertNull(vault.token())
        assertNull(vault.identity())
    }

    @Test
    fun wp19a13() {
        response(202, """{"challenge_id":"reset-id"}""")
        val challenge = auth.resetRequest("user@example.test")
        assertEquals("reset-id", challenge.challenge_id)
        assertNull(vault.token())
        grant()
        auth.resetConfirm(challenge.challenge_id, "123456", "new-fixture-password", "fixture")
        assertEquals("new", vault.token())
        assertEquals("/v1/app/auth/reset/request", server.takeRequest().path)
        assertEquals("/v1/app/auth/reset/confirm", server.takeRequest().path)
    }

    @Test
    fun wp19a14() {
        val root = File(requireNotNull(System.getProperty("astore.android.source")))
        assertTrue(root.isDirectory)
        val sources = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(sources.isNotEmpty())
        assertTrue(sources.none { it.readText().contains("/app-login") })
        assertFalse(root.resolve("AndroidManifest.xml").readText().contains("android:host=\"login\""))
    }

    @Test
    fun factorRequiredOnTrustedDeviceAndBackupSentSeparately() {
        response(200, """{"challenge_id":"id","purpose":"totp"}""")
        val result = auth.login("user@example.test", "fixture-password", "fixture")
        assertEquals(Screen.CODE, AuthPolicy.loginScreen(result))
        assertEquals("totp", (result as LoginOutcome.Challenge).value.purpose)
        assertNull(vault.token())
        server.takeRequest()
        grant()
        auth.verifyFactor("id", "01234567")
        val check = server.takeRequest()
        assertEquals("/v1/app/auth/login/totp", check.path)
        val body = check.body.readUtf8()
        assertTrue(body.contains("\"recovery_code\":\"01234567\""))
        assertFalse(body.contains("\"code\":"))
        assertTrue(body.contains(vault.deviceKey()))
        assertEquals("new", vault.token())
    }

    @Test
    fun secondFactorCannotReplaceResetEmailCode() {
        grant()
        auth.resetConfirm("id", "123456", "new-fixture-password", "fixture", "001234")
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"code\":\"123456\""))
        assertTrue(body.contains("\"totp_code\":\"001234\""))
        assertFalse(body.contains("recovery_code"))
        assertTrue(runCatching { auth.verifyFactor("id", "1234567") }.isFailure)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun signupTransmitsExplicitFalse() {
        grant(201)
        auth.signup(
            SignupRequest(
                "user@example.test", "fixture-password", "A", "2000-01-01", "none", false,
                listOf("terms", "privacy"), false, vault.deviceKey(), "fixture",
                "fixture-question", "fixture-answer", false, false,
            ),
        )
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"promo_inbox\":false"))
        assertTrue(body.contains("\"crash_reports\":false"))
        assertTrue(body.contains("\"secret_question\""))
        assertTrue(body.contains("\"secret_answer\""))
    }

    @Test
    fun firstPreferencesPatchIsExplicitAndSingle() {
        val initial = NotificationSettings(false, false, false, false, false)
        assertTrue(initial.needsChoice)
        assertTrue(runCatching { initial.changes(null, false, false) }.isFailure)
        val consented = initial.copy(promo_inbox_asked = true, crash_reports_asked = true)
        assertFalse(consented.needsChoice)
        assertTrue(consented.changes(false, false, false).isEmpty())
        vault.saveToken("old", now)
        response(204, "")
        val account = AccountApi(api, requireNotNull(vault.identity()))
        account.settings(initial.changes(false, true, false))
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/v1/me/settings", patch.path)
        assertEquals("""{"promo_inbox":false,"crash_reports":true}""", patch.body.readUtf8())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun staleSessionCannotSaveOrVerify() {
        vault.saveToken("old", now)
        val account = AccountApi(api, requireNotNull(vault.identity()))
        vault.saveToken("next", now)
        assertTrue(runCatching { account.disable("123456") }.isFailure)
        assertTrue(runCatching { account.saveAddress(null) }.isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun mistakenCurrentPasswordDoesNotEndSession() {
        vault.saveToken("old", now)
        response(401, """{"error":{"code":"invalid_credentials","message":"retry"}}""")
        val account = AccountApi(api, requireNotNull(vault.identity()))
        assertTrue(runCatching { account.start("wrong") }.isFailure)
        assertEquals("old", vault.token())
    }

    @Test
    fun enrollmentChecksUriBeforeAcceptingTenCodes() {
        vault.saveToken("old", now)
        val account = AccountApi(api, requireNotNull(vault.identity()))
        val secret = "A".repeat(32)
        val uri = "otpauth://totp/PenACE.oc:test?secret=$secret&issuer=PenACE.oc&digits=6&period=30&algorithm=SHA1"
        response(200, """{"secret_b32":"$secret","otpauth_uri":"$uri"}""")
        account.setup()
        val codes = (0..9).joinToString(",") { "\"0000-000$it\"" }
        response(200, """{"recovery_codes":[$codes]}""")
        assertEquals(10, account.issue("123456", false).size)
        assertEquals("/v1/me/2fa/setup", server.takeRequest().path)
        assertEquals("/v1/me/2fa/enable", server.takeRequest().path)
    }
}
