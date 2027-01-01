package com.arunhistory.store

import com.arunhistory.store.services.IPenaceServices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PenaceServiceTest {
    private val signer = "ab".repeat(32)
    private val registry = Registry(listOf(RegistryApp("com.arunhistory.kingdom30", "kingdom30", listOf(signer))))

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // 15 §11.2：呼び出し元が registry にあり指紋が一致すれば通る（PackageManager は偽物）。
    @Test
    fun callerMatches() {
        val found =
            CallerCheck.verify(
                listOf("com.arunhistory.kingdom30"),
                registry,
                "com.arunhistory.store",
            ) { _, h -> h.contentEquals(bytes(signer)) }
        assertEquals("kingdom30", found?.slug)
    }

    // 15 §11.2：指紋が違えば code 2（null）。registry に無い・ストア自身・UID の一部だけ一致も通さない。
    @Test
    fun callerRejected() {
        assertNull(CallerCheck.verify(listOf("com.arunhistory.kingdom30"), registry, "com.arunhistory.store") { _, _ -> false })
        assertNull(CallerCheck.verify(listOf("com.example.other"), registry, "com.arunhistory.store") { _, _ -> true })
        assertNull(CallerCheck.verify(listOf("com.arunhistory.store"), registry, "com.arunhistory.store") { _, _ -> true })
        assertNull(
            CallerCheck.verify(
                listOf("com.arunhistory.kingdom30", "com.example.other"),
                registry,
                "com.arunhistory.store",
            ) { _, _ -> true },
        )
        assertEquals(2, ServiceCodes.NOT_PENACE_APP)
    }

    // 20 §15.2・24 §6.2：AIDL の apiVersion（WP30 で 2、WP40 で 3）と、足したメソッドがある。
    @Test
    fun aidlVersion() {
        assertEquals(4, ServiceCodes.API_VERSION)
        val names = IPenaceServices::class.java.methods.map { it.name }.toSet()
        listOf(
            "unlockAchievement",
            "listAchievements",
            "submitScore",
            "getLeaderboard",
            "reportCrash",
        ).forEach { assertTrue(it, it in names) }
        listOf("getProducts", "getOwned", "getBalance", "spend", "purchase").forEach { assertTrue(it, it in names) }
    }

    // 15 §6.1：1 分に 60 回まで、61 回目は code 6 と次の 1 分までの秒。
    @Test
    fun callLimit() {
        val limit = CallLimit()
        val start = 120_000L
        repeat(60) { assertNull(limit.take(10001, start + it)) }
        assertEquals(60L, limit.take(10001, start + 100))
        assertNull(limit.take(10002, start + 100))
        assertNull(limit.take(10001, start + 60_000))
    }

    // 15 §6.1・20 §9.2：サーバーの答えから code。
    @Test
    fun errorCodes() {
        assertEquals(ServiceCodes.NOT_SIGNED_IN, ServiceErrors.code(401, "unauthenticated"))
        assertEquals(ServiceCodes.NOT_ENTITLED, ServiceErrors.code(404, "not_entitled"))
        assertEquals(ServiceCodes.DISABLED, ServiceErrors.code(503, "services_unavailable"))
        assertEquals(ServiceCodes.TOO_MANY, ServiceErrors.code(429, "rate_limited"))
        assertEquals(ServiceCodes.OUT_OF_RANGE, ServiceErrors.code(400, "out_of_range"))
        assertEquals(ServiceCodes.NOT_FOUND, ServiceErrors.code(404, "not_found"))
        assertEquals(ServiceCodes.OFFLINE, ServiceErrors.code(502, ""))
        assertEquals("""{"reason":"oops"}""", ServiceErrors.json(ServiceCodes.OTHER, "oops", null))
        assertEquals("""{"retry_after_sec":12}""", ServiceErrors.json(ServiceCodes.TOO_MANY, "", 12))
    }

    // 15 §6.4・§7：券は exp まで 60 秒以上、ライセンスは 1 日以上残っていれば同じものを返す。
    @Test
    fun tokenCache() {
        val cache = TokenCache()
        val now = Instant.parse("2026-12-23T00:00:00Z")
        cache.put("a", """{"token":"t","expires_at":"2026-12-23T00:01:30Z"}""")
        assertEquals("""{"token":"t","expires_at":"2026-12-23T00:01:30Z"}""", cache.get("a", now, TokenCache.ACCOUNT_MARGIN))
        assertNull(cache.get("a", now.plusSeconds(31), TokenCache.ACCOUNT_MARGIN))
        cache.put("l", """{"token":"x","lic":"free","expires_at":"2026-12-30T00:00:00Z"}""")
        assertTrue(cache.get("l", now, TokenCache.LICENSE_MARGIN) != null)
        assertNull(cache.get("l", Instant.parse("2026-12-29T00:00:01Z"), TokenCache.LICENSE_MARGIN))
    }

    // 15 §6.6：更新の確認の答え。
    @Test
    fun updateCheck() {
        assertEquals(
            """{"installed_version_code":3,"latest_version_code":5,"update_available":true,"update_required":true}""",
            UpdateCheck.json(3, 5, 4),
        )
        assertFalse(UpdateCheck.available(UpdateCheck.json(5, 5, null)))
    }

    // 入力の形：AIDL の文字はそのまま信じない。
    @Test
    fun inputs() {
        assertNull(ServiceInput.scope("admin"))
        assertEquals(listOf("gold", "gem_10"), ServiceInput.skus("gold,gem_10"))
        // サーバーの SKU は「-」も使える（24 §2）。
        assertEquals(listOf("utamita-a.pro"), ServiceInput.skus("utamita-a.pro"))
        assertNull(ServiceInput.skus("../x"))
        assertNull(ServiceInput.requestId("short"))
        assertNull(ServiceInput.amount(0))
        assertNull(ServiceInput.crash("{"))
    }
}

class VectorsTest {
    // 15 §11.2：vectors の SHA-256 の一致（docs/vectors/penace-services-v1.json.sha256）。
    @Test
    fun vectorsHash() {
        val raw = javaClass.classLoader!!.getResource("penace-services-v1.json")!!.readBytes()
        val hex = java.security.MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        assertEquals("21d9b5e1d1c5d4cbbfd72521d1de4fde529a5462e5e456002bbd14152a822d2d", hex)
    }
}
