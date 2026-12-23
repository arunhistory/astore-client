package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AgeConfirmationTest {
    @Test
    fun preregistrationAndAcquisitionUseSameAgeBoundary() {
        val today = LocalDate.of(2026, 12, 17)
        val policy = AgeConfirmationPolicy
        assertEquals(AgeConfirmation.WARNING, policy.decision("15", "2011-12-18", today))
        assertEquals(AgeConfirmation.NONE, policy.decision("15", "2011-12-17", today))
        assertEquals(AgeConfirmation.BLOCKED, policy.decision("18", "2008-12-18", today))
        assertEquals(AgeConfirmation.ADULT, policy.decision("18", "2008-12-17", today))
        assertEquals(AgeConfirmation.PROFILE, policy.decision("18", null, today))
    }
}
