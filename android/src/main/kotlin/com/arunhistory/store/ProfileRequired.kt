package com.arunhistory.store

internal object ProfileRequired {
    const val MESSAGE = "プロフィールを入力してください"
    const val PATH = "/account/profile"

    fun matches(code: String): Boolean = code == "profile_required"
}
