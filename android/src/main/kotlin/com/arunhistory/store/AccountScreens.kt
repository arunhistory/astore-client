package com.arunhistory.store

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** ライブラリの絞り込み。 */
internal enum class LibraryFilter(val label: Int) {
    ALL(R.string.ui_lib_filter_all),
    UPDATE(R.string.ui_lib_filter_update),
    INSTALLED(R.string.ui_lib_filter_installed),
    NOT_INSTALLED(R.string.ui_lib_filter_not),
    ;

    fun matches(state: AppState) =
        when (this) {
            ALL -> true
            UPDATE -> state == AppState.UPDATE
            INSTALLED -> state == AppState.OPEN || state == AppState.UPDATE
            NOT_INSTALLED -> state == AppState.INSTALL
        }
}

/** ログインしていないときの案内（ライブラリ・マイページ共通）。 */
@Composable
private fun LoginCard(
    activity: MainActivity,
    body: Int,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.ui_my_login_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { activity.state.screen = Screen.LOGIN }) { Text(stringResource(R.string.ui_login)) }
        }
    }
}

/** Google Play の「アプリとデバイスの管理」と同じ形：上に更新の状態、絞り込み、アイコン付きの一覧。 */
@Composable
fun LibraryScreen(activity: MainActivity) {
    val state = activity.state
    if (state.me == null) {
        LoginCard(activity, R.string.ui_lib_login)
        return
    }
    val downloads = rememberDownloads(activity)
    val running = downloads.count { !it.finished }
    val updates = state.library.count { it.state == AppState.UPDATE }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (updates > 0) {
                        stringResource(R.string.ui_lib_updates, updates)
                    } else {
                        stringResource(R.string.ui_lib_no_updates)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                if (running > 0) {
                    Text(stringResource(R.string.ui_lib_downloading, running), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (updates > 0) {
                Button(onClick = activity::updateAll, enabled = !state.busy) { Text(state.text("library.update_all")) }
            }
        }
    }
    // ストア自身の更新は一覧に無いので、動いているか手当てが要るときだけ上に出す。
    downloads.filter { it.target.self }.forEach { job ->
        GroupCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.ui_dl_self, stringResource(R.string.app_name)), style = MaterialTheme.typography.titleSmall)
                DownloadLine(activity, job)
            }
        }
    }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryFilter.entries.forEach { option ->
            val count = state.library.count { option.matches(it.state) }
            FilterChip(
                selected = filter == option,
                onClick = { filter = option },
                label = { Text(stringResource(option.label) + " $count") },
            )
        }
    }
    val shown =
        state.library.filter { filter.matches(it.state) }
            .sortedWith(compareBy<LibraryEntry> { it.state != AppState.UPDATE }.thenBy { it.detail.name })
    if (state.library.isEmpty()) {
        EmptyNote(stringResource(R.string.ui_lib_empty))
    } else if (shown.isEmpty()) {
        EmptyNote(stringResource(R.string.ui_lib_empty_filter))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        shown.forEach { entry ->
            LibraryRow(activity, entry, downloads.firstOrNull { !it.target.self && it.target.packageName == entry.detail.android_package })
        }
    }
    PreregistrationList(activity)
}

