package com.arunhistory.penace.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.arunhistory.penace.shared.Words
import java.io.File
import javax.swing.JFileChooser

// ---- L08 設定 ----

@Composable
private fun Toggle(
    title: String,
    body: String?,
    on: Boolean,
    change: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Lines(title, body, Modifier.weight(1f))
        Switch(on, change)
    }
}

@Composable
fun SettingsScreen(store: Store) {
    var settings by remember { mutableStateOf(store.vault.settings) }

    fun save(change: (LauncherSettings) -> LauncherSettings) {
        store.vault.update(change)
        settings = store.vault.settings
    }
    var startup by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { store.task({ store.kit.startup.enabled() }, quiet = true) { startup = it } }
    var legal by remember { mutableStateOf<LegalDoc?>(null) }
    Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Group(t("launcher.settings.look")) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system", "light", "dark").forEach {
                        k ->
                    FilterChip(settings.theme == k, { save { it.copy(theme = k) } }, { Text(t("launcher.settings.theme.$k")) })
                }
            }
            GroupDivider()
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("launcher.settings.language"), Modifier.weight(1f))
                listOf("ja", "en").forEach { k ->
                    FilterChip(settings.language == k, {
                        save { it.copy(language = k) }
                        Words.language = k
                    }, { Text(t("launcher.settings.language.$k")) })
                }
            }
        }
        Group(t("launcher.settings.apps")) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Lines(t("launcher.settings.location"), File(store.appsRoot(), "apps").path, Modifier.weight(1f))
                OutlinedButton(onClick = {
                    val chooser = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
                    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                        val dir = chooser.selectedFile
                        if (dir.isAbsolute && dir.canWrite()) {
                            save { it.copy(appsDir = File(dir, "PenACE").path) }
                            store.refreshLibrary(quiet = true)
                        }
                    }
                }) { Text(t("launcher.settings.change")) }
            }
            Note(t("launcher.settings.location_note").let { "    $it" })
            GroupDivider()
            Toggle(t("launcher.settings.startup"), t("launcher.settings.startup_note"), startup ?: settings.startWithWindows) { on ->
                store.task({ store.kit.startup.set(on) }) { ok ->
                    if (ok) {
                        save { it.copy(startWithWindows = on) }
                        startup = on
                    } else {
                        store.message = t("launcher.settings.startup_failed")
                    }
                }
            }
            GroupDivider()
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("launcher.settings.open_on_start"), Modifier.weight(1f))
                listOf("home", "library").forEach {
                        k ->
                    FilterChip(settings.openOnStart == k, { save { it.copy(openOnStart = k) } }, { Text(t("launcher.tab.$k")) })
                }
            }
        }
        Group(t("launcher.settings.notify")) {
            Toggle(t("launcher.settings.notifications"), t("launcher.settings.notifications_note"), settings.notifications) { on ->
                save {
                    it.copy(notifications = on)
                }
            }
            val me = store.me
            if (me != null) {
                GroupDivider()
                Toggle(t("launcher.settings.crash"), t("launcher.settings.crash_note"), me.settings?.crash_reports == true) { on ->
                    store.task({ FeatureApi(store.api).settings(mapOf("crash_reports" to on)).let { store.auth.me() } }) { store.me = it }
                }
                GroupDivider()
                Toggle(t("launcher.settings.promo"), null, me.settings?.promo_inbox == true) { on ->
                    store.task({ FeatureApi(store.api).settings(mapOf("promo_inbox" to on)).let { store.auth.me() } }) { store.me = it }
                }
                GroupDivider()
                Toggle(t("launcher.settings.marketing"), null, me.marketing_email) { on ->
                    store.task({ FeatureApi(store.api).settings(mapOf("marketing_email" to on)).let { store.auth.me() } }) { store.me = it }
                }
            }
        }
        Group(t("launcher.settings.about")) {
            Lines(t("launcher.settings.version"), LAUNCHER_VERSION, Modifier.padding(16.dp))
            GroupDivider()
            Row(Modifier.padding(horizontal = 8.dp)) {
                listOf("terms", "privacy", "license", "guidelines").forEach { k ->
                    TextButton(onClick = { store.task({ store.auth.legal(k) }) { legal = it } }) { Text(t("launcher.legal.$k")) }
                }
            }
        }
    }
    legal?.let { LegalDialog(it) { legal = null } }
}
