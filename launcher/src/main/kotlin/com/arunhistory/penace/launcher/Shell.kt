package com.arunhistory.penace.launcher

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private data class Tab(val screen: Screen, val icon: ImageVector, val key: String)

private val tabs =
    listOf(
        Tab(Screen.HOME, Icons.Default.Home, "launcher.tab.home"),
        Tab(Screen.SEARCH, Icons.Default.Search, "launcher.tab.search"),
        Tab(Screen.LIBRARY, Icons.Default.VideoLibrary, "launcher.tab.library"),
        Tab(Screen.INBOX, Icons.Default.Notifications, "launcher.tab.inbox"),
        Tab(Screen.ACCOUNT, Icons.Default.AccountCircle, "launcher.tab.account"),
        Tab(Screen.SETTINGS, Icons.Default.Settings, "launcher.tab.settings"),
    )

@Composable
fun Shell(store: Store) {
    LauncherTheme(store.vault.settings.theme) {
        Surface(
            Modifier.fillMaxSize().onPreviewKeyEvent {
                // Esc で戻る（キーボードだけで操作できる。20 §3.2）。
                if (it.type == KeyEventType.KeyDown && it.key == Key.Escape && store.history.isNotEmpty()) {
                    store.back()
                    true
                } else {
                    false
                }
            },
            color = MaterialTheme.colorScheme.background,
        ) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(Modifier.fillMaxHeight(), containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(12.dp))
                    tabs.forEach { tab ->
                        NavigationRailItem(
                            selected = store.screen == tab.screen || (tab.screen == Screen.HOME && store.screen == Screen.DETAIL && store.history.lastOrNull()?.first == Screen.HOME),
                            onClick = {
                                store.history.clear()
                                store.screen = tab.screen
                            },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(t(tab.key)) },
                        )
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(store)
                        if (store.offline) {
                            Text(
                                t("launcher.offline"),
                                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Box(Modifier.fillMaxSize()) {
                            val scroll = rememberScrollState()
                            LaunchedEffect(store.screen, store.detailSlug) { scroll.scrollTo(0) }
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp),
                            ) {
                                Column(Modifier.widthIn(max = 1100.dp)) {
                                    when (store.screen) {
                                        Screen.HOME -> HomeScreen(store)
                                        Screen.SEARCH -> SearchScreen(store)
                                        Screen.DETAIL -> DetailScreen(store)
                                        Screen.LIBRARY -> LibraryScreen(store)
                                        Screen.INBOX -> InboxScreen(store)
                                        Screen.ACCOUNT -> AccountScreen(store)
                                        Screen.SETTINGS -> SettingsScreen(store)
                                    }
                                    Spacer(Modifier.height(32.dp))
                                }
                            }
                        }
                    }
                    store.message?.let { text ->
                        LaunchedEffect(text) {
                            delay(6000)
                            if (store.message == text) store.message = null
                        }
                        Snackbar(
                            Modifier.align(Alignment.BottomCenter).padding(16.dp).widthIn(max = 640.dp),
                            action = { TextButton(onClick = { store.message = null }) { Text(t("launcher.action.close")) } },
                        ) { Text(text) }
                    }
                }
            }
            store.launchChoice?.let { choice ->
                AlertDialog(
                    onDismissRequest = { store.launchChoice = null },
                    title = { Text(t("launcher.launch.update_title")) },
                    text = { Text(t("launcher.launch.update_body", choice.name)) },
                    confirmButton = {
                        TextButton(
                            onClick = { store.updateThenLaunch(choice.slug) },
                        ) { Text(t("launcher.launch.update_first")) }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            store.launchChoice = null
                            store.launch(choice.slug, ask = false)
                        }) { Text(t("launcher.launch.as_is")) }
                    },
                )
            }
        }
    }
}

@Composable
private fun TopBar(store: Store) {
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (store.history.isNotEmpty()) {
            IconButton(onClick = { store.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("launcher.action.back")) }
        } else {
            Spacer(Modifier.size(12.dp))
        }
        val title =
            when (store.screen) {
                Screen.HOME -> DrivenPolicy.text(store.config, "home.title")
                Screen.DETAIL -> store.detail?.name.orEmpty()
                else -> t(tabs.first { it.screen == store.screen }.key)
            }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        store.me?.let { me ->
            Text(me.display_name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(12.dp))
        }
    }
}
