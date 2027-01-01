package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdateTest {
    private val signed = OperatorSignature("statement", "signature", "key")

    private fun build(
        code: Long,
        signoff: OperatorSignature?,
        signer: String = "aa",
    ) = StoreBuild("1.3.4", code, "id", 1, "sha", signer, signoff = signoff)

    @Test
    fun askedInstallsWhileOpen() {
        assertEquals(SelfStep.INSTALL, SelfUpdatePolicy.step(false, true, true, false))
        assertEquals(SelfStep.INSTALL, SelfUpdatePolicy.step(true, false, true, false))
    }

    @Test
    fun automaticWaitsUntilClosed() {
        assertEquals(SelfStep.PREPARED, SelfUpdatePolicy.step(false, false, true, false))
        assertEquals(SelfStep.INSTALL, SelfUpdatePolicy.step(false, false, false, false))
    }

    @Test
    fun busyKeepsTheRequest() {
        assertEquals(SelfStep.WAIT, SelfUpdatePolicy.step(false, true, true, true))
        assertEquals(SelfStep.WAIT, SelfUpdatePolicy.step(true, false, true, true))
        assertEquals(SelfStep.WAIT, SelfUpdatePolicy.step(false, false, false, true))
    }

    @Test
    fun unsignedIsNotDownloadedOrOffered() {
        val own = Installed(10303, "AA")
        assertTrue(SelfUpdatePolicy.unsigned(null, false))
        assertFalse(SelfUpdatePolicy.unsigned(null, true))
        assertFalse(SelfUpdatePolicy.unsigned(signed, false))
        assertFalse(SelfUpdatePolicy.offered(own, build(10304, null), false))
        assertTrue(SelfUpdatePolicy.offered(own, build(10304, signed), false))
    }

    @Test
    fun onlyNewerFromTheSameSignerIsOffered() {
        val own = Installed(10304, "aa")
        assertFalse(SelfUpdatePolicy.offered(own, build(10304, signed), false))
        assertFalse(SelfUpdatePolicy.offered(own, build(10305, signed, "bb"), false))
        assertFalse(SelfUpdatePolicy.offered(null, build(10305, signed), false))
        assertFalse(SelfUpdatePolicy.offered(own, null, false))
    }

    @Test
    fun freshSignatureReachesTheFile() {
        assertEquals(signed, build(10304, signed).file().signoff)
    }
}
