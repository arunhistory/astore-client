package com.arunhistory.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(activity: MainActivity) {
    val state = activity.state
    if (state.playProtectGuide) {
        ModalBottomSheet(onDismissRequest = { state.playProtectGuide = false }) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(PlayProtectGuide.MESSAGE)
                Button(onClick = { activity.acknowledgePlayProtectGuide(false) }) { Text("わかった") }
                TextButton(onClick = { activity.acknowledgePlayProtectGuide(true) }) {
                    Text("次から表示しない")
                }
            }
        }
    }
    val access = DrivenPolicy.access(state.drivenConfig, BuildConfig.VERSION_CODE.toLong())
    if (access == AccessMode.REQUIRED) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(state.text("update.required"))
            Button(onClick = activity::updateSelf, enabled = !state.busy) { Text("更新") }
            if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
            SelfUpdateProgress(activity, rememberDownloads(activity))
            if (state.screen == Screen.PERMISSION) {
                TextButton(onClick = activity::installSettings) { Text("設定を開く") }
            }
        }
        return
    }
    if (access != AccessMode.MAINTENANCE) {
        state.me?.let { key(it.id) { PendingPreferences(activity, it) } }
    }
    LaunchedEffect(state.screen) { if (state.screen in StoreNav.tabs) state.tab = state.screen }
    // アプリの詳細の「不具合報告」などから：アカウントのページの問い合わせを開く（ポップアップにしない）。
    LaunchedEffect(state.inquiry, state.me?.id) {
        if (state.inquiry != null && state.me != null) activity.openAccount(AccountPage.SUPPORT)
    }
    BackHandler(state.screen !in StoreNav.tabs) { activity.back() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                StoreTopBar(activity, access)
                SuspendedBanner(activity)
                if (state.screen == Screen.HOME && state.me?.email_verified == false) {
                    Notice(stringResource(R.string.ui_verify_email), stringResource(R.string.ui_verify_now)) {
                        activity.authFlow.openEmail()
                    }
                }
                if (state.me?.consent_required?.any { it in LegalKinds.names } == true &&
                    state.screen != Screen.CONSENT
                ) {
                    Notice(state.text("legal.consent_banner"), stringResource(R.string.ui_verify_now)) {
                        activity.openConsent()
                    }
                }
            }
        },
        bottomBar = { StoreBottomBar(activity, access) },
    ) { padding ->
        key(state.screen, if (state.screen == Screen.LEGAL) state.legalKind else "") {
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.busy && state.screen != Screen.LEGAL) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (state.legalMessage.isNotEmpty()) Text(state.legalMessage)
                if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
                if (access == AccessMode.MAINTENANCE) {
                    Text(state.drivenConfig.maintenance.message)
                    if (state.screen !in
                        listOf(
                            Screen.LIBRARY, Screen.SETTINGS, Screen.LEGAL, Screen.CONSENT,
                        )
                    ) {
                        return@Column
                    }
                }
                if (state.screen == Screen.HOME) {
                    SelfUpdateNotice(activity)
                    SelfUpdateProgress(activity, rememberDownloads(activity))
                }
                when (state.screen) {
                    Screen.HOME -> HomeScreen(activity)
                    Screen.SEARCH -> SearchScreen(activity)
                    Screen.DETAIL -> state.detail?.let { DetailScreen(activity, it) }
                    Screen.LIBRARY -> LibraryScreen(activity)
                    Screen.LOGIN -> LoginScreen(activity)
                    Screen.CODE -> CodeScreen(activity)
                    Screen.SIGNUP -> SignupScreen(activity)
                    Screen.RESET -> ResetScreen(activity)
                    Screen.NEW_PASSWORD -> NewPasswordScreen(activity)
                    Screen.INITIAL_PASSWORD -> InitialPasswordScreen(activity)
                    Screen.PROFILE -> ProfileScreen(activity)
                    Screen.ORDERS -> OrderHistoryScreen(activity)
                    Screen.SETTINGS -> SettingsScreen(activity)
                    Screen.PERMISSION -> PermissionScreen(activity)
                    Screen.LEGAL -> LegalScreen(activity)
                    Screen.CONSENT -> ConsentScreen(activity)
                    Screen.INBOX -> InboxScreen(activity)
                    Screen.DEVICES -> DeviceListScreen(activity)
                    Screen.ACCOUNT -> AccountScreen(activity)
                }
            }
        }
    }
}

