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
        Text("購入履歴にはログインが必要です")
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
            error = "購入履歴を取得できませんでした"
        }
    }
    TextButton(onClick = { activity.state.screen = Screen.SETTINGS }) { Text("戻る") }
    Text("購入履歴")
    val detail = selected
    if (detail != null) {
        TextButton(onClick = {
            selected = null
            refresh++
        }) { Text("一覧へ") }
        Text(detail.product_name)
        Text("¥${PurchasePolicy.formattedAmount(detail.amount_jpy.toInt())}（税込）")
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
        }) { Text("更新") }
        if (error.isNotEmpty()) Text(error)
        items.forEach { item ->
            TextButton(onClick = { selected = item }) {
                Text("${item.product_name} ¥${PurchasePolicy.formattedAmount(item.amount_jpy.toInt())}")
            }
            Text(
                when (item.status) {
                    "paid" -> "購入済み"
                    "pending" -> "確認中"
                    "awaiting_payment" -> "お支払い待ち"
                    "refunded" -> "返金済み"
                    "expired" -> "期限切れ"
                    "canceled" -> "取り消し"
                    "failed" -> "失敗"
                    "charged_back" -> "チャージバック"
                    else -> "処理中"
                },
            )
        }
    }
}
