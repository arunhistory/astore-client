package com.arunhistory.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arunhistory.penace.shared.PaymentFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
internal fun lineText(line: Line): String = stringResource(line.id, *line.args.toTypedArray())

/** 製品ページのプラン（29 §5）。プランが無いアプリでは何も出さない。 */
@Composable
internal fun PlanSection(
    activity: MainActivity,
    entry: LibraryEntry,
) {
    val me = activity.state.me ?: return
    val settings = activity.state.drivenConfig.payments
    if (!settings.enabled || !settings.subscription_enabled) return
    val slug = entry.detail.slug
    val api = remember(activity, me.id) { PurchaseApi((activity.application as StoreApplication).api) }
    var plans by remember(slug, me.id) { mutableStateOf<List<Plan>>(emptyList()) }
    var reload by remember(slug, me.id) { mutableIntStateOf(0) }
    var open by remember(slug, me.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(slug, me.id, reload, activity.state.purchaseSku) {
        runCatching { withContext(Dispatchers.IO) { api.plans(slug) } }.onSuccess { list ->
            plans = list
            // アプリの中から開かれたとき（subscribe）は、そのプランを開いておく。
            list.firstOrNull { it.sku == activity.state.purchaseSku && !it.owned }?.let { open = it.sku }
        }
    }
    if (plans.isEmpty()) return
    GroupCard(stringResource(R.string.sub_title)) {
        plans.forEach { plan ->
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(plan.name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(SubscriptionRules.every(plan.period), PaymentFlow.priceLabel(plan.price_jpy)))
                if (plan.trial_days > 0 && !plan.owned) Text(stringResource(R.string.sub_plan_trial, plan.trial_days))
                if (plan.description.isNotBlank()) Text(plan.description, style = MaterialTheme.typography.bodyMedium)
                val others = plan.apps.filter { it.slug != slug }.map { it.name }.distinct()
                if (others.isNotEmpty()) Text(stringResource(R.string.sub_plan_also, others.joinToString("・")))
                when {
                    plan.owned -> Text(stringResource(R.string.sub_plan_owned))
                    open == plan.sku ->
                        PurchasePanel(activity, entry, plan.product(), me, settings, plan) {
                            open = null
                            if (activity.state.purchaseSku == plan.sku) activity.state.purchaseSku = null
                            reload++
                        }
                    else ->
                        Button(enabled = !activity.state.busy, onClick = { open = plan.sku }) {
                            Text(stringResource(R.string.sub_plan_open))
                        }
                }
            }
        }
    }
}

/** 申し込みの結果。返事待ちなら 2 秒ごとに聞き、1 分で決まらなければ後で見てもらう。 */
@Composable
internal fun SubscribedPanel(
    api: PurchaseApi,
    item: Subscription,
    changed: (Subscription) -> Unit,
) {
    var slow by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, item.status) {
        if (item.status != "starting") return@LaunchedEffect
        repeat(30) {
            delay(2_000)
            runCatching { withContext(Dispatchers.IO) { api.subscription(item.id) } }.onSuccess {
                if (it.status != "starting") {
                    changed(it)
                    return@LaunchedEffect
                }
            }
        }
        slow = true
    }
    when {
        item.status == "starting" -> Text(stringResource(if (slow) R.string.order_slow else R.string.sub_starting))
        item.status == "failed" -> Text(stringResource(R.string.sub_err_declined))
        else -> {
            Text(stringResource(R.string.sub_done))
            Text(lineText(SubscriptionRules.status(item)))
            Text(stringResource(R.string.sub_done_where))
        }
    }
}

private enum class CardUse { CHANGE, REPAY }