/** 画面の上の帯。いちばん上の画面はロゴ・お知らせ・アバター、それ以外は「←」と題名。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreTopBar(
    activity: MainActivity,
    access: AccessMode,
) {
    val state = activity.state
    val screen = state.screen
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    if (screen == Screen.SEARCH && access != AccessMode.MAINTENANCE) {
        SearchTopBar(activity)
        return
    }
    if (StoreNav.isTop(screen)) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(R.drawable.astore_logo), stringResource(R.string.app_name), Modifier.size(32.dp))
                    Text(state.text("home.title").ifEmpty { stringResource(R.string.app_name) }, maxLines = 1)
                }
            },
            actions = { TopActions(activity, access, inbox = true) },
            colors = colors,
        )
        return
    }
    val title =
        when {
            screen == Screen.ACCOUNT && state.accountPage != AccountPage.MENU -> stringResource(state.accountPage.title)
            else -> StoreNav.title(screen)?.let { stringResource(it) }.orEmpty()
        }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = activity::back, enabled = !activity.authFlow.busy && !state.consentBusy) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
            }
        },
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        actions = {
            val detail = state.detail
            if (screen == Screen.DETAIL && detail != null) {
                IconButton(onClick = { activity.share(detail.detail.slug) }) {
                    Icon(Icons.Default.Share, stringResource(R.string.ui_share))
                }
            }
        },
        colors = colors,
    )
}

/** お知らせのベルと、自分のアバター（押すとマイページ）。ログインしていなければ「ログイン」。 */
@Composable
private fun TopActions(
    activity: MainActivity,
    access: AccessMode,
    inbox: Boolean,
) {
    val state = activity.state
    if (access == AccessMode.MAINTENANCE) return
    if (inbox) {
        IconButton(onClick = { state.screen = Screen.INBOX }) {
            Icon(Icons.Default.Notifications, stringResource(R.string.ui_title_inbox))
        }
    }
    val me = state.me
    if (me != null) {
        IconButton(onClick = { state.screen = Screen.SETTINGS }) { Avatar(me.display_name, 32.dp) }
    } else {
        TextButton(onClick = { state.screen = Screen.LOGIN }) { Text(stringResource(R.string.ui_login)) }
    }
}

/** さがす画面の上：角の丸い検索バー 1 本。キーボードの決定で検索する。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(activity: MainActivity) {
    val state = activity.state
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = state.query,
            onValueChange = { state.query = it },
            placeholder = { Text(state.text("search.placeholder").ifEmpty { stringResource(R.string.ui_search_hint) }, maxLines = 1) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = {
                        state.query = ""
                        activity.search()
                    }) { Icon(Icons.Default.Clear, stringResource(R.string.ui_search_clear)) }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors =
                TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions =
                KeyboardActions(onSearch = {
                    keyboard?.hide()
                    activity.search()
                }),
            modifier = Modifier.weight(1f),
        )
        TopActions(activity, AccessMode.NORMAL, inbox = false)
    }
}

@Composable
private fun StoreBottomBar(
    activity: MainActivity,
    access: AccessMode,
) {
    val state = activity.state
    val labels = listOf(R.string.ui_nav_home, R.string.ui_nav_search, R.string.ui_nav_library, R.string.ui_nav_mypage)
    val icons = listOf(Icons.Default.Home, Icons.Default.Search, Icons.AutoMirrored.Filled.List, Icons.Default.Person)
    // 詳細などの下の画面にいるときは、来たもとのタブを選んだままにする。
    val current = if (state.screen in StoreNav.tabs) state.screen else StoreNav.parent(state.screen, state.tab)
    NavigationBar {
        StoreNav.tabs.forEachIndexed { i, screen ->
            NavigationBarItem(
                selected = current == screen,
                enabled =
                    !state.consentBusy && !activity.authFlow.busy && (
                        access != AccessMode.MAINTENANCE ||
                            screen in listOf(Screen.LIBRARY, Screen.SETTINGS)
                    ),
                onClick = {
                    if (state.screen in NativeAuthFlow.screens) activity.authFlow.clear()
                    state.inquiry = null
                    state.screen = screen
                    if (screen == Screen.SEARCH) activity.search(resetFeatured = false)
                    if (screen == Screen.LIBRARY) activity.refreshAccount()
                },
                icon = { Icon(icons[i], contentDescription = null) },
                label = { Text(stringResource(labels[i])) },
            )
        }
    }
}

/** 画面の上に出す、押せるお知らせ（メールの確認・規約の同意・ストアの更新など）。 */
@Composable
internal fun Notice(
    text: String,
    action: String?,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            if (action != null) TextButton(onClick = onClick) { Text(action) }
        }
    }
}
