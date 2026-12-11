package com.arunhistory.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun LibraryScreen(activity: MainActivity) {
    val state = activity.state
    if (state.me == null) {
        Text("ライブラリを利用するにはログインしてください")
        Button(onClick = { state.screen = Screen.LOGIN }) { Text("ログイン") }
        return
    }
    Row {
        Text("更新 ${state.library.count { it.state == AppState.UPDATE }} 件", Modifier.weight(1f))
        TextButton(onClick = { state.screen = Screen.DOWNLOADS }) { Text("ダウンロード") }
    }
    Button(onClick = activity::updateAll, enabled = state.library.any { it.state == AppState.UPDATE }) {
        Text(state.text("library.update_all"))
    }
    if (state.library.isEmpty()) Text(state.text("library.empty"))
    state.library.sortedBy { it.state != AppState.UPDATE }.forEach { entry ->
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(entry.detail.name, style = MaterialTheme.typography.titleMedium)
                Text(stateText(entry.state))
                Button(
                    onClick = { activity.primary(entry) },
                    enabled = entry.state !in listOf(AppState.HALTED, AppState.OTHER_SOURCE),
                ) { Text(stateText(entry.state)) }
            }
        }
    }
}

@Composable
fun LoginScreen(activity: MainActivity) {
    Text(activity.state.text("login.lead"), style = MaterialTheme.typography.titleLarge)
    Button(onClick = activity::login) { Text("ブラウザでログイン") }
    if (activity.state.config?.signup_enabled == true) {
        TextButton(onClick = { activity.openWeb("/signup") }) { Text("新規登録（ブラウザ）") }
    } else {
        Text("ただいま新規登録を受け付けていません")
    }
}

@Composable
fun SettingsScreen(activity: MainActivity) {
    val state = activity.state
    Text("設定", style = MaterialTheme.typography.titleLarge)
    Row {
        Text("自動更新", Modifier.weight(1f))
        Switch(state.auto, { activity.setting("auto_update", it) })
    }
    Row {
        Text("通知", Modifier.weight(1f))
        Switch(state.notifications, { activity.setting("notifications", it) })
    }
    TextButton(onClick = { activity.openWeb("/account") }) { Text("アカウント設定（Web）") }
    TextButton(onClick = { activity.openWeb("/help") }) { Text("ヘルプ") }
    TextButton(onClick = { activity.openWeb("/contact") }) { Text("問い合わせ") }
    listOf(
        "terms" to "利用規約",
        "privacy" to "プライバシーポリシー",
        "guidelines" to "利用ガイドライン",
        "license" to "ライセンス規約",
    ).forEach {
        TextButton(onClick = { activity.openWeb("/legal/" + it.first) }) { Text(it.second) }
    }
    Text("ストアアプリ ${BuildConfig.VERSION_NAME}")
    Text("All Rights Reserved")
    TextButton(onClick = { activity.openWeb("/legal/license") }) { Text("ライセンス表示") }
    if (state.me != null) Button(onClick = activity::logout) { Text("ログアウト") }
}

@Composable
fun PermissionScreen(activity: MainActivity) {
    Text("不明なアプリのインストール許可", style = MaterialTheme.typography.titleLarge)
    val steps =
        listOf(
            "設定を開く",
            "この提供元のアプリを許可する",
            "A Store に戻る",
        )
    val icons = listOf(Icons.Default.Settings, Icons.Default.Check, Icons.Default.Home)
    steps.forEachIndexed { i, step ->
        Card {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    icons[i],
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text("${i + 1}. $step")
            }
        }
    }
    Button(onClick = activity::installSettings) { Text("設定を開く") }
}
