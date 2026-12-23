package com.arunhistory.store

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun AcquireAction(
    activity: MainActivity,
    entry: LibraryEntry,
) {
    // アプリ内課金の購入（ゲームから開かれたとき）。
    val inApp =
        activity.state.purchaseSku?.let { sku ->
            entry.detail.products.firstOrNull { it.sku == sku && it.kind in setOf("iap", "consumable") && "android" in it.platforms }
        }
    if (inApp != null && (inApp.kind == "consumable" || !inApp.owned)) {
        PaidAppAction(activity, entry, inApp, opened = true)
        return
    }
    val paid =
        entry.detail.products.firstOrNull {
            it.kind == "paid_app" && "android" in it.platforms && !it.owned
        }
    if (entry.state == AppState.ACQUIRE && paid != null &&
        entry.detail.products.none { it.kind == "free" && "android" in it.platforms }
    ) {
        PaidAppAction(activity, entry, paid)
        return
    }
    val me = activity.state.me
    val decision =
        AgeConfirmationPolicy.decision(
            entry.detail.age_rating,
            me?.birth_date,
            LocalDate.now(ZoneId.of("Asia/Tokyo")),
        )
    val acquiring = entry.state == AppState.ACQUIRE
    val blocked = acquiring && me != null && decision == AgeConfirmation.BLOCKED
    var confirm by remember(entry.detail.slug, me?.id) { mutableStateOf(false) }
    Button(
        onClick = {
            if (acquiring && me != null &&
                decision in listOf(AgeConfirmation.WARNING, AgeConfirmation.ADULT)
            ) {
                confirm = true
            } else {
                activity.primary(entry)
            }
        },
        enabled =
            !blocked && !activity.state.busy &&
                entry.state !in listOf(AppState.HALTED, AppState.OTHER_SOURCE),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (blocked) Words.get(R.string.w_acquire_action_1) else stateText(entry.state))
    }
    if (confirm) {
        AgeConfirmationDialog(
            decision,
            entry.detail.age_rating,
            me?.birth_date,
            Words.get(R.string.w_acquire_action_2),
            onDismiss = { confirm = false },
            onConfirm = { ack, adult ->
                confirm = false
                activity.primary(entry, ack, adult)
            },
        )
    }
}
