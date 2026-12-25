package com.arunhistory.store

/** 画面の行き来の決まり（どこに戻るか・上の帯に何を出すか）。 */
object StoreNav {
    val tabs = listOf(Screen.HOME, Screen.SEARCH, Screen.LIBRARY, Screen.SETTINGS)

    /** 左上の「←」で戻る先。認証・規約の画面はそれぞれの流れが決める。 */
    fun parent(
        screen: Screen,
        tab: Screen,
    ): Screen =
        when (screen) {
            in tabs -> screen
            Screen.DOWNLOADS -> Screen.LIBRARY
            Screen.ACCOUNT, Screen.DEVICES, Screen.ORDERS -> Screen.SETTINGS
            else -> if (tab in tabs) tab else Screen.HOME
        }

    /** 上の帯に出す題名。null は題名なし（中身の側に題名がある画面）。 */
    fun title(screen: Screen): Int? =
        when (screen) {
            Screen.DOWNLOADS -> R.string.ui_title_downloads
            Screen.DEVICES -> R.string.ui_title_devices
            Screen.ORDERS -> R.string.ui_title_orders
            Screen.INBOX -> R.string.ui_title_inbox
            Screen.ACCOUNT -> R.string.ui_title_account
            else -> null
        }

    /** ロゴとアバターを出す、いちばん上の画面か。 */
    fun isTop(screen: Screen) = screen in tabs
}

/** 本人確認を 1 回したら、期限までは聞き直さない（Google アカウントと同じ）。 */
object ReauthWindow {
    /** サーバーは 10 分。端末とサーバーの時計のずれを見て 9 分にする。 */
    const val MILLIS = 9 * 60 * 1000L

    fun until(now: Long) = now + MILLIS

    fun valid(
        until: Long,
        now: Long,
    ) = now < until
}
