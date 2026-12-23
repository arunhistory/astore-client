package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun InboxScreen(activity: MainActivity) {
    val app = activity.application as StoreApplication
    val owner = activity.state.me?.id
    val local = remember(owner) { InboxLocal(activity, owner) }
    var items by remember(owner) { mutableStateOf(emptyList<InboxItem>()) }
    var after by remember(owner) { mutableStateOf(0L) }
    var more by remember(owner) { mutableStateOf(false) }
    var revision by remember(owner) { mutableStateOf(0) }
    var remote by remember(owner) { mutableStateOf(emptyList<RemoteInstallRequest>()) }

    fun load(reset: Boolean) {
        val requested = if (reset) 0L else after
        activity.task({
            val page = app.api.inboxPage(requested, owner != null)
            val requests =
                if (owner != null && reset) {
                    try {
                        app.api.remoteInstalls()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    null
                }
            page to requests
        }) { (page, requests) ->
            if (activity.state.me?.id == owner && activity.state.screen == Screen.INBOX) {
                items = (if (reset) page.items else items + page.items).distinctBy { it.id }
                if (requests != null) remote = requests
                after = page.last_id
                more = page.items.size == 100 && page.last_id > requested
            }
        }
    }
    LaunchedEffect(owner) { load(true) }
    Text("受信箱")
    remote.forEach { request ->
        Card {
            Column(Modifier.padding(12.dp)) {
                Text(request.app_name)
                Text(
                    when (request.status) {
                        "requested" -> "受け取り待ち"
                        "downloading" -> "ダウンロード中"
                        "waiting_user" -> "確認待ち"
                        else -> "状態を確認中"
                    },
                )
            }
        }
    }
    TextButton(onClick = { load(true) }, enabled = !activity.state.busy) { Text("更新") }
    if (items.isEmpty() && !activity.state.busy) Text("お知らせはありません")
    items.sortedByDescending { it.id }.forEach { item ->
        val read = remember(owner, item.id, revision) { local.contains("read", item.id) }
        Card {
            Column(Modifier.padding(12.dp)) {
                Text(if (read) item.title else "未読・" + item.title)
                Text(item.body)
                Text(item.created_at)
                if (!read) {
                    TextButton(onClick = {
                        local.mark("read", item.id)
                        revision++
                    }) { Text("既読にする") }
                }
            }
        }
    }
    if (more) Button(onClick = { load(false) }, enabled = !activity.state.busy) { Text("さらに表示") }
}

@Composable
fun DeviceListScreen(activity: MainActivity) {
    val app = activity.application as StoreApplication
    val owner = activity.state.me?.id ?: return
    var items by remember(owner) { mutableStateOf(emptyList<AccountDevice>()) }
    var selected by remember(owner) { mutableStateOf<AccountDevice?>(null) }

    fun load() {
        activity.task({ app.api.accountDevices() }) { result ->
            if (activity.state.me?.id == owner && activity.state.screen == Screen.DEVICES) items = result
        }
    }
    LaunchedEffect(owner) { load() }
    Text("端末一覧")
    TextButton(onClick = { load() }, enabled = !activity.state.busy) { Text("更新") }
    items.forEach { device ->
        Card {
            Column(Modifier.padding(12.dp)) {
                Text(device.label + if (device.current) "（現在の端末）" else "")
                Text(listOfNotNull(device.platform, device.model, device.os_version).joinToString(" / "))
                Text("最終利用：${device.last_seen}")
                Text("セッション：${device.sessions}")
                if (!device.current && device.sessions > 0) {
                    TextButton(onClick = { selected = device }) { Text("ログアウトさせる") }
                }
            }
        }
    }
    selected?.let { device ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("端末のログアウト") },
            text = { Text("${device.label} のログインを解除しますか？") },
            confirmButton = {
                TextButton(onClick = {
                    selected = null
                    activity.task({
                        check(app.api.get<Me>("/v1/me").id == owner)
                        app.api.logoutDevice(device.id)
                    }) { load() }
                }) { Text("解除") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("戻る") } },
        )
    }
}
