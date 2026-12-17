package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DrivenTest {
    private fun section(
        id: String,
        kind: String,
    ) = HomeSection(id, kind, id)

    private val saved = DrivenHome("v", listOf(section("a", "new")))

    @Test
    fun wp9_u31() {
        val home = DrivenHome("v", listOf(section("a", "new"), section("b", "video"), section("c", "apps")))
        assertEquals(listOf("a", "c"), DrivenPolicy.sections(home).map { it.id })
    }

    @Test
    fun wp9_u32() {
        val home = DrivenHome("v", listOf(section("c", "apps"), section("a", "new"), section("b", "banner")))
        assertEquals(listOf("c", "a", "b"), DrivenPolicy.sections(home).map { it.id })
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val decoded =
            json.decodeFromString<HomeSection>(
                """{"id":"d","kind":"ranking","title":"人気","more":{"list":"apps","sort":"popular","genre":"game"}}""",
            )
        assertEquals(HomeMore("apps", "popular", "game"), decoded.more)
        assertEquals(mapOf("sort" to "popular", "genre" to "game"), decoded.more?.query())
        assertNull(section("a", "banner").more)
        assertTrue(HomeMore("featured").valid())
        assertFalse(HomeMore("video").valid())
    }

    @Test
    fun wp9_u33() {
        assertEquals(saved, DrivenPolicy.home(null, saved))
        assertNull(DrivenPolicy.home(null, null))
    }

    @Test
    fun wp9_u34() {
        val config = DrivenConfig(texts = mapOf("home.title" to "新", "other" to "x", "login.lead" to ""))
        assertEquals("新", DrivenPolicy.text(config, "home.title"))
        assertNull(DrivenPolicy.text(config, "other"))
        assertEquals("PenACE.oc にログイン", DrivenPolicy.text(config, "login.lead"))
    }

    @Test
    fun wp9_u35() {
        assertEquals(AccessMode.MAINTENANCE, DrivenPolicy.access(DrivenConfig(maintenance = Maintenance(true)), 1))
        assertEquals(AccessMode.NORMAL, DrivenPolicy.access(DrivenConfig(), 1))
    }

    @Test
    fun wp9_u36() {
        val config = DrivenConfig(min_store_version_code = 2)
        assertEquals(AccessMode.REQUIRED, DrivenPolicy.access(config, 1))
        assertEquals(AccessMode.NORMAL, DrivenPolicy.access(config, 2))
    }

    @Test
    fun wp9_u37() {
        val latest = StoreBuild("2", 2, "id", 1, "hash", "signer")
        assertTrue(StorePolicy.selfUpdate(Installed(1, "signer"), latest))
        assertFalse(StorePolicy.selfUpdate(Installed(1, "other"), latest))
    }

    @Test
    fun wp9_u38() {
        val file = File.createTempFile("apk", ".part")
        try {
            val expected = BuildFile("id", "universal", 1, "expected", 2, "signer")
            val facts = ApkFacts(1, "wrong", ApkMetadata("app", 2, "signer"))
            assertFalse(DrivenPolicy.verifiedPart(file, ApkVerifier.matches(expected, "app", facts)))
            assertFalse(file.exists())
        } finally {
            file.delete()
        }
    }

    @Test
    fun wp9_u39() {
        assertFalse(DrivenPolicy.installAllowed(false, false, true))
        assertFalse(DrivenPolicy.installAllowed(false, true, false))
        assertTrue(DrivenPolicy.installAllowed(false, false, false))
        assertTrue(DrivenPolicy.installAllowed(true, true, false))
    }

    @Test
    fun wp9_u40() {
        assertEquals("タップして PenACE.oc を更新", DrivenPolicy.confirmationTitle(true))
    }
}
