package com.arunhistory.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(activity: MainActivity) {
    val state = activity.state
    val main = listOf(Screen.HOME, Screen.SEARCH, Screen.LIBRARY, Screen.SETTINGS)
    val labels = listOf("ホーム", "さがす", "ライブラリ", "設定")
    BackHandler(state.screen !in main) { state.screen = Screen.HOME }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painterResource(R.drawable.astore_logo), "A Store", Modifier.size(40.dp))
                        Text(state.config?.store_name ?: "A Store")
                    }
                },
                actions = {
                    TextButton(onClick = { activity.openWeb("/notices") }) { Text("お知らせ") }
                    if (state.me == null) {
                        TextButton(onClick = { state.screen = Screen.LOGIN }) { Text("ログイン") }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                main.forEachIndexed { i, screen ->
                    NavigationBarItem(
                        selected = state.screen == screen,
                        onClick = {
                            state.screen = screen
                            if (screen == Screen.SEARCH) activity.search()
                            if (screen == Screen.LIBRARY) activity.refreshAccount()
                        },
                        icon = { Text(listOf("⌂", "⌕", "▤", "⚙")[i]) },
                        label = { Text(labels[i]) },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.error.isNotEmpty()) Text(state.error, color = MaterialTheme.colorScheme.error)
            if (state.selfUpdate != null) {
                Card {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("新しい版があります", Modifier.weight(1f))
                        Button(onClick = activity::updateSelf) { Text("更新") }
                    }
                }
            }
            when (state.screen) {
                Screen.HOME -> HomeScreen(activity)
                Screen.SEARCH -> SearchScreen(activity)
                Screen.DETAIL -> state.detail?.let { DetailScreen(activity, it) }
                Screen.LIBRARY -> LibraryScreen(activity)
                Screen.DOWNLOADS -> DownloadsScreen(activity)
                Screen.LOGIN -> LoginScreen(activity)
                Screen.SETTINGS -> SettingsScreen(activity)
                Screen.PERMISSION -> PermissionScreen(activity)
            }
        }
    }
}
