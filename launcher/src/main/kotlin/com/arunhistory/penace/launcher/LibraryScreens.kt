package com.arunhistory.penace.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class LibraryFilter { ALL, UPDATES, INSTALLED }

object LibraryPolicy {
    fun filter(
        rows: List<LibraryRow>,
        f: LibraryFilter,
    ): List<LibraryRow> =
        when (f) {
            LibraryFilter.ALL -> rows
            LibraryFilter.UPDATES -> rows.filter { it.updatable }
            LibraryFilter.INSTALLED -> rows.filter { it.installed != null }
        }.sortedWith(compareByDescending<LibraryRow> { it.installed?.last_played ?: 0 }.thenBy { it.item.app.name })
}

// ---- L04 ライブラリ（L05 のダウンロードはここにまとめる） ----

@Composable
fun LibraryScreen(store: Store) {
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    LaunchedEffect(Unit) { store.refreshLibrary(quiet = true) }
    val rows = store.library
    val updates = rows.filter { it.updatable }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(filter == LibraryFilter.ALL, { filter = LibraryFilter.ALL }, { Text(t("launcher.library.all", rows.size)) })
        FilterChip(
            filter == LibraryFilter.UPDATES,
            { filter = LibraryFilter.UPDATES },
            { Text(t("launcher.library.updates", updates.size)) },
        )
        FilterChip(filter == LibraryFilter.INSTALLED, {
            filter = LibraryFilter.INSTALLED
        }, { Text(t("launcher.library.installed", rows.count { it.installed != null })) })
        Spacer(Modifier.weight(1f))
        if (updates.isNotEmpty()) {
            Button(onClick = { updates.forEach { r -> r.build?.let { store.install(r.item.app.slug, r.item.app.name, it) } } }) {
                Text(DrivenPolicy.text(store.config, "library.update_all"))
            }
        }
    }
    if (store.me == null) Note(t("launcher.library.login"))
    if (store.smartAppControl && rows.any { it.installed != null }) Note(t("launcher.sac.note"))
    val shown = LibraryPolicy.filter(rows, filter)
    if (shown.isEmpty()) {
        Spacer(Modifier.padding(8.dp))
        Note(DrivenPolicy.text(store.config, "library.empty"))
    }
    shown.forEach { LibraryItemRow(store, it) }
}

@Composable
private fun LibraryItemRow(
    store: Store,
    row: LibraryRow,
) {
    val app = row.item.app
    val p = store.progress[app.slug]
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { store.go(Screen.DETAIL, app.slug) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(store, app.icon_url, app.name, 56.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val installed = row.installed
            val status =
                when {
                    installed == null -> t("launcher.library.not_installed")
                    row.updatable -> t("launcher.library.update_available")
                    else -> t("launcher.library.version", installed.version_name.ifBlank { installed.version_code.toString() })
                }
            val played =
                installed?.last_played?.takeIf {
                    it > 0
                }?.let { t("launcher.library.last_played", dateText(java.time.Instant.ofEpochMilli(it).toString())) }
            Note(listOfNotNull(status, played).joinToString("  ·  "))
            if (p != null) ProgressLine(store, p)
        }
        if (p?.active != true) {
            val build = row.build
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    row.installed != null && row.updatable && build != null -> {
                        OutlinedButton(onClick = { store.install(app.slug, app.name, build) }) { Text(t("launcher.action.update")) }
                        Button(onClick = { store.launch(app.slug) }) { Text(t("launcher.action.play")) }
                    }
                    row.installed != null -> Button(onClick = { store.launch(app.slug) }) { Text(t("launcher.action.play")) }
                    build != null && build.status == "available" ->
                        Button(onClick = {
                            store.install(app.slug, app.name, build)
                        }) { Text(t("launcher.action.install")) }
                    else -> Unit
                }
            }
        }
    }
}

// ---- L06 受信箱 ----

@Composable
fun InboxScreen(store: Store) {
    val features = remember { FeatureApi(store.api) }
    var items by remember { mutableStateOf<List<InboxItem>?>(null) }
    LaunchedEffect(store.me) { store.task({ features.inbox(0).items.sortedByDescending { it.id } }) { items = it } }
    val list = items ?: return
    if (list.isEmpty()) Note(t("launcher.inbox.empty"))
    list.forEach { item ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = item.app_slug != null) {
                item.app_slug?.let { store.go(Screen.DETAIL, it) }
            }.padding(12.dp),
        ) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge)
            Note(dateText(item.created_at))
            if (item.body.isNotBlank()) Text(item.body, style = MaterialTheme.typography.bodyMedium)
        }
    }
    TextButton(onClick = {
        store.task({ features.inbox(0).items.sortedByDescending { it.id } }) { items = it }
    }) { Text(t("launcher.action.reload")) }
}
