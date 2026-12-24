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

class NewPasswordHintTest {
    init {
        TestWords.install()
    }

    // 押せない理由を必ず出す（9文字のときに「二段階認証の欄のせい」に見えた件）。
    @Test
    fun explainsWhyButtonIsDisabled() {
        assertEquals("パスワードは10文字以上にしてください（今 9 文字）", AuthPolicy.newPasswordHint("abcdefghi", "abcdefghi"))
        assertEquals("確認の欄にも同じパスワードを入れてください", AuthPolicy.newPasswordHint("abcdefghij", ""))
        assertEquals("確認の欄のパスワードが違います", AuthPolicy.newPasswordHint("abcdefghij", "abcdefghik"))
        assertEquals("パスワード：条件を満たしています", AuthPolicy.newPasswordHint("abcdefghij", "abcdefghij"))
        assertEquals("パスワードは128文字までです（今 129 文字）", AuthPolicy.newPasswordHint("a".repeat(129), "a".repeat(129)))
    }
}
