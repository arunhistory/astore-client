package com.arunhistory.store

internal object ProfileRequired {
    const val MESSAGE = "プロフィールを入力してください"
    val destination = Screen.PROFILE

    fun matches(code: String): Boolean = code == "profile_required"
}
