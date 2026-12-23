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
import com.arunhistory.penace.shared.PurchasePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OrderHistoryScreen(activity: MainActivity) {
    val owner = activity.state.me?.id
    if (owner == null) {
        Text(Words.get(R.string.w_order_history_screen_1))
        return
    }
    val api =
        remember(activity, owner) {
            PurchaseApi((activity.application as StoreApplication).api)
        }
    var items by remember(owner) { mutableStateOf<List<PurchaseOrder>>(emptyList()) }
    var selected by remember(owner) { mutableStateOf<PurchaseOrder?>(null) }
    var refresh by remember(owner) { mutableStateOf(0) }
    var error by remember(owner) { mutableStateOf("") }
    LaunchedEffect(owner, refresh) {
        try {
            val result = withContext(Dispatchers.IO) { api.history() }
            if (activity.state.me?.id == owner) items = result.items
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = Words.get(R.string.w_order_history_screen_2)
        }
    }
    TextButton(onClick = { activity.state.screen = Screen.SETTINGS }) { Text(Words.get(R.string.w_inbox_screens_18)) }
    Text(Words.get(R.string.w_order_history_screen_3))
    val detail = selected
    if (detail != null) {
        TextButton(onClick = {
            selected = null
            refresh++
        }) { Text(Words.get(R.string.w_order_history_screen_4)) }
        Text(detail.product_name)
        Text(Words.get(R.string.w_order_history_screen_5, PurchasePolicy.formattedAmount(detail.amount_jpy.toInt())))
        if (PaymentRules.receiptAvailable(detail.status)) {
            TextButton(onClick = {
                activity.task({ openReceipt(activity, detail.order_id, api.receipt(detail.order_id)) }) { where ->
                    error = activity.getString(R.string.receipt_saved, where)
                }
            }) { Text(activity.getString(R.string.receipt_open)) }
            if (error.isNotEmpty()) Text(error)
        }
        PaymentOrderPanel(activity, api, detail) { fresh ->
            selected = fresh
            if (fresh.status == "paid") activity.refreshAccount()
        }
    } else {
        Button(onClick = {
            error = ""
            refresh++
        }) { Text(Words.get(R.string.w_inbox_2)) }
        if (error.isNotEmpty()) Text(error)
        items.forEach { item ->
            TextButton(onClick = { selected = item }) {
                Text("${item.product_name} ¥${PurchasePolicy.formattedAmount(item.amount_jpy.toInt())}")
            }
            Text(
                when (item.status) {
                    "paid" -> Words.get(R.string.w_order_history_screen_6)
                    "pending" -> Words.get(R.string.w_order_history_screen_7)
                    "awaiting_payment" -> Words.get(R.string.w_order_history_screen_8)
                    "refunded" -> Words.get(R.string.w_order_history_screen_9)
                    "expired" -> Words.get(R.string.export_expired)
                    "canceled" -> Words.get(R.string.w_order_history_screen_10)
                    "failed" -> Words.get(R.string.w_order_history_screen_11)
                    "charged_back" -> Words.get(R.string.w_order_history_screen_12)
                    else -> Words.get(R.string.w_order_history_screen_13)
                },
            )
        }
    }
}
