package com.arunhistory.penace.sdk

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

// 29 §6。試験用の鍵で署名した証明を使う。
class SubscriptionsTest {
    private val url = Base64.getUrlEncoder().withoutPadding()
    private val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val known = mapOf("k1" to url.encodeToString(pair.public.encoded.takeLast(32).toByteArray()))
    private val start = 1_800_000_000L

    private class Memory : PenaceStorage {
        val items = HashMap<String, String>()

        override fun get(key: String) = items[key]

        override fun put(
            key: String,
            value: String,
        ) {
            items[key] = value
        }
    }

    @Before fun before() {
        PenaceTokens.useJca = { false }
    }

    @After fun after() {
        PenaceTokens.useJca = { false }
    }

    private fun receipt(
        feature: String,
        exp: Long,
        app: String = "jp.arun.utamita",
        typ: String = "subscription",
    ): String {
        val head = url.encodeToString("""{"alg":"EdDSA","typ":"JWT","kid":"k1"}""".toByteArray())
        val body = url.encodeToString("""{"sub":"s","app":"$app","typ":"$typ","feature":"$feature","sku":"utamita.pro","iat":1,"exp":$exp}""".toByteArray())
        val sign = Signature.getInstance("Ed25519").apply { initSign(pair.private) }
        sign.update("$head.$body".toByteArray())
        return "$head.$body." + url.encodeToString(sign.sign())
    }

    private fun answer(vararg receipts: String) = Answer(0, receipts.joinToString(",", "{\"items\":[", "]}") { """{"receipt":"$it"}""" }, null)

    private fun features(result: PenaceResult<List<Subscribed>>) = (result as PenaceResult.Ok).value.map { it.feature }

    @Test
    fun onlyGenuineReceipts() =
        runTest {
            val good = receipt("pro", start + 100)
            val list =
                answer(
                    good,
                    receipt("expired", start),
                    receipt("other", start + 100, app = "jp.arun.other"),
                    receipt("license", start + 100, typ = "license"),
                    good.dropLast(4) + "AAAA",
                )
            val keeper = SubscriptionKeeper(Memory(), "jp.arun.utamita", { start }, { known }, { list })
            assertEquals(listOf("pro"), features(keeper.current()))
        }

    @Test
    fun offlineUntilExpiry() =
        runTest {
            val storage = Memory()
            var now = start
            var reply = answer(receipt("pro", start + 1000))
            val keeper = SubscriptionKeeper(storage, "jp.arun.utamita", { now }, { known }, { reply })
            assertEquals(listOf("pro"), features(keeper.current()))
            reply = Answer(3, "{}", null)
            now = start + 999
            val cached = keeper.current()
            assertTrue((cached as PenaceResult.Ok).value.single().fromCache)
            now = start + 1000
            assertEquals(emptyList<String>(), features(keeper.current()))
            // 時計を戻しても使えない。
            now = start - 1000
            assertEquals(PenaceResult.Offline, keeper.current())
        }

    @Test
    fun endedOrSignedOutClearsCache() =
        runTest {
            val storage = Memory()
            var reply = answer(receipt("pro", start + 1000))
            val keeper = SubscriptionKeeper(storage, "jp.arun.utamita", { start }, { known }, { reply })
            keeper.current()
            reply = answer()
            assertEquals(emptyList<String>(), features(keeper.current()))
            reply = Answer(3, "{}", null)
            assertEquals(emptyList<String>(), features(keeper.current()))
            reply = answer(receipt("pro", start + 1000))
            keeper.current()
            reply = Answer(1, "{}", null)
            assertEquals(PenaceResult.NotSignedIn(null), keeper.current())
            reply = Answer(3, "{}", null)
            assertEquals(emptyList<String>(), features(keeper.current()))
        }

    @Test
    fun plans() {
        val json = """{"items":[{"sku":"utamita.pro","name":"プロ","description":"","price_jpy":500,"period":"month","trial_days":3,"features":["pro"],"owned":false}]}"""
        assertEquals(
            listOf(Plan("utamita.pro", "プロ", "", 500, "month", 3, listOf("pro"), false)),
            SubscriptionParse.plans(Json.decodeFromString(json)),
        )
    }
}
