package com.arunhistory.store

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Screen {
    HOME,
    SEARCH,
    DETAIL,
    LIBRARY,
    LOGIN,
    SETTINGS,
    PERMISSION,
    LEGAL,
    CONSENT,
    CODE,
    SIGNUP,
    RESET,
    NEW_PASSWORD,
    INITIAL_PASSWORD,
    PROFILE,
    INBOX,
    DEVICES,
    ORDERS,
    ACCOUNT,
}

class StoreUiState {
    var playProtectGuide by mutableStateOf(false)
    var screen by mutableStateOf(Screen.HOME)

    /** 下のメニューで最後に選んだ画面。詳細などから戻る先。 */
    var tab by mutableStateOf(Screen.HOME)

    /** アカウントのページで開いている項目（一覧は MENU）。 */
    internal val accountPageState = mutableStateOf(AccountPage.MENU)
    internal var accountPage by accountPageState
    internal var accountEditor by mutableStateOf<AccountEditor?>(null)

    /** 本人確認が通っている期限（端末の時計のミリ秒）。サーバーの 10 分より少し短く持つ。 */
    var reauthUntil by mutableStateOf(0L)
    var purchaseSku by mutableStateOf<String?>(null)
    var inquiry by mutableStateOf<Pair<String, String>?>(null)
    var config by mutableStateOf<Config?>(null)
    var drivenHome by mutableStateOf<DrivenHome?>(null)
    var agePopular by mutableStateOf<Map<String, List<AppSummary>>>(emptyMap())
    var drivenConfig by mutableStateOf(DrivenConfig())

    fun text(key: String): String = DrivenPolicy.text(drivenConfig, key).orEmpty()

    var featured by mutableStateOf(Featured(emptyList(), emptyList()))
    var popular by mutableStateOf<List<AppSummary>>(emptyList())
    var genres by mutableStateOf<List<Genre>>(emptyList())
    var notice by mutableStateOf<Notice?>(null)
    var results by mutableStateOf<List<AppSummary>>(emptyList())
    var cursor by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    var genre by mutableStateOf("")
    var free by mutableStateOf(false)
    var sort by mutableStateOf("new")
    var featuredOnly by mutableStateOf(false)
    var detail by mutableStateOf<LibraryEntry?>(null)
    var installNotice by mutableStateOf<InstallNotice?>(null)
    var me by mutableStateOf<Me?>(null)
    var library by mutableStateOf<List<LibraryEntry>>(emptyList())
    var selfUpdate by mutableStateOf<StoreBuild?>(null)
    var auto by mutableStateOf(true)
    var notifications by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var legalKind by mutableStateOf("terms")
    var legalBack by mutableStateOf(Screen.SETTINGS)
    var legalView by mutableStateOf<LegalView?>(null)
    var legalOffline by mutableStateOf(false)
    var consentBack by mutableStateOf(Screen.HOME)
    var consent by mutableStateOf(ConsentModel())
    var consentBusy by mutableStateOf(false)
    var legalMessage by mutableStateOf("")
}
