package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Test

class ForgotPasswordTest {
    // ログインしたまま設定から来たときは、再設定のどの画面から戻っても設定へ。
    @Test
    fun fromAccountGoesBackToSettings() {
        for (screen in listOf(Screen.RESET, Screen.CODE, Screen.NEW_PASSWORD)) {
            assertEquals(Screen.SETTINGS, NativeAuthFlow.backTarget(screen, CodePurpose.RESET, fromAccount = true))
        }
    }

    // ログイン画面から来たとき（今まで）は変わらない。
    @Test
    fun loggedOutUnchanged() {
        assertEquals(Screen.LOGIN, NativeAuthFlow.backTarget(Screen.RESET, CodePurpose.RESET, fromAccount = false))
        assertEquals(Screen.LOGIN, NativeAuthFlow.backTarget(Screen.CODE, CodePurpose.RESET, fromAccount = false))
        assertEquals(Screen.LOGIN, NativeAuthFlow.backTarget(Screen.NEW_PASSWORD, CodePurpose.RESET, fromAccount = false))
        assertEquals(Screen.HOME, NativeAuthFlow.backTarget(Screen.LOGIN, CodePurpose.RESET, fromAccount = false))
        assertEquals(Screen.HOME, NativeAuthFlow.backTarget(Screen.CODE, CodePurpose.VERIFY_EMAIL, fromAccount = false))
    }
}
