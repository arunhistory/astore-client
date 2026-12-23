package com.arunhistory.store

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable

@Serializable
data class CompleteDownload(val ticket_id: String)

@Serializable
data class PreregistrationChoice(
    val android_action: String,
    val age_ack: Boolean = false,
    val adult_attest: Boolean = false,
)

@Serializable
data class PreregistrationApp(
    val slug: String,
    val name: String,
    val icon_url: String? = null,
    val status: String,
    val release_date_text: String? = null,
)

@Serializable
data class PreregistrationItem(
    val app: PreregistrationApp,
    val android_action: String,
    val notified_at: String? = null,
    val created_at: String,
)

@Composable
fun PreregistrationActions(
    activity: MainActivity,
    detail: AppDetail,
) {
    val owner = activity.state.me?.id
    var registered by remember(detail.slug, owner) { mutableStateOf<String?>(null) }
    var confirmation by remember(detail.slug, owner) { mutableStateOf(false) }
    LaunchedEffect(detail.slug, owner) {
        registered = null
        if (owner != null) activity.loadPreregistration(detail.slug) { registered = it }
    }
    detail.release_date_text?.let { Text(it) }
    if (detail.preregistration_band > 0) Text("${detail.preregistration_band}人以上が事前登録")
    Button(enabled = !activity.state.busy, onClick = {
        activity.savePreregistration(detail.slug, PreregistrationChoice("notify")) {
            registered = "notify"
        }
    }) { Text(if (registered == "notify") "通知のみで登録済み" else "通知のみで事前登録") }
    val decision =
        AgeConfirmationPolicy.decision(
            detail.age_rating,
            activity.state.me?.birth_date,
            java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tokyo")),
        )

    fun register(
        ack: Boolean,
        adult: Boolean,
    ) {
        activity.savePreregistration(detail.slug, PreregistrationChoice("download", ack, adult)) {
            registered = "download"
        }
    }
    if (decision !in listOf(AgeConfirmation.BLOCKED, AgeConfirmation.PROFILE)) {
        Button(enabled = !activity.state.busy, onClick = {
            if (decision == AgeConfirmation.NONE) register(false, false) else confirmation = true
        }) {
            Text(if (registered == "download") "自動ダウンロードで登録済み" else "自動ダウンロードで事前登録")
        }
    } else if (decision == AgeConfirmation.BLOCKED) {
        Text("18歳以上向けの製品は通知のみで登録できます")
    }
    if (registered != null) {
        TextButton(onClick = {
            activity.savePreregistration(detail.slug, null) { registered = null }
        }) { Text("事前登録を解除") }
    }
    if (confirmation) {
        AgeConfirmationDialog(
            decision,
            detail.age_rating,
            activity.state.me?.birth_date,
            "確認して登録",
            onDismiss = { confirmation = false },
            onConfirm = { ack, adult ->
                confirmation = false
                register(ack, adult)
            },
        )
    }
}

@Composable
fun PreregistrationList(activity: MainActivity) {
    val owner = activity.state.me?.id ?: return
    var items by remember(owner) { mutableStateOf<List<PreregistrationItem>>(emptyList()) }
    var loaded by remember(owner) { mutableStateOf(false) }
    LaunchedEffect(owner) {
        activity.loadPreregistrations {
            items = it
            loaded = true
        }
    }
    Text("事前登録")
    if (loaded && items.isEmpty()) Text("事前登録した製品はありません")
    items.forEach { item ->
        Text(item.app.name)
        Text(item.app.release_date_text ?: "発売予定未定")
        Text(
            if (item.notified_at != null) {
                "通知済み"
            } else if (item.android_action == "download") {
                "自動ダウンロード"
            } else {
                "通知のみ"
            },
        )
        TextButton(onClick = { activity.detail(item.app.slug) }) { Text("製品を見る") }
        TextButton(
            enabled = !activity.state.busy,
            onClick = {
                activity.savePreregistration(item.app.slug, null) {
                    items = items.filterNot { it.app.slug == item.app.slug }
                }
            },
        ) { Text("解除") }
    }
}
