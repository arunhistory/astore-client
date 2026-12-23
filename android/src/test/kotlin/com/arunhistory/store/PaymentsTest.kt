package com.arunhistory.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentsTest {
    // 24 §16.2：最後の確認画面に §3.2A の項目が全部あり、ボタンの文字が「購入を確定する」。
    @Test
    fun finalConfirmation() {
        val items = PaymentRules.finalItems("app")
        assertEquals(
            listOf(
                R.string.final_kind_app,
                R.string.final_platforms,
                R.string.final_price,
                R.string.final_no_shipping,
                R.string.final_methods,
                R.string.final_timing,
                R.string.final_delivery,
                R.string.final_refund,
                R.string.final_terms,
            ),
            items,
        )
        assertEquals(R.string.final_kind_consumable, PaymentRules.finalItems("consumable").first())
        assertEquals(R.string.purchase_confirm, PaymentRules.CONFIRM_BUTTON)
    }

    // 24 §16.2：WebView：fincode の頭は中で開き、paypay:// は外に渡す。
    @Test
    fun webViewRouting() {
        assertEquals(PaymentRoute.INSIDE, PaymentRules.route("https://secure.fincode.jp/v1/pay?x=1"))
        assertEquals(PaymentRoute.INSIDE, PaymentRules.route("https://acs.card.example/3ds"))
        assertEquals(PaymentRoute.EXTERNAL, PaymentRules.route("paypay://payment?link_key=abc"))
        assertEquals(
            PaymentRoute.EXTERNAL,
            PaymentRules.route("intent://payment#Intent;scheme=paypay;package=jp.ne.paypay.android.app;end"),
        )
        assertEquals(PaymentRoute.BLOCK, PaymentRules.route("http://secure.fincode.jp/"))
        assertEquals(PaymentRoute.BLOCK, PaymentRules.route("javascript:alert(1)"))
        assertEquals(PaymentRoute.BLOCK, PaymentRules.route("https://a@secure.fincode.jp/"))
    }

    // 24 §16.2：戻り先でシートが閉じる。
    @Test
    fun returnClosesSheet() {
        assertEquals(PaymentRoute.CLOSE, PaymentRules.route("https://penaceoc.com/pay/return/00000000-0000-4000-8000-000000000001?r=ok"))
        assertEquals(PaymentRoute.CLOSE, PaymentRules.route("https://penaceoc.com/pay/return/card?r=cancel"))
        assertEquals(PaymentRoute.INSIDE, PaymentRules.route("https://penaceoc.com/pay/3ds/x"))
    }

    // 24 §16.2：awaiting_payment で払い方の画面。
    @Test
    fun awaitingShowsHowToPay() {
        assertEquals(R.string.order_how_to_pay, PaymentRules.screen("awaiting_payment"))
        assertEquals(R.string.order_paid, PaymentRules.screen("paid"))
        assertEquals(R.string.order_checking, PaymentRules.screen("pending"))
        assertEquals(R.string.order_not_paid, PaymentRules.screen("failed"))
    }

    // 24 §16.2：指紋が取り消しならパスワードの欄。
    @Test
    fun cancelShowsPassword() {
        val next = DeviceKeyPolicy.after(KeyOutcome.CANCELLED)
        assertTrue(next.showPassword)
        assertNull(next.guide)
        assertFalse(next.forgetKey)
        assertFalse(DeviceKeyPolicy.after(KeyOutcome.SIGNED).showPassword)
    }

    // 24 §16.2：鍵が無効ならパスワードで続け、設定をもう一度オンにする案内。
    @Test
    fun invalidKeyGuides() {
        val next = DeviceKeyPolicy.after(KeyOutcome.INVALID)
        assertTrue(next.showPassword)
        assertTrue(next.forgetKey)
        assertEquals(R.string.key_invalid_guide, next.guide)
    }

    // 24 §16.2：保存したカードの一覧と「ほかの支払い方法」。
    @Test
    fun savedCardsAndOther() {
        val cards = (1..6).map { SavedCard("cs_$it", "010$it", "VISA", "2812") }
        val choices = CardRules.choices(cards)
        assertEquals(6, choices.size)
        assertEquals(PayChoice.Other, choices.last())
        assertEquals("VISA ****0101  12/28", CardRules.label(cards.first()))
        assertEquals(listOf(PayChoice.Other), CardRules.choices(emptyList()))
    }

    // 24 §16.2：生年月日の確認の画面（チェックしないと押せない・生年月日が出る）。
    @Test
    fun ageAttestNeedsCheck() {
        assertFalse(PaymentRules.canAttest(false, "2000-01-02"))
        assertTrue(PaymentRules.canAttest(true, "2000-01-02"))
        assertFalse(PaymentRules.canAttest(true, null))
    }

    // 24 §16.2：購入履歴と領収書を開く（払い終わった注文だけ）。
    @Test
    fun historyReceipt() {
        assertTrue(PaymentRules.receiptAvailable("paid"))
        listOf("pending", "awaiting_payment", "refunded", "expired").forEach { assertFalse(PaymentRules.receiptAvailable(it)) }
    }
}
