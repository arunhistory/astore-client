package com.arunhistory.store

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

// 29 サブスク：ストアアプリの画面の決まり。
class SubscriptionsTest {
    private val plan =
        Plan(
            "p",
            "utamita.pro.month",
            "プロ",
            price_jpy = 500,
            period = "month",
            trial_days = 3,
            apps = listOf(PlanApp("utamita-a", "うたみたA", "pro"), PlanApp("studio-a", "スタジオA", "pro")),
        )
    private val terms = PurchasePrecheck(500, "month", 3, "2027-01-04", "2027-02-04")

    private fun contract(
        status: String = "active",
        renew: Boolean = true,
        trial: Boolean = false,
    ) = Subscription("i", "p", "プロ", "month", 500, status, trial, renew, if (renew) "2027-02-04" else null, "2027-02-10")

    // 29 §3.1：最後の確認画面に、特商法の項目が全部、決まった順で出る。
    @Test
    fun finalScreenHasEveryItem() {
        val lines = SubscriptionRules.finalLines(plan, terms, "¥500（税込）")
        assertEquals(
            listOf(
                R.string.sub_final_kind_month,
                R.string.sub_final_apps,
                R.string.sub_final_price_month,
                R.string.sub_final_trial,
                R.string.sub_final_first,
                R.string.sub_final_next,
                R.string.sub_final_term,
                R.string.final_no_shipping,
                R.string.sub_final_method,
                R.string.sub_final_delivery,
                R.string.sub_final_cancel,
                R.string.sub_final_refund,
                R.string.final_terms,
            ),
            lines.map { it.id },
        )
        assertEquals("うたみたA・スタジオA", lines[1].args.single())
        val trial = lines[3].args
        assertEquals("3", trial[0])
        assertEquals(SubscriptionRules.date("2027-01-03"), trial[1])
        assertEquals(SubscriptionRules.date("2027-01-04"), trial[2])
    }

    @Test
    fun noTrialNoTrialLine() {
        val lines = SubscriptionRules.finalLines(plan, terms.copy(trial_days = 0), "x").map { it.id }
        assertFalse(R.string.sub_final_trial in lines)
        val yearly = SubscriptionRules.finalLines(plan, terms.copy(period = "year"), "x").map { it.id }
        assertTrue(R.string.sub_final_kind_year in yearly && R.string.sub_final_price_year in yearly)
    }

    // 日付が欠けた返事では、申し込みの画面を出さない。
    @Test
    fun incompleteTermsStop() {
        assertTrue(SubscriptionRules.complete(terms))
        assertFalse(SubscriptionRules.complete(PurchasePrecheck(500)))
        assertFalse(SubscriptionRules.complete(terms.copy(next_charge_on = null)))
        assertFalse(SubscriptionRules.complete(terms.copy(first_charge_on = "あした")))
    }

    @Test
    fun statusLines() {
        assertEquals(R.string.sub_active, SubscriptionRules.status(contract()).id)
        assertEquals(R.string.sub_trial, SubscriptionRules.status(contract(trial = true)).id)
        assertEquals(R.string.sub_stopped, SubscriptionRules.status(contract(renew = false)).id)
        assertEquals(R.string.sub_stopped, SubscriptionRules.status(contract(renew = false, trial = true)).id)
        assertEquals(R.string.sub_past_due, SubscriptionRules.status(contract("past_due")).id)
        assertEquals(R.string.sub_ended, SubscriptionRules.status(contract("ended", false)).id)
        assertTrue(SubscriptionRules.canCancel(contract("past_due")))
        assertFalse(SubscriptionRules.canCancel(contract(renew = false)))
    }

    @Test
    fun wordsForRejections() {
        listOf("card_declined", "card_required", "card_in_use", "renewing", "subscription_state", "already_owned", "monthly_limit")
            .forEach { assertTrue(it, SubscriptionRules.error(it) != null) }
        assertNull(SubscriptionRules.error("not_found"))
    }

    @Test
    fun dates() {
        assertEquals("2027年1月4日", SubscriptionRules.date("2027-01-04", Locale.JAPAN))
        assertEquals("2026-12-31", SubscriptionRules.trialEnd("2027-01-01"))
    }

    // 買い切りのサーバーの返事（サブスクの項目なし）も、今までどおり読める。
    @Test
    fun readsServerReplies() {
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(PurchasePrecheck(500), json.decodeFromString<PurchasePrecheck>("""{"price_jpy":500}"""))
        val raw =
            """{"id":"i","product_id":"p","name":"プロ","period":"month","amount_jpy":500,"status":"active","in_trial":true,"renew":true,
            "next_charge_on":"2027-01-04","usable_until":null,"card_id":"cs_1","can_resume":false,"can_change_card":true,"can_repay":false,
            "apps":[{"slug":"a","name":"A","feature":"pro"}],"created_at":"2027-01-01T00:00:00Z"}"""
        assertEquals("2027-01-04", json.decodeFromString<Subscription>(raw).next_charge_on)
    }

    // 解約は本人の確認なしで押せる（29 §5）。確認が要る画面の一覧に入れない。
    @Test
    fun cancelNeedsNoReauth() {
        val source = File(System.getProperty("astore.android.source"), "kotlin/com/arunhistory/store/AccountDialog.kt").readText()
        val needs = source.substringAfter("val needsCheck =").substringBefore("-> true")
        assertFalse(needs.contains("SUBSCRIPTIONS"))
    }

    // 指紋・顔の確認の画面は、この許可が無いと開けない。
    @Test
    fun manifestHasBiometric() {
        val manifest = File(System.getProperty("astore.android.source"), "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.USE_BIOMETRIC"))
    }
}
