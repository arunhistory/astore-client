package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyTest {
    private val file = BuildFile("id", "universal", 10, "hash", 2, "signer")
    private val build = Build("android", "available", listOf(file))
    private val installed = Installed(1, "signer")
    private val attempt = LoginAttempt("state", "verifier")
    private val latest = StoreBuild("2.0", 2, "id", 10, "hash", "signer")
    private val facts = ApkFacts(10, "hash", ApkMetadata("com.example.app", 2, "signer"))

    @Test
    fun wp9_u01() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun wp9_u02() {
        assertEquals(
            Callback.Invalid,
            Pkce.callback(
                "astore://login?state=other&code=" +
                    "a".repeat(43),
                attempt,
            ),
        )
    }

    @Test
    fun wp9_u03() {
        assertEquals(Callback.Cancelled, Pkce.callback("astore://login?state=state&error=cancelled", attempt))
    }

    @Test
    fun wp9_u09() = assertEquals(AppState.ACQUIRE, StorePolicy.state(false, build, null))

    @Test
    fun wp9_u10() = assertEquals(AppState.INSTALL, StorePolicy.state(true, build, null))

    @Test
    fun wp9_u11() = assertEquals(AppState.UPDATE, StorePolicy.state(true, build, installed))

    @Test
    fun wp9_u12() = assertEquals(AppState.OPEN, StorePolicy.state(true, build, Installed(2, "signer")))

    @Test
    fun wp9_u13() = assertEquals(AppState.HALTED, StorePolicy.state(true, build.copy(status = "halted"), installed))

    @Test
    fun wp9_u14() = assertEquals(AppState.OTHER_SOURCE, StorePolicy.state(true, build, Installed(1, "other")))

    @Test
    fun wp9_u19() {
        assertFalse(StorePolicy.enoughSpace(19, 10))
        assertTrue(StorePolicy.enoughSpace(20, 10))
    }

    @Test
    fun wp9_u20() {
        assertTrue(ApkVerifier.matches(file, "com.example.app", facts))
        assertFalse(ApkVerifier.matches(file, "com.example.app", facts.copy(size = 9)))
    }

    @Test
    fun wp9_u21() {
        assertFalse(ApkVerifier.matches(file, "com.example.app", facts.copy(sha256 = "other")))
    }

    @Test
    fun wp9_u22() {
        assertFalse(
            ApkVerifier.matches(
                file,
                "com.example.app",
                facts.copy(
                    metadata = facts.metadata!!.copy(packageName = "com.other.app"),
                ),
            ),
        )
    }

    @Test
    fun wp9_u23() {
        assertFalse(
            ApkVerifier.matches(
                file,
                "com.example.app",
                facts.copy(
                    metadata = facts.metadata!!.copy(version = 3),
                ),
            ),
        )
    }

    @Test
    fun wp9_u24() {
        assertFalse(
            ApkVerifier.matches(
                file,
                "com.example.app",
                facts.copy(
                    metadata = facts.metadata!!.copy(signer = "other"),
                ),
            ),
        )
    }

    @Test
    fun wp9_u25() {
        assertEquals(2, StorePolicy.updates(listOf(AppState.UPDATE, AppState.OPEN, AppState.UPDATE)))
    }

    @Test
    fun wp9_u26() {
        assertTrue(StorePolicy.automatic(listOf(AppState.UPDATE), false).isEmpty())
    }

    @Test
    fun wp9_u27() {
        assertTrue(StorePolicy.selfUpdate(installed, latest))
        assertFalse(StorePolicy.selfUpdate(installed.copy(signer = "other"), latest))
    }

    @Test
    fun wp9_u28() {
        assertFalse(StorePolicy.selfUpdate(installed.copy(version = 2), latest))
    }

    @Test
    fun wp9_u29() {
        val queue = SerialQueue<String>()
        queue.add("first")
        queue.add("second")
        assertEquals("first", queue.active)
        assertEquals("second", queue.finish())
    }

    @Test
    fun wp9_u30() {
        val queue = SerialQueue<String>()
        queue.add("first")
        queue.add("second")
        assertEquals("second", queue.cancel("first"))
    }
}
