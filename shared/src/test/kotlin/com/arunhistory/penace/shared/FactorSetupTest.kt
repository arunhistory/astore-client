package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactorSetupTest {
    @Test
    fun validateTotpParameters() {
        val secret = "A".repeat(32)
        val uri =
            "otpauth://totp/PenACE.oc:example?secret=$secret" +
                "&issuer=PenACE.oc&digits=6&period=30&algorithm=SHA1"
        assertTrue(FactorSetup.matches(uri, secret))
        assertFalse(FactorSetup.matches(uri, "B".repeat(32)))
        assertFalse(FactorSetup.matches(uri.replace("period=30", "period=60"), secret))
        assertFalse(FactorSetup.matches("$uri&secret=$secret", secret))
        assertFalse(FactorSetup.matches(uri.replace("otpauth", "https"), secret))
    }

    @Test
    fun backupFormatKeepsLeadingZero() {
        assertEquals("0123-4567", FactorSetup.formatted("01234567"))
        assertEquals("0123-4567", FactorSetup.formatted("0123-4567"))
        assertTrue(runCatching { FactorSetup.formatted("1234567") }.isFailure)
    }
}
