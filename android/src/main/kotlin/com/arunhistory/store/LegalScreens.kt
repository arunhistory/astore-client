package com.arunhistory.store

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.time.Instant
import java.time.ZoneId

@Composable
fun LegalScreen(activity: MainActivity) {
    val state = activity.state
    Text(LegalKinds.names[state.legalKind].orEmpty(), style = MaterialTheme.typography.titleLarge)
    val view = state.legalView
    if (view == null) {
        Text("規約を読み込めませんでした")
        Button(onClick = activity::retryLegal) { Text("もう一度") }
        return
    }
    val doc = view.doc
    val date = Instant.parse(doc.published_at).atZone(ZoneId.of("Asia/Tokyo")).toLocalDate()
    Text("版 ${doc.version}・${date}から", style = MaterialTheme.typography.bodySmall)
    if (state.legalOffline) Text(state.text("legal.offline"))
    SafeMarkdown(doc.body_md, activity::openPath)
}

@Composable
fun ConsentScreen(activity: MainActivity) {
    val state = activity.state
    if (state.me == null) return
    val model = state.consent
    Text("規約への同意", style = MaterialTheme.typography.titleLarge)
    if (!model.online) {
        Text(state.text("legal.consent_offline"))
        if (!state.consentBusy) {
            TextButton(onClick = activity::retryConsent) { Text("もう一度") }
        }
    }
    model.kinds.forEach { kind ->
        Text(LegalKinds.names.getValue(kind))
        model.views[kind]?.let { Text("版 ${it.doc.version}") }
        TextButton(onClick = { activity.openLegal(kind) }, enabled = !state.consentBusy) {
            Text("読む")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = kind in model.checked,
                onCheckedChange = { activity.checkConsent(kind, it) },
                enabled = model.online && !state.consentBusy,
            )
            Text("読んで同意します")
        }
    }
    Button(onClick = activity::submitConsent, enabled = model.canSubmit && !state.consentBusy) {
        Text("同意する")
    }
}
