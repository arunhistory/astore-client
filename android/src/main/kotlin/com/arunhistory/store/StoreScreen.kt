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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
    val main = listOf(Screen.HOME, Screen.SEARCH, Screen.LIBRARY, Screen.SETTINGS)
    val labels = listOf("ホーム", "さがす", "ライブラリ", "設定")
    if (access == AccessMode.REQUIRED) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(state.text("update.required"))
            Button(onClick = activity::updateSelf) { Text("更新") }
            if (state.screen == Screen.PERMISSION) {
                TextButton(onClick = activity::installSettings) { Text("設定を開く") }
            }
        }
        return
    }
    if (access != AccessMode.MAINTENANCE) {
        state.me?.let { key(it.id) { PendingPreferences(activity, it) } }
    }
    BackHandler(state.screen !in main) { activity.back() }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(
                                painterResource(R.drawable.astore_logo),
                                stringResource(R.string.app_name),
                                Modifier.size(40.dp),
                            )
                            Text(state.text("home.title"))
                        }
                    },
                    actions = {
                        if (state.screen in listOf(Screen.LEGAL, Screen.CONSENT)) {
                            TextButton(onClick = activity::back) { Text("戻る") }
                        }
                        if (access != AccessMode.MAINTENANCE) {
                            TextButton(onClick = { state.screen = Screen.INBOX }) { Text("お知らせ") }
                        }
                        if (state.me == null && access != AccessMode.MAINTENANCE) {
                            TextButton(onClick = { state.screen = Screen.LOGIN }) { Text("ログイン") }
                        }
                    },
                )
                SuspendedBanner(activity)
                val me = state.me
                if (state.inquiry != null && me != null) {
                    AccountDialog(activity, me, AccountPage.SUPPORT) { state.inquiry = null }
                }
                if (state.screen == Screen.HOME && state.me?.email_verified == false) {
                    Text("メールアドレスを確認してください", Modifier.padding(horizontal = 16.dp))
                    TextButton(onClick = { activity.authFlow.openEmail() }) { Text("確認する") }
                }
                if (state.me?.consent_required?.any { it in LegalKinds.names } == true &&
                    state.screen != Screen.CONSENT
                ) {
                    Text(state.text("legal.consent_banner"), Modifier.padding(horizontal = 16.dp))
                    TextButton(onClick = { activity.openConsent() }) { Text("確認する") }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                main.forEachIndexed { i, screen ->
                    NavigationBarItem(
                        selected = state.screen == screen,
                        enabled =
                            !state.consentBusy && !activity.authFlow.busy && (
                                access != AccessMode.MAINTENANCE ||
                                    screen in listOf(Screen.LIBRARY, Screen.SETTINGS)
                            ),
                        onClick = {
                            if (state.screen in NativeAuthFlow.screens) activity.authFlow.clear()
                            state.screen = screen
                            if (screen == Screen.SEARCH) activity.search(resetFeatured = false)
                            if (screen == Screen.LIBRARY) activity.refreshAccount()
                        },
                        icon = {
                            Icon(
                                listOf(
                                    Icons.Default.Home,
                                    Icons.Default.Search,
                                    Icons.Default.List,
                                    Icons.Default.Settings,
                                )[i],
                                contentDescription = null,
                            )
                        },
                        label = { Text(labels[i]) },
                    )
                }
            }
        },
    ) { padding ->
        key(state.screen, if (state.screen == Screen.LEGAL) state.legalKind else "") {
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                if (state.screen == Screen.HOME && state.selfUpdate != null) {
                    Text(state.text("update.available"))
                    if (!activity.packageManager.canRequestPackageInstalls()) {
                        TextButton(onClick = activity::updateSelf) { Text("インストールを許可") }
                    }
                }
                when (state.screen) {
                    Screen.HOME -> HomeScreen(activity)
                    Screen.SEARCH -> SearchScreen(activity)
                    Screen.DETAIL -> state.detail?.let { DetailScreen(activity, it) }
                    Screen.LIBRARY -> LibraryScreen(activity)
                    Screen.DOWNLOADS -> DownloadsScreen(activity)
                    Screen.LOGIN -> LoginScreen(activity)
                    Screen.CODE -> CodeScreen(activity)
                    Screen.SIGNUP -> SignupScreen(activity)
                    Screen.RESET -> ResetScreen(activity)
                    Screen.NEW_PASSWORD -> NewPasswordScreen(activity)
                    Screen.PROFILE -> ProfileScreen(activity)
                    Screen.ORDERS -> OrderHistoryScreen(activity)
                    Screen.SETTINGS -> SettingsScreen(activity)
                    Screen.PERMISSION -> PermissionScreen(activity)
                    Screen.LEGAL -> LegalScreen(activity)
                    Screen.CONSENT -> ConsentScreen(activity)
                    Screen.INBOX -> InboxScreen(activity)
                    Screen.DEVICES -> DeviceListScreen(activity)
                }
            }
        }
    }
}
