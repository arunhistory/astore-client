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
import com.arunhistory.penace.shared.PaymentFlow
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
    opened: Boolean = false,
) {
    val me = activity.state.me
    val settings = activity.state.drivenConfig.payments
    var opened by remember(product.id, me?.id) { mutableStateOf(opened) }
    Button(
        enabled = settings.enabled && !activity.state.busy,
        onClick = {
            if (me == null) activity.requireLogin() else opened = true
        },
    ) { Text(Words.get(R.string.w_purchase_panel_1)) }
    if (!settings.enabled) Text(Words.get(R.string.w_purchase_panel_2))
    if (opened && me != null && settings.enabled) {
        PurchasePanel(activity, entry, product, me, settings) {
            opened = false
            if (activity.state.purchaseSku == product.sku) activity.state.purchaseSku = null
        }
    }
}

/** [plan] があればサブスクの申し込み（29 §3）。条件・本人の確認は買い切りと同じ。 */
@Composable
internal fun PurchasePanel(
    activity: MainActivity,
    entry: LibraryEntry,
    product: Product,
    me: Me,
    settings: PurchaseSettings,
    plan: Plan? = null,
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
    var terms by remember { mutableStateOf<PurchasePrecheck?>(null) }
    var subscribed by remember { mutableStateOf<Subscription?>(null) }
    var addingCard by remember { mutableStateOf(false) }
    var reloadCards by remember { mutableStateOf(0) }
    var order by remember { mutableStateOf<PurchaseOrder?>(null) }
    var cards by remember { mutableStateOf<List<SavedCard>>(emptyList()) }
    var payWith by remember { mutableStateOf<PayChoice>(PayChoice.Other) }
    var keyDevice by remember { mutableStateOf<String?>(null) }
    var keyFallback by remember { mutableStateOf(false) }
    var keyGuide by remember { mutableStateOf<Int?>(null) }
    var adultAttest by remember { mutableStateOf(false) }
    var adultNeeded by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(me.id, reloadCards) {
        runCatching { withContext(Dispatchers.IO) { api.cards() } }.onSuccess { list ->
            cards = list
            payWith = CardRules.choices(list).first()
        }
    }
    androidx.compose.runtime.LaunchedEffect(me.id) {
        runCatching { withContext(Dispatchers.IO) { api.currentDevice() } }.getOrNull()?.let { device ->
            if (PurchaseKeys.supported() && runCatching { PurchaseKeys.has(device) }.getOrDefault(false)) keyDevice = device
        }
    }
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
            message = Words.get(R.string.w_purchase_panel_3)
        } else {
            confirmation = null
            message = Words.get(R.string.w_purchase_panel_4)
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
                    "adult_attest_required" -> {
                        needsAttest = true
                        adultNeeded = true
                        confirmation = null
                    }
                    "age_attest_required" -> {
                        needsAttest = true
                        confirmation = null
                    }
                    "approval_required" -> {
                        needsApproval = true
                        confirmation = null
                        message = Words.get(R.string.w_purchase_panel_5)
                    }
                    else -> {
                        // 断られた申し込みの番号は使い終わっている。次は新しい番号で送る。
                        if (e.code == "card_declined") attempt = UUID.randomUUID().toString()
                        val known = SubscriptionRules.error(e.code)?.let(activity::getString)
                        message = known ?: e.message ?: Words.get(R.string.w_purchase_panel_6)
                    }
                }
            } catch (_: Exception) {
                message = Words.get(R.string.w_purchase_panel_7)
            } finally {
                busy = false
            }
        }
    }

    fun check() =
        launch {
            val reply = withContext(Dispatchers.IO) { api.precheck(product.id, ageAck, adultAttest) }
            if (activity.state.me?.id == me.id) {
                setup = null
                if (plan != null && !SubscriptionRules.complete(reply)) {
                    message = Words.get(R.string.w_purchase_panel_6)
                    return@launch
                }
                terms = reply
                confirmation = PurchaseConfirmationState(reply.price_jpy)
                needsAttest = false
                needsApproval = false
            }
        }

    TextButton(enabled = !busy, onClick = close) { Text(Words.get(R.string.w_purchase_panel_8)) }
    if (decision in listOf(AgeConfirmation.BLOCKED, AgeConfirmation.PROFILE)) {
        Text(Words.get(R.string.w_purchase_panel_9))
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
            Text(Words.get(R.string.w_purchase_panel_10, entry.detail.age_rating))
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
        Text(Words.get(R.string.w_age_confirmation_dialog_2, me.birth_date.orEmpty()))
        Text(Words.get(R.string.w_age_confirmation_dialog_3))
        Text(Words.get(R.string.w_age_confirmation_dialog_4))
        Row {
            Checkbox(attested, { attested = it }, enabled = !busy)
            Text(Words.get(R.string.w_age_confirmation_dialog_5))
        }
        Button(enabled = PaymentRules.canAttest(attested, me.birth_date) && !busy, onClick = {
            if (adultNeeded) {
                // 18 歳以上向けは入手のたびに確かめ、注文に adult_attest を付ける（24 §7）。
                adultAttest = true
                needsAttest = false
                attested = false
                check()
            } else {
                launch {
                    withContext(Dispatchers.IO) { api.attest(checkNotNull(me.birth_date)) }
                    needsAttest = false
                    attested = false
                }
            }
        }) { Text(Words.get(R.string.w_purchase_panel_11)) }
    }
    if (needsApproval && !approvalSent) {
        Button(enabled = !busy, onClick = {
            launch {
                // 許可が必要な場合、既存の注文APIは注文を作らず依頼だけ登録する。
                // 購入確認券を送らないため、途中で許可されても課金は起きない。
                try {
                    withContext(Dispatchers.IO) {
                        if (plan != null) {
                            api.subscribe(SubscribeRequest(product.id, "", attempt, "", ageAck, adultAttest))
                        } else {
                            api.create(PurchaseOrderRequest(product.id, "", attempt, ageAck))
                        }
                    }
                } catch (e: ApiException) {
                    if (e.status != 202 || e.code != "approval_required") throw e
                    approvalSent = true
                    message = activity.getString(R.string.purchase_requested)
                }
            }
        }) { Text(Words.get(R.string.w_purchase_panel_12)) }
    }
    if (confirmation == null && !needsAttest && subscribed == null) {
        Button(
            enabled = !busy && (decision != AgeConfirmation.WARNING || ageAck),
            onClick = { check() },
        ) { Text(Words.get(R.string.w_purchase_panel_13)) }
    }
    val current = confirmation
    if (current != null && order == null && subscribed == null) {
        val price = PaymentFlow.priceLabel(current.price)
        // 24 §3.2A：最後の確認画面。全部この 1 画面に出し、価格はボタンのすぐ上。
        val asked = terms
        if (plan != null && asked != null) {
            SubscriptionRules.finalLines(plan, asked, price).forEach { Text(lineText(it)) }
        } else {
            PaymentRules.finalItems(product.kind).forEach { item ->
                Text(
                    when (item) {
                        R.string.final_platforms ->
                            activity.getString(
                                item,
                                product.platforms.joinToString(Words.get(R.string.w_purchase_panel_14)),
                            )
                        R.string.final_price -> activity.getString(item, price)
                        R.string.final_methods ->
                            activity.getString(
                                item,
                                methods.joinToString(Words.get(R.string.w_purchase_panel_14)) { paymentMethodName(it) },
                            )
                        R.string.final_kind_app, R.string.final_kind_iap, R.string.final_kind_consumable ->
                            activity.getString(
                                item,
                                product.name,
                            )
                        else -> activity.getString(item)
                    },
                )
            }
        }
        TextButton(onClick = { activity.openWeb("/legal/refund") }) { Text(activity.getString(R.string.final_link_refund)) }
        TextButton(onClick = { activity.openLegal("terms") }) { Text(activity.getString(R.string.final_link_terms)) }
        TextButton(onClick = { activity.openLegal("license") }) { Text(activity.getString(R.string.final_link_license)) }
        TextButton(onClick = { activity.openWeb("/legal/tokushoho") }) { Text(activity.getString(R.string.final_link_tokushoho)) }
        if (plan != null && cards.isEmpty()) {
            // 契約には保存したカードが要る（29 §3）。登録して戻ったら一覧を取り直す。
            Text(activity.getString(R.string.sub_need_card))
            Button(enabled = !busy, onClick = { addingCard = true }) { Text(activity.getString(R.string.card_add)) }
            if (addingCard) {
                AccountDialog(activity, me, AccountPage.CARDS) {
                    addingCard = false
                    reloadCards++
                }
            }
        }
        if (cards.isNotEmpty()) {
            Text(activity.getString(R.string.card_choose))
            CardRules.choices(cards).filter { plan == null || it is PayChoice.Saved }.forEach { choice ->
                Row {
                    androidx.compose.material3.RadioButton(selected = payWith == choice, onClick = { payWith = choice }, enabled = !busy)
                    Text(
                        when (choice) {
                            is PayChoice.Saved -> CardRules.label(choice.card)
                            PayChoice.Other -> activity.getString(R.string.card_other_methods)
                        },
                    )
                }
            }
        }
        val useKey = keyDevice != null && !keyFallback
        if (!useKey && !me.has_password) {
            TextButton(enabled = !busy, onClick = {
                launch {
                    withContext(Dispatchers.IO) { api.email(product.id, current.price) }
                    codeSent = true
                    credential = ""
                }
            }) { Text(activity.getString(R.string.purchase_send_code)) }
        }
        keyGuide?.let { Text(activity.getString(it)) }
        if (!useKey) {
            OutlinedTextField(
                value = credential,
                onValueChange = { credential = it.take(if (me.has_password) 512 else 6) },
                enabled = !busy,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(activity.getString(if (me.has_password) R.string.purchase_password else R.string.purchase_email_code)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(if (plan != null) activity.getString(SubscriptionRules.every(plan.period), price) else price)
        Button(
            enabled =
                !busy && methods.isNotEmpty() && (plan == null || payWith is PayChoice.Saved) &&
                    (useKey || (credential.isNotEmpty() && (me.has_password || codeSent))),
            onClick = {
                val typed = credential
                credential = ""
                val card = (payWith as? PayChoice.Saved)?.card?.id
                launch {
                    val token =
                        if (useKey) {
                            val device = checkNotNull(keyDevice)
                            val challenge = withContext(Dispatchers.IO) { api.challenge(product.id) }
                            val message =
                                PurchasePolicy.confirmationMessage(challenge.challenge, product.id, current.price.toInt())
                            val (outcome, signature) =
                                PurchaseKeys.sign(
                                    activity,
                                    device,
                                    message,
                                    activity.getString(R.string.key_prompt_title),
                                    activity.getString(R.string.key_prompt_password),
                                )
                            val next = DeviceKeyPolicy.after(outcome)
                            if (next.forgetKey) {
                                PurchaseKeys.forget(device)
                                runCatching { withContext(Dispatchers.IO) { api.forgetKey(device) } }
                            }
                            if (signature == null || next.showPassword) {
                                keyFallback = true
                                keyGuide = next.guide
                                return@launch
                            }
                            withContext(Dispatchers.IO) {
                                api.confirm(
                                    PurchaseConfirmRequest(
                                        product.id,
                                        current.price,
                                        "device_key",
                                        challenge_id = challenge.challenge_id,
                                        signature = signature,
                                    ),
                                )
                            }
                        } else {
                            val input =
                                PurchaseConfirmRequest(
                                    product.id,
                                    current.price,
                                    if (me.has_password) "password" else "email",
                                    password = if (me.has_password) typed else "",
                                    code = if (me.has_password) "" else typed,
                                )
                            withContext(Dispatchers.IO) { api.confirm(input) }
                        }
                    if (plan != null) {
                        val made =
                            withContext(Dispatchers.IO) {
                                kotlin.check(activity.state.me?.id == me.id)
                                api.subscribe(
                                    SubscribeRequest(
                                        product.id,
                                        token.purchase_token,
                                        attempt,
                                        checkNotNull(card),
                                        ageAck,
                                        adultAttest,
                                    ),
                                )
                            }
                        if (activity.state.me?.id == me.id) subscribed = made
                        return@launch
                    }
                    val result =
                        withContext(Dispatchers.IO) {
                            kotlin.check(activity.state.me?.id == me.id)
                            api.create(
                                PurchaseOrderRequest(
                                    product.id,
                                    token.purchase_token,
                                    attempt,
                                    ageAck,
                                    pay_with = if (card != null) "saved_card" else "page",
                                    card_id = card,
                                    adult_attest = adultAttest,
                                ),
                            )
                        }
                    if (activity.state.me?.id == me.id) {
                        if (result.amount_jpy != current.price || result.product_id != product.id) {
                            message = activity.getString(R.string.purchase_mismatch)
                        } else {
                            order = result
                        }
                    }
                }
            },
        ) { Text(activity.getString(if (plan != null) R.string.sub_confirm else PaymentRules.CONFIRM_BUTTON)) }
    }
    if (message.isNotBlank()) Text(message)
    subscribed?.let { made -> SubscribedPanel(api, made) { subscribed = it } }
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
        "Card" -> Words.get(R.string.w_purchase_panel_15)
        "Konbini" -> Words.get(R.string.w_purchase_panel_16)
        "Paypay" -> "PayPay"
        "Virtualaccount" -> Words.get(R.string.w_purchase_panel_17)
        "Amazonpay" -> "Amazon Pay"
        "Googlepay" -> "Google Pay"
        "Applepay" -> "Apple Pay"
        else -> value
    }
