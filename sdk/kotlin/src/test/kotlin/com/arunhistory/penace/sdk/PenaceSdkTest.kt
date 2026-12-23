package com.arunhistory.penace.sdk

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class PenaceSdkTest {
    private val raw = javaClass.classLoader!!.getResource("penace-services-v1.json")!!.readBytes()
    private val vectors = Json.decodeFromString<JsonObject>(String(raw, Charsets.UTF_8))
    private val key = vectors.getValue("services_key").jsonObject
    private val keys = mapOf(key.getValue("kid").jsonPrimitive.content to key.getValue("x_b64url").jsonPrimitive.content)
    private val keysJson = """{"keys":[{"kid":"${key.getValue("kid").jsonPrimitive.content}","x":"${key.getValue("x_b64url").jsonPrimitive.content}"}]}"""

    private class Memory : PenaceStorage {
        val map = HashMap<String, String>()

        override fun get(key: String) = map[key]

        override fun put(
            key: String,
            value: String,
        ) {
            map[key] = value
        }
    }

    // 15 §11.2：vectors の SHA-256 の一致。
    @Test
    fun vectorsHash() {
        val hex = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        assertEquals("21d9b5e1d1c5d4cbbfd72521d1de4fde529a5462e5e456002bbd14152a822d2d", hex)
    }

    private fun check(index: Int): String {
        PenaceTokens.useJca = { false }
        val item = vectors.getValue("tokens").jsonArray[index].jsonObject
        val jws = item.getValue("jws").jsonPrimitive.content
        val payload = String(java.util.Base64.getUrlDecoder().decode(jws.split('.')[1]), Charsets.UTF_8)
        val typ = Json.decodeFromString<JsonObject>(payload).getValue("typ").jsonPrimitive.content
        return try {
            PenaceTokens.verify(
                jws,
                keys,
                typ,
                item["check_aud"]?.jsonPrimitive?.content ?: "jp.arun.kingdom30",
                item.getValue("valid_at").jsonPrimitive.long,
            )
            "ok"
        } catch (e: PenaceTokens.Rejected) {
            e.reason
        }
    }

    private fun expected(index: Int) = vectors.getValue("tokens").jsonArray[index].jsonObject.getValue("expect").jsonPrimitive.content

    // 15 §11.2：vectors tokens 5 件（SDK の確認専用の Ed25519 で）。
    @Test fun token1Account() = assertEquals(expected(0), check(0))

    @Test fun token2Expired() = assertEquals(expected(1), check(1))

    @Test fun token3License() = assertEquals(expected(2), check(2))

    @Test fun token4WrongAudience() = assertEquals(expected(3), check(3))

    @Test fun token5BadSignature() = assertEquals(expected(4), check(4))

    private fun licenseJws() = vectors.getValue("tokens").jsonArray[2].jsonObject.getValue("jws").jsonPrimitive.content

    private fun licenseExp() = vectors.getValue("tokens").jsonArray[2].jsonObject.getValue("claims").jsonObject.getValue("exp").jsonPrimitive.long

    // 15 §11.2：保存した license を exp まで使い、過ぎたら Offline。
    @Test
    fun cachedLicense() =
        runTest {
            PenaceTokens.useJca = { false }
            val storage = Memory()
            var now = licenseExp() - 100
            val keeper =
                LicenseKeeper(storage, "jp.arun.kingdom30", { now }, { Answer(0, keysJson, null) }, { Answer(0, """{"token":"${licenseJws()}"}""", null) })
            val fresh = keeper.license()
            assertTrue(fresh is PenaceResult.Ok && !fresh.value.fromCache)
            val offline = LicenseKeeper(storage, "jp.arun.kingdom30", { now }, { Answer(3, "{}", null) }, { Answer(3, "{}", null) })
            val cached = offline.license()
            assertTrue(cached is PenaceResult.Ok && cached.value.fromCache)
            now = licenseExp() + 1
            assertEquals(PenaceResult.Offline, offline.license())
        }

    // 15 §11.2：鍵を 1 日 1 回だけ取る。
    @Test
    fun keysOncePerDay() =
        runTest {
            var calls = 0
            var now = 1_797_000_000L
            val keeper = LicenseKeeper(Memory(), "a.b", { now }, { calls++; Answer(0, keysJson, null) }, { Answer(3, "{}", null) })
            keeper.keys()
            keeper.keys()
            now += 86_399
            keeper.keys()
            assertEquals(1, calls)
            now += 2
            keeper.keys()
            assertEquals(2, calls)
        }

    // 15 §11.2：StoreMissing・StoreTooOld。
    @Test
    fun storeTooOld() {
        assertEquals(PenaceResult.StoreTooOld, PenaceServices.versionCheck<Unit>(0, 1) { PenaceResult.Ok(Unit) })
        assertEquals(PenaceResult.Ok(Unit), PenaceServices.versionCheck(1, 1) { PenaceResult.Ok(Unit) })
        assertEquals(PenaceResult.StoreTooOld, PenaceServices.versionCheck<Unit>(2, 3) { PenaceResult.Ok(Unit) })
        assertNotNull(PenaceResult.StoreMissing)
    }

    // 15 §11.2：code → 結果の 8 種の対応。
    @Test
    fun codes() {
        assertEquals(PenaceResult.Ok("x"), Codes.map(0, "{}", null) { "x" })
        assertEquals(PenaceResult.NotSignedIn(null), Codes.map(1, "{}", null) { })
        assertEquals(PenaceResult.NotPenaceApp, Codes.map(2, "{}", null) { })
        assertEquals(PenaceResult.Offline, Codes.map(3, "{}", null) { })
        assertEquals(PenaceResult.NotEntitled(null), Codes.map(4, "{}", null) { })
        assertEquals(PenaceResult.Disabled, Codes.map(5, "{}", null) { })
        assertEquals(PenaceResult.RateLimited(12), Codes.map(6, """{"retry_after_sec":12}""", null) { })
        assertEquals(PenaceResult.Failed("x"), Codes.map(7, """{"reason":"x"}""", null) { })
    }

    // 15 §11.2：合流後のマニフェストに <queries> がある（ライブラリの側で確かめる）。
    @Test
    fun manifestQueries() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("<queries>") && manifest.contains("<package android:name=\"com.arunhistory.store\" />"))
    }

    // 20 §15.2：問い合わせ画面の Intent（slug と版つき）。
    @Test
    fun inquiryIntent() {
        assertEquals("astore://support/kingdom30?version=3.0.0%20beta", PenaceSupport.inquiryUri("kingdom30", "3.0.0 beta"))
        assertEquals("com.arunhistory.store", PenaceServices.STORE_PACKAGE)
    }

    // 20 §15.2：PenaceCrash が次の起動で送る。
    @Test
    fun crashSentNextLaunch() =
        runTest {
            val dir = kotlin.io.path.createTempDirectory().toFile()
            val body = PenaceCrash.body(IllegalStateException("x".repeat(300)), 30, "android 16", "Pixel 10a", java.time.Instant.parse("2026-12-23T00:00:00Z"))
            PenaceCrash.file(dir).writeText(body)
            val sent = mutableListOf<String>()
            assertTrue(PenaceCrash.sendPending(dir) { sent += it; PenaceResult.Ok(Unit) })
            val json = Json.decodeFromString<JsonObject>(sent.single())
            assertEquals(setOf("version_code", "os", "model", "message", "stack", "occurred_at"), json.keys)
            assertEquals(200, json.getValue("message").jsonPrimitive.content.length)
            assertTrue(json.getValue("stack").jsonPrimitive.content.startsWith("java.lang.IllegalStateException"))
            assertFalse(PenaceCrash.file(dir).exists())
            assertFalse(PenaceCrash.sendPending(dir) { PenaceResult.Ok(Unit) })
        }

    // 24 §16.2：purchase の結果の 4 つの状態。
    @Test
    fun purchaseStates() {
        val receipt = Receipt("gold", "jws")
        assertEquals(receipt, IapParse.purchaseFound(PenaceResult.Ok(listOf(receipt)), "gold"))
        assertEquals(null, IapParse.purchaseFound(PenaceResult.Ok(emptyList()), "gold"))
        assertEquals(PenaceResult.Ok(PurchaseResult(PurchaseStatus.FAILED)), IapParse.purchaseFailure(7, """{"reason":"x"}""", null))
        assertEquals(PenaceResult.NotSignedIn(null), IapParse.purchaseFailure(1, "{}", null))
        assertEquals(setOf("PAID", "PENDING", "CANCELED", "FAILED"), PurchaseStatus.entries.map { it.name }.toSet())
    }

    // 24 §16.2：owned。
    @Test
    fun owned() {
        val list = IapParse.owned(Json.decodeFromString("""{"items":[{"sku":"gold","receipt":"a.b.c"}]}"""))
        assertEquals(listOf(Receipt("gold", "a.b.c")), list)
    }

    // 24 §16.2：spend の INSUFFICIENT。
    @Test
    fun spendInsufficient() {
        assertEquals(PenaceResult.Ok(SpendResult.Insufficient), IapParse.spend(7, """{"reason":"insufficient"}""", null))
        assertEquals(PenaceResult.Ok(SpendResult.Spent(5, "r")), IapParse.spend(0, """{"balance":5,"receipt":"r"}""", null))
    }
}
