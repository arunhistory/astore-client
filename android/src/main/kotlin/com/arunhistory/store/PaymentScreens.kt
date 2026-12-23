package com.arunhistory.store

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

// 24 §5.1：保存したカード（登録・削除）と、§3.2 の購入の確認に指紋・顔を使う設定。
@Composable
internal fun CardsForm(form: AccountEditor) {
    val api = remember { PurchaseApi((form.activity.application as StoreApplication).api) }
    var cards by remember { mutableStateOf<List<SavedCard>?>(null) }
    var link by remember { mutableStateOf<String?>(null) }
    var device by remember { mutableStateOf<String?>(null) }
    var keyOn by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        form.execute({ api.cards() to api.currentDevice() }) { (list, current) ->
            cards = list
            device = current
            keyOn = current != null && PurchaseKeys.supported() && runCatching { PurchaseKeys.has(current) }.getOrDefault(false)
        }
    }
    link?.takeIf(::validPaymentPage)?.let { url ->
        PaymentWebSheet(url) {
            link = null
            reload++
        }
    }
    val list = cards ?: return
    Text(stringResource(R.string.card_title))
    if (list.isEmpty()) Text(stringResource(R.string.card_none))
    list.forEach { card ->
        Row {
            Text(CardRules.label(card))
            TextButton(enabled = !form.busy, onClick = { form.execute({ api.deleteCard(card.id) }) { reload++ } }) {
                Text(stringResource(R.string.card_delete))
            }
        }
    }
    if (list.size < 5) {
        AccountSubmit(form, true, R.string.card_add) { form.execute({ api.addCard() }) { link = it } }
    }
    Text(stringResource(R.string.key_title))
    val current = device
    when {
        !PurchaseKeys.supported() || current == null -> Text(stringResource(R.string.key_unsupported))
        keyOn ->
            AccountSubmit(form, true, R.string.key_off) {
                form.execute({ api.forgetKey(current) }) {
                    PurchaseKeys.forget(current)
                    keyOn = false
                }
            }
        else ->
            AccountSubmit(form, true, R.string.key_on) {
                form.execute({
                    val public = PurchaseKeys.create(current)
                    try {
                        api.saveKey(PurchaseKeyRequest(current, public))
                    } catch (e: Exception) {
                        PurchaseKeys.forget(current)
                        throw e
                    }
                }) { keyOn = true }
            }
    }
}
