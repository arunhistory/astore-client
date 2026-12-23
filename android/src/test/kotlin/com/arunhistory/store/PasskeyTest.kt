package com.arunhistory.store

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasskeyTest {
    private class FakeBridge(private val answer: String?) : PasskeyBridge {
        val created = mutableListOf<String>()
        val got = mutableListOf<String>()

        override suspend fun create(requestJson: String) = answer.also { created += requestJson }

        override suspend fun get(requestJson: String) = answer.also { got += requestJson }
    }

    private val id = "00000000-0000-4000-8000-000000000001"
    private val options = """{"challenge_id":"$id","public_key":{"challenge":"Y2g","rpId":"penaceoc.com"}}"""
    private val credential = """{"id":"AQ","rawId":"AQ","type":"public-key","response":{"clientDataJSON":"e30"}}"""

    // 22 §14.2：偽の Credential Manager で登録とログイン（options を渡し、結果をそのまま送る）。
    @Test
    fun fakeCredentialManager() =
        runBlocking {
            val sent = mutableListOf<Triple<String, String, Boolean>>()
            val bridge = FakeBridge(credential)
            val client =
                PasskeyClient(bridge, { path, body, auth ->
                    sent += Triple(path, body, auth)
                    if (path.endsWith("start")) options else """{"token":"t","expires_at":"x","me":{}}"""
                })
            val raw = client.login(mapOf("device_key" to "k"))
            assertEquals("""{"challenge":"Y2g","rpId":"penaceoc.com"}""", bridge.got.single())
            assertEquals("/v1/app/auth/passkey/finish", sent[1].first)
            assertFalse(sent[1].third)
            val body = Json.decodeFromString<JsonObject>(sent[1].second)
            assertEquals(id, body.getValue("challenge_id").jsonPrimitive.content)
            assertEquals(Json.decodeFromString<JsonObject>(credential), body.getValue("credential").jsonObject)
            assertEquals("k", body.getValue("device_key").jsonPrimitive.content)
            assertTrue(raw!!.contains("token"))

            sent.clear()
            assertTrue(client.register(" Pixel "))
            assertEquals(listOf("/v1/me/passkeys/register/start", "/v1/me/passkeys/register/finish"), sent.map { it.first })
            assertTrue(sent.all { it.third })
            assertEquals("Pixel", Json.decodeFromString<JsonObject>(sent[1].second).getValue("name").jsonPrimitive.content)
            assertEquals(bridge.got.single(), bridge.created.single())

            // 取り消したら finish を送らない。
            sent.clear()
            val cancelled =
                PasskeyClient(FakeBridge(null), { path, _, _ ->
                    sent += Triple(path, "", false)
                    options
                })
            assertNull(cancelled.login(emptyMap()))
            assertFalse(cancelled.register("x"))
            assertEquals(2, sent.size)
        }
}
