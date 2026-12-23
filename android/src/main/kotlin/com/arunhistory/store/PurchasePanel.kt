package com.arunhistory.store

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.arunhistory.penace.shared.PurchasePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Composable
fun PaidAppAction(
    activity: MainActivity,
    entry: LibraryEntry,
    product: Product,
) {
    val me = activity.state.me
    val settings = activity.state.drivenConfig.payments
    var opened by remember(product.id, me?.id) { mutableStateOf(false) }
    Button(
        enabled = settings.enabled && !activity.state.busy,
        onClick = {
            if (me == null) activity.requireLogin() else opened = true
        },
    ) { Text("購入する") }
    if (!settings.enabled) Text("現在、購入はできません")
    if (opened && me != null && settings.enabled) {
        PurchasePanel(activity, entry, product, me, settings) { opened = false }
    }
}

@Composable
private fun PurchasePanel(
    activity: MainActivity,
    entry: LibraryEntry,
    product: Product,
    me: Me,
    settings: PurchaseSettings,
    close: () -> Unit,
) {
    val app = activity.application as StoreApplication
    val api = remember(app, me.id) { PurchaseApi(app.api) }
    val scope = rememberCoroutineScope()
    val decision =
        AgeConfirmationPolicy.decision(
            entry.detail.age_rating,
            me.birth_date,
            LocalDate.now(ZoneId.of("Asia/Tokyo")),
        )
    var ageAck by remember { mutableStateOf(false) }
    var attested by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf<PurchaseConfirmationState?>(null) }
    var credential by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var needsAttest by remember { mutableStateOf(false) }
    var needsApproval by remember { mutableStateOf(false) }
    var approvalSent by remember { mutableStateOf(false) }
    var setup by remember { mutableStateOf<AccountPage?>(null) }
    var openSetup by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var order by remember { mutableStateOf<PurchaseOrder?>(null) }
    val methods =
        (
            settings.methods +
                if (product.allow_bank_transfer) {
                    listOf("Virtualaccount")
                } else {
                    emptyList()
                }
        ).distinct()

    fun priceChanged(price: Long?) {
        credential = ""
        codeSent = false
        if (price != null && price in 1..9_999_999) {
            confirmation = confirmation?.changed(price) ?: PurchaseConfirmationState(price)
            attempt = UUID.randomUUID().toString()
            message = "価格が変わりました。新しい価格を確認してください。"
        } else {
            confirmation = null
            message = "価格を取得し直してください。"
        }
    }

    fun launch(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch attemptPurchase@{
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (activity.state.me?.id != me.id) return@attemptPurchase
                when (e.code) {
                    "two_factor_required", "secret_question_required", "billing_required" -> {
                        setup =
                            when (e.code) {
                                "two_factor_required" -> AccountPage.ENABLE
                                "secret_question_required" -> AccountPage.QUESTION
                                else -> AccountPage.BILLING
                            }
                        needsAttest = false
                        needsApproval = false
                        confirmation = null
                        credential = ""
                        codeSent = false
                        message = activity.getString(R.string.purchase_setup_needed)
                    }
                    "price_changed" -> priceChanged(e.priceJpy)
                    "age_attest_required" -> {
                        needsAttest = true
                        confirmation = null
                    }
                    "approval_required" -> {
                        needsApproval = true
                        confirmation = null
                        message = "家族の許可が必要です。"
                    }
                    else -> message = e.message ?: "購入条件を確認してください"
                }
            } catch (_: Exception) {
                message = "通信を確認してください。購入履歴から状態を確認できます。"
            } finally {
                busy = false
            }
        }
    }

    fun check() =
        launch {
            val reply = withContext(Dispatchers.IO) { api.precheck(product.id, ageAck) }
            if (activity.state.me?.id == me.id) {
                setup = null
                confirmation = PurchaseConfirmationState(reply.price_jpy)
                needsAttest = false
                needsApproval = false
            }
        }

    TextButton(enabled = !busy, onClick = close) { Text("購入を閉じる") }
    if (decision in listOf(AgeConfirmation.BLOCKED, AgeConfirmation.PROFILE)) {
        Text("年齢または登録情報を確認してください")
        return
    }
    if (decision == AgeConfirmation.WARNING) {
        Row {
            Checkbox(ageAck, {
                ageAck = it
                confirmation = null
                credential = ""
                codeSent = false
            }, enabled = !busy)
            Text("年齢区分（${entry.detail.age_rating}歳以上）を確認しました")
        }
    }
    val destination = setup
    if (destination != null) {
        Button(enabled = !busy, onClick = { openSetup = true }) {
            Text(activity.getString(destination.title))
        }
        if (openSetup) {
            AccountDialog(activity, me, destination) {
                openSetup = false
                setup = null
                message = activity.getString(R.string.purchase_recheck)
            }
        }
    }
    if (needsAttest) {
        Text("登録した生年月日：${me.birth_date.orEmpty()}")
        Text("偽りがあった場合、アカウントを停止することがあります。")
        Text("未成年者が年齢を偽って購入した場合は取り消しができないことがあります。")
        Row {
            Checkbox(attested, { attested = it }, enabled = !busy)
            Text("生年月日に偽りはありません")
        }
        Button(enabled = attested && !busy, onClick = {
            launch {
                withContext(Dispatchers.IO) { api.attest(checkNotNull(me.birth_date)) }
                needsAttest = false
            }
        }) { Text("同意する") }
    }
    if (needsApproval && !approvalSent) {
        Button(enabled = !busy, onClick = {
            launch {
                // 許可が必要な場合、既存の注文APIは注文を作らず依頼だけ登録する。
                // 購入確認券を送らないため、途中で許可されても課金は起きない。
                try {
                    withContext(Dispatchers.IO) {
                        api.create(PurchaseOrderRequest(product.id, "", attempt, ageAck))
                    }
                } catch (e: ApiException) {
                    if (e.status != 202 || e.code != "approval_required") throw e
                    approvalSent = true
                    message = activity.getString(R.string.purchase_requested)
                }
            }
        }) { Text("家族に許可を依頼する") }
    }
    if (confirmation == null && !needsAttest) {
        Button(
            enabled = !busy && (decision != AgeConfirmation.WARNING || ageAck),
            onClick = { check() },
        ) { Text("購入条件を確認") }
    }
    val current = confirmation
    if (current != null && order == null) {
        Text(product.name)
        Text("買い切りのアプリ・対応OS：${product.platforms.joinToString("／")}")
        Text("送料なし")
        Text("支払い方法：${methods.joinToString("／") { paymentMethodName(it) }}")
        Text("カード・PayPay等はすぐ。コンビニ・振込は支払い期限まで。")
        Text("支払いが確かめられたらすぐに使えます。")
        Text("原則返金しません。重大な場合のみ返金します。")
        TextButton(onClick = { activity.openWeb("/legal/refund") }) { Text("返金の決まり") }
        TextButton(onClick = { activity.openLegal("terms") }) { Text("利用規約") }
        TextButton(onClick = { activity.openLegal("license") }) { Text("ライセンス規約") }
        TextButton(onClick = { activity.openWeb("/legal/tokushoho") }) { Text("特定商取引法に基づく表記") }
        if (!me.has_password) {
            TextButton(enabled = !busy, onClick = {
                launch {
                    withContext(Dispatchers.IO) { api.email(product.id, current.price) }
                    codeSent = true
                    credential = ""
                }
            }) { Text("購入確認コードを送る") }
        }
        OutlinedTextField(
            value = credential,
            onValueChange = { credential = it.take(if (me.has_password) 512 else 6) },
            enabled = !busy,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            label = { Text(if (me.has_password) "パスワード" else "メールの6桁コード") },
            modifier = Modifier.fillMaxWidth(),
        )
        Text("¥${PurchasePolicy.formattedAmount(current.price.toInt())}（税込）")
        Button(
            enabled =
                !busy && methods.isNotEmpty() && credential.isNotEmpty() &&
                    (me.has_password || codeSent),
            onClick = {
                val input =
                    PurchaseConfirmRequest(
                        product.id,
                        current.price,
                        if (me.has_password) "password" else "email",
                        password = if (me.has_password) credential else "",
                        code = if (me.has_password) "" else credential,
                    )
                credential = ""
                launch {
                    val result =
                        withContext(Dispatchers.IO) {
                            val token = api.confirm(input)
                            kotlin.check(activity.state.me?.id == me.id)
                            api.create(PurchaseOrderRequest(product.id, token.purchase_token, attempt, ageAck))
                        }
                    if (activity.state.me?.id == me.id) {
                        if (result.amount_jpy != current.price || result.product_id != product.id) {
                            message = "注文内容が異なります。購入履歴をご確認ください。"
                        } else {
                            order = result
                        }
                    }
                }
            },
        ) { Text("購入を確定する") }
    }
    if (message.isNotBlank()) Text(message)
    order?.let { placed ->
        PaymentOrderPanel(activity, api, placed) {
            order = it
            if (it.status == "paid") {
                activity.refreshAccount()
                activity.detail(entry.detail.slug)
            }
        }
    }
}

private fun paymentMethodName(value: String): String =
    when (value) {
        "Card" -> "カード"
        "Konbini" -> "コンビニ"
        "Paypay" -> "PayPay"
        "Virtualaccount" -> "銀行振込"
        "Amazonpay" -> "Amazon Pay"
        "Googlepay" -> "Google Pay"
        "Applepay" -> "Apple Pay"
        else -> value
    }
