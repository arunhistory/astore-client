package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialPasswordTest {
    @Test
    fun loginGoesToPasswordScreen() {
        val initial = LoginOutcome.Challenge(NativeChallenge("id", InitialPassword.PURPOSE))
        assertEquals(Screen.INITIAL_PASSWORD, AuthPolicy.loginScreen(initial))
        assertEquals(Screen.CODE, AuthPolicy.loginScreen(LoginOutcome.Challenge(NativeChallenge("id", "new_device"))))
        assertTrue(Screen.INITIAL_PASSWORD in NativeAuthFlow.screens)
        assertEquals(Screen.LOGIN, NativeAuthFlow.backTarget(Screen.INITIAL_PASSWORD, CodePurpose.NEW_DEVICE, fromAccount = false))
    }

    @Test
    fun emailIsOptional() {
        assertEquals("", InitialPassword.newEmail(" ", "a@example.test"))
        assertEquals("", InitialPassword.newEmail("A@example.test", "a@example.test"))
        assertEquals("b@example.test", InitialPassword.newEmail(" b@example.test ", "a@example.test"))
        assertNull(InitialPassword.newEmail("b@", "a@example.test"))
    }

    @Test
    fun onlyDeadTicketsRestart() {
        assertTrue(InitialPassword.restart("challenge_expired"))
        assertTrue(InitialPassword.restart("initial_password_expired"))
        assertFalse(InitialPassword.restart("same_password"))
        assertFalse(InitialPassword.restart("email_taken"))
    }
}
