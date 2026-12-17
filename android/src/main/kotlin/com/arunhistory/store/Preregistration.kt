package com.arunhistory.store

import androidx.compose.material3.AlertDialog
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
fun PreregistrationActions(activity: MainActivity, detail: AppDetail) {
    var registered by remember(detail.slug) { mutableStateOf<String?>(null) }
    var confirmation by remember(detail.slug) { mutableStateOf(false) }
    val owner = activity.state.me?.id
    LaunchedEffect(detail.slug, owner) {
        registered = null
        if (owner != null) activity.loadPreregistration(detail.slug) { registered = it }
    }
    detail.release_date_text?.let { Text(it) }
    if (detail.preregistration_band > 0) Text("${detail.preregistration_band}人以上が事前登録")
    Button(onClick = {
        activity.savePreregistration(detail.slug, PreregistrationChoice("notify")) {
            registered = "notify"
        }
    }) { Text(if (registered == "notify") "通知のみで登録済み" else "通知のみで事前登録") }
    val age = activity.state.me?.birth_date?.let { birth ->
        runCatching { java.time.Period.between(java.time.LocalDate.parse(birth),
            java.time.LocalDate.now(java.time.ZoneId.of("Asia/Tokyo"))).years }.getOrNull()
    }
    if (detail.age_rating != "18" || (age != null && age >= 18)) Button(onClick = { confirmation = true }) {
        Text(if (registered == "download") "自動ダウンロードで登録済み" else "自動ダウンロードで事前登録")
    }
    if (registered != null) TextButton(onClick = {
        activity.savePreregistration(detail.slug, null) { registered = null }
    }) { Text("事前登録を解除") }
    if (confirmation) {
        val adult = detail.age_rating == "18"
        val warning = when (detail.age_rating) {
            "18" -> "18歳以上向けです。登録した生年月日は正しいことを確認してください。"
            "12", "15" -> "${detail.age_rating}歳以上向けの内容が含まれます。年齢区分を確認してください。"
            else -> "発売時に登録端末への自動ダウンロードを希望しますか？"
        }
        AlertDialog(
            onDismissRequest = { confirmation = false },
            title = { Text("事前登録の確認") },
            text = { Text(warning) },
            confirmButton = {
                TextButton(onClick = {
                    confirmation = false
                    val choice = PreregistrationChoice(
                        "download",
                        age_ack = detail.age_rating in listOf("12", "15"),
                        adult_attest = adult,
                    )
                    activity.savePreregistration(detail.slug, choice) { registered = "download" }
                }) { Text("確認して登録") }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = false }) { Text("キャンセル") }
            },
        )
    }
}
