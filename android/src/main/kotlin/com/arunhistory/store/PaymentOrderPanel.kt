package com.arunhistory.store

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URI

fun validPaymentPage(value: String): Boolean {
    val url = runCatching { URI(value) }.getOrNull() ?: return false
    return url.scheme == "https" && url.host in setOf("secure.fincode.jp", "secure.test.fincode.jp") &&
        url.userInfo == null && (url.port == -1 || url.port == 443) && url.fragment == null
}

@Composable
fun PaymentOrderPanel(
    activity: MainActivity,
    api: PurchaseApi,
    order: PurchaseOrder,
    changed: (PurchaseOrder) -> Unit,
) {
    val owner = activity.state.me?.id
    var sheet by remember(order.order_id, owner) {
        mutableStateOf(order.status == "pending" && order.link_url?.let(::validPaymentPage) == true)
    }
    var timedOut by remember(order.order_id, owner) { mutableStateOf(false) }
    if (sheet && order.status == "pending") {
        order.link_url?.takeIf(::validPaymentPage)?.let { url ->
            PaymentWebSheet(url) { sheet = false }
        }
    }
    LaunchedEffect(order.order_id, owner, sheet, order.status) {
        if (owner == null || order.status != "pending") return@LaunchedEffect
        timedOut = false
        var polls = 0
        while (sheet || polls < 30) {
            if (activity.state.me?.id != owner) return@LaunchedEffect
            try {
                val fresh = withContext(Dispatchers.IO) { api.order(order.order_id) }
                if (activity.state.me?.id != owner) return@LaunchedEffect
                changed(fresh)
                if (fresh.status != "pending") {
                    sheet = false
                    return@LaunchedEffect
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 一時的な通信失敗で、注文の状態を推定しない。
            }
            polls++
            delay(2_000)
        }
        timedOut = true
    }
    when (order.status) {
        "paid" -> Text("購入しました")
        "awaiting_payment" -> {
            Text("払うと自動で入手済みになります")
            order.pay_due_at?.let { Text("期限：$it") }
            order.pay_info?.forEach { (key, value) -> Text("$key：$value") }
        }
        "pending" -> {
            Text(if (timedOut) "処理しています。数分で反映されます" else "支払いの確認中")
            if (!sheet && order.link_url?.let(::validPaymentPage) == true) {
                TextButton(onClick = { sheet = true }) { Text("支払いページを開く") }
            }
        }
        "expired", "failed", "canceled" -> Text("支払いが完了していません")
        else -> Text("購入履歴で注文の状態をご確認ください")
    }
}
