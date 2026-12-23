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
    if (detail.preregistration_band > 0) Text(Words.get(R.string.w_preregistration_1, detail.preregistration_band))
    Button(enabled = !activity.state.busy, onClick = {
        activity.savePreregistration(detail.slug, PreregistrationChoice("notify")) {
            registered = "notify"
        }
    }) { Text(if (registered == "notify") Words.get(R.string.w_preregistration_2) else Words.get(R.string.w_preregistration_3)) }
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
            Text(if (registered == "download") Words.get(R.string.w_preregistration_4) else Words.get(R.string.w_preregistration_5))
        }
    } else if (decision == AgeConfirmation.BLOCKED) {
        Text(Words.get(R.string.w_preregistration_6))
    }
    if (registered != null) {
        TextButton(onClick = {
            activity.savePreregistration(detail.slug, null) { registered = null }
        }) { Text(Words.get(R.string.w_preregistration_7)) }
    }
    if (confirmation) {
        AgeConfirmationDialog(
            decision,
            detail.age_rating,
            activity.state.me?.birth_date,
            Words.get(R.string.w_preregistration_8),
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
    Text(Words.get(R.string.w_preregistration_9))
    if (loaded && items.isEmpty()) Text(Words.get(R.string.w_preregistration_10))
    items.forEach { item ->
        Text(item.app.name)
        Text(item.app.release_date_text ?: Words.get(R.string.w_preregistration_11))
        Text(
            if (item.notified_at != null) {
                Words.get(R.string.w_preregistration_12)
            } else if (item.android_action == "download") {
                Words.get(R.string.w_preregistration_13)
            } else {
                Words.get(R.string.w_preregistration_14)
            },
        )
        TextButton(onClick = { activity.detail(item.app.slug) }) { Text(Words.get(R.string.w_preregistration_15)) }
        TextButton(
            enabled = !activity.state.busy,
            onClick = {
                activity.savePreregistration(item.app.slug, null) {
                    items = items.filterNot { it.app.slug == item.app.slug }
                }
            },
        ) { Text(Words.get(R.string.w_inbox_screens_17)) }
    }
}
