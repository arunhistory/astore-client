package com.arunhistory.store

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.arunhistory.penace.shared.OrderPolling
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
        val polling = OrderPolling()
        while (true) {
            if (!sheet) polling.sheetClosed(System.currentTimeMillis())
            if (polling.next(null, System.currentTimeMillis()) == OrderPolling.Next.SLOW) break
            if (activity.state.me?.id != owner) return@LaunchedEffect
            try {
                val fresh = withContext(Dispatchers.IO) { api.order(order.order_id) }
                if (activity.state.me?.id != owner) return@LaunchedEffect
                changed(fresh)
                if (polling.next(fresh.status, System.currentTimeMillis()) == OrderPolling.Next.DONE) {
                    sheet = false
                    return@LaunchedEffect
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 一時的な通信失敗で、注文の状態を推定しない。
            }
            delay(polling.delayMs())
        }
        timedOut = true
    }
    when (order.status) {
        "paid" -> Text(stringResource(PaymentRules.screen(order.status)))
        "awaiting_payment" -> {
            Text(stringResource(PaymentRules.screen(order.status)))
            order.pay_due_at?.let { Text(Words.get(R.string.w_payment_order_panel_1, it)) }
            order.pay_info?.forEach { (key, value) -> Text(Words.get(R.string.w_payment_order_panel_2, key, value)) }
        }
        "pending" -> {
            Text(stringResource(if (timedOut) R.string.order_slow else PaymentRules.screen(order.status)))
            if (!sheet && order.link_url?.let(::validPaymentPage) == true) {
                TextButton(onClick = { sheet = true }) { Text(Words.get(R.string.w_payment_order_panel_3)) }
            }
        }
        else -> Text(stringResource(PaymentRules.screen(order.status)))
    }
}