@Composable
private fun LibraryRow(
    activity: MainActivity,
    entry: LibraryEntry,
    job: AppDownload?,
) {
    val app = entry.detail
    val size = entry.build?.files?.firstOrNull()?.size_bytes
    val status =
        when (entry.state) {
            AppState.UPDATE -> stringResource(R.string.ui_lib_filter_update) + (size?.let { " ・ " + displaySize(it) }.orEmpty())
            AppState.OPEN -> stringResource(R.string.ui_lib_filter_installed)
            AppState.INSTALL -> stringResource(R.string.ui_lib_filter_not) + (size?.let { " ・ " + displaySize(it) }.orEmpty())
            else -> stateText(entry.state)
        }
    Row(
        Modifier.fillMaxWidth().clickable { activity.detail(app.slug) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.name, app.slug, app.icon_url, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(app.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (job != null) DownloadLine(activity, job)
        }
        if (job == null || job.finished) {
            LibraryAction(activity, entry)
        }
    }
}

@Composable
private fun LibraryAction(
    activity: MainActivity,
    entry: LibraryEntry,
) {
    when (entry.state) {
        AppState.UPDATE, AppState.INSTALL ->
            Button(onClick = { activity.primary(entry) }, enabled = !activity.state.busy) { Text(stateText(entry.state)) }
        AppState.OPEN ->
            OutlinedButton(onClick = { activity.primary(entry) }) { Text(stateText(entry.state)) }
        else -> {}
    }
}

/** マイページ：自分のカード・アプリと購入・設定・ヘルプ・規約。Google Play の右上のメニューと同じ役目。 */
@Composable
fun SettingsScreen(activity: MainActivity) {
    val state = activity.state
    val me = state.me
    if (me != null) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Avatar(me.display_name, 64.dp) { activity.openAccount() }
                Text(me.display_name, style = MaterialTheme.typography.titleMedium)
                Text(me.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { activity.openAccount() }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.ui_my_manage))
                }
            }
        }
    } else {
        LoginCard(activity, R.string.ui_my_login_body)
    }
    GroupCard(stringResource(R.string.ui_my_section_apps)) {
        NavRow(Icons.AutoMirrored.Filled.List, stringResource(R.string.ui_my_library)) { state.screen = Screen.LIBRARY }
        GroupDivider()
        if (me != null) {
            GroupDivider()
            NavRow(Icons.Default.ShoppingCart, stringResource(R.string.ui_title_orders)) { state.screen = Screen.ORDERS }
            GroupDivider()
            NavRow(Icons.Default.Phone, stringResource(R.string.ui_title_devices)) { state.screen = Screen.DEVICES }
        }
    }
    GroupCard(stringResource(R.string.ui_my_section_settings)) {
        ToggleRow(
            Icons.Default.Refresh,
            stringResource(R.string.ui_set_auto),
            stringResource(R.string.ui_set_auto_desc),
            state.auto,
        ) { activity.setting("auto_update", it) }
        GroupDivider()
        ToggleRow(
            Icons.Default.Notifications,
            stringResource(R.string.ui_set_notify),
            stringResource(R.string.ui_set_notify_desc),
            state.notifications,
        ) { activity.setting("notifications", it) }
        GroupDivider()
        var wifi by remember { mutableStateOf(activity.wifiOnly()) }
        ToggleRow(Icons.Default.Settings, stringResource(R.string.settings_wifi_only), null, wifi) {
            wifi = it
            activity.setting("wifi_only", it)
        }
        GroupDivider()
        var always by remember { mutableStateOf(activity.inboxAlways()) }
        ToggleRow(Icons.Default.Check, stringResource(R.string.push_always), null, always) {
            always = it
            activity.setInboxAlways(it)
        }
    }
    GroupCard(stringResource(R.string.ui_my_section_help)) {
        NavRow(Icons.Default.Info, stringResource(R.string.ui_my_help)) { activity.openWeb("/help") }
        GroupDivider()
        NavRow(Icons.Default.MailOutline, stringResource(R.string.ui_my_contact)) {
            if (me != null) activity.openAccount(AccountPage.SUPPORT) else activity.openWeb("/contact")
        }
    }
    GroupCard(stringResource(R.string.ui_my_section_legal)) {
        val legal =
            listOf(
                "terms" to R.string.ui_legal_terms,
                "privacy" to R.string.ui_legal_privacy,
                "guidelines" to R.string.ui_legal_guidelines,
                "license" to R.string.ui_legal_license,
            )
        legal.forEachIndexed { i, (kind, label) ->
            if (i > 0) GroupDivider()
            NavRow(if (i == 1) Icons.Default.Lock else Icons.Default.Star, stringResource(label)) { activity.openLegal(kind) }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.ui_my_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "All Rights Reserved",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    if (me != null) {
        var confirm by remember { mutableIntStateOf(0) }
        OutlinedButton(onClick = { confirm = 1 }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.ui_logout))
        }
        if (confirm == 1) {
            AlertDialog(
                onDismissRequest = { confirm = 0 },
                title = { Text(stringResource(R.string.ui_logout_confirm)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirm = 0
                        activity.logout()
                    }) { Text(stringResource(R.string.ui_logout)) }
                },
                dismissButton = { TextButton(onClick = { confirm = 0 }) { Text(stringResource(R.string.ui_cancel)) } },
            )
        }
    }
}

@Composable
fun PermissionScreen(activity: MainActivity) {
    Text("不明なアプリのインストール許可", style = MaterialTheme.typography.titleLarge)
    val steps =
        listOf(
            "設定を開く",
            "この提供元のアプリを許可する",
            "PenACE.oc に戻る",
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