/** アカウント →「サブスク」（29 §5）。解約に本人の確認は要らない。 */
@Composable
internal fun SubscriptionsForm(form: AccountEditor) {
    val api = remember { PurchaseApi((form.activity.application as StoreApplication).api) }
    var items by remember { mutableStateOf<List<Subscription>?>(null) }
    var cards by remember { mutableStateOf<List<SavedCard>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var stopping by remember { mutableStateOf<Subscription?>(null) }
    var choosing by remember { mutableStateOf<Pair<String, CardUse>?>(null) }
    var paying by remember { mutableStateOf<Pair<String, PurchaseOrder>?>(null) }
    LaunchedEffect(reload) {
        form.execute({ api.subscriptions() to runCatching { api.cards() }.getOrDefault(emptyList()) }) { (list, saved) ->
            items = list
            cards = saved
        }
    }
    val replace = { fresh: Subscription ->
        items = items?.map { if (it.id == fresh.id) fresh else it }
        choosing = null
    }
    stopping?.let { item ->
        CancelDialog(item, close = { stopping = null }) {
            stopping = null
            form.execute({ api.cancelSubscription(item.id) }) { replace(it) }
        }
    }
    val list = items ?: return
    if (list.isEmpty()) {
        Text(stringResource(R.string.sub_none))
        return
    }
    list.forEach { item ->
        GroupCard(item.name) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(SubscriptionRules.every(item.period), PaymentFlow.priceLabel(item.amount_jpy)))
                Text(lineText(SubscriptionRules.status(item)))
                Text(stringResource(R.string.sub_final_apps, item.apps.map { it.name }.distinct().joinToString("・")))
                cards.firstOrNull { it.id == item.card_id }?.takeIf { item.renew }?.let {
                    Text(stringResource(R.string.sub_card_now, CardRules.label(it)))
                }
                paying?.takeIf { it.first == item.id }?.let { (_, order) ->
                    PaymentOrderPanel(form.activity, api, order) { fresh ->
                        paying = item.id to fresh
                        if (fresh.status == "paid") {
                            paying = null
                            reload++
                        }
                    }
                }
                val use = choosing?.takeIf { it.first == item.id }?.second
                if (use != null) {
                    CardChoice(form, cards, item.card_id) { card ->
                        when (use) {
                            CardUse.CHANGE -> form.execute({ api.changeCard(item.id, card) }) { replace(it) }
                            CardUse.REPAY -> {
                                val key = UUID.randomUUID().toString()
                                form.execute({ api.repay(item.id, card, key) }) {
                                    choosing = null
                                    if (it.status == "paid") reload++ else paying = item.id to it
                                }
                            }
                        }
                    }
                }
                SubscriptionButtons(form, item, { stopping = item }, { choosing = item.id to it }) {
                    form.execute({ api.resumeSubscription(item.id) }) { replace(it) }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionButtons(
    form: AccountEditor,
    item: Subscription,
    cancel: () -> Unit,
    card: (CardUse) -> Unit,
    resume: () -> Unit,
) {
    if (item.can_repay) AccountSubmit(form, true, R.string.sub_repay) { card(CardUse.REPAY) }
    if (item.can_resume) AccountSubmit(form, true, R.string.sub_resume, resume)
    if (item.can_change_card && item.renew && !item.can_repay) {
        OutlinedButton(enabled = !form.busy, onClick = { card(CardUse.CHANGE) }) { Text(stringResource(R.string.sub_change_card)) }
    }
    if (SubscriptionRules.canCancel(item)) {
        OutlinedButton(enabled = !form.busy, onClick = cancel) { Text(stringResource(R.string.sub_cancel)) }
    }
}

@Composable
private fun CancelDialog(
    item: Subscription,
    close: () -> Unit,
    confirm: () -> Unit,
) {
    val last = item.next_charge_on?.let { SubscriptionRules.date(SubscriptionRules.trialEnd(it)) }.orEmpty()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.sub_cancel)) },
        text = {
            Text(
                if (item.status == "active") {
                    stringResource(R.string.sub_cancel_body, item.name, last)
                } else {
                    stringResource(R.string.sub_cancel_now, item.name)
                },
            )
        },
        confirmButton = { TextButton(onClick = confirm) { Text(stringResource(R.string.sub_cancel_yes)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.sub_cancel_no)) } },
    )
}

@Composable
private fun CardChoice(
    form: AccountEditor,
    cards: List<SavedCard>,
    current: String,
    chosen: (String) -> Unit,
) {
    var pick by remember { mutableStateOf(cards.firstOrNull { it.id == current }?.id ?: cards.firstOrNull()?.id) }
    Text(stringResource(R.string.sub_choose_card))
    cards.forEach { card ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = pick == card.id, onClick = { pick = card.id }, enabled = !form.busy)
            Text(CardRules.label(card))
        }
    }
    if (cards.size < 5) {
        TextButton(enabled = !form.busy, onClick = { form.go(AccountPage.CARDS) }) { Text(stringResource(R.string.card_add)) }
    }
    AccountSubmit(form, pick != null, R.string.sub_use_card) { pick?.let(chosen) }
}
