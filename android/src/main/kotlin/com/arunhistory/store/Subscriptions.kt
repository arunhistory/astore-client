package com.arunhistory.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// 29 サブスク：ストアアプリの決まり（画面から分けて試験する）。

@Serializable
data class PlanApp(val slug: String, val name: String, val feature: String)

@Serializable
data class Plan(
    val product_id: String,
    val sku: String,
    val name: String,
    val description: String = "",
    val price_jpy: Long,
    val period: String,
    val trial_days: Int = 0,
    val owned: Boolean = false,
    val apps: List<PlanApp> = emptyList(),
) {
    /** 購入の画面は商品として受け取る。 */
    fun product() = Product(product_id, sku, name, "subscription", listOf("android"), price_jpy, owned)
}

@Serializable
data class Plans(val items: List<Plan> = emptyList())

@Serializable
data class SubscribeRequest(
    val product_id: String,
    val purchase_token: String,
    val idempotency_key: String,
    val card_id: String,
    val age_ack: Boolean,
    val adult_attest: Boolean,
)

@Serializable
data class Subscription(
    val id: String,
    val product_id: String,
    val name: String,
    val period: String,
    val amount_jpy: Long,
    val status: String,
    val in_trial: Boolean = false,
    val renew: Boolean = false,
    val next_charge_on: String? = null,
    val usable_until: String? = null,
    val card_id: String = "",
    val can_resume: Boolean = false,
    val can_change_card: Boolean = false,
    val can_repay: Boolean = false,
    val apps: List<PlanApp> = emptyList(),
)

@Serializable
data class Subscriptions(val items: List<Subscription> = emptyList())

@Serializable
data class SubscriptionCard(val card_id: String)

@Serializable
data class SubscriptionRepay(val card_id: String, val idempotency_key: String)

/** 辞書の番号と、そこへ入れる言葉。 */
data class Line(val id: Int, val args: List<String> = emptyList())

object SubscriptionRules {
    private val day = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun date(
        value: String,
        locale: Locale = Locale.getDefault(),
    ): String =
        runCatching {
            LocalDate.parse(value).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
        }.getOrDefault(value)

    fun every(period: String) = if (period == "year") R.string.sub_per_year else R.string.sub_per_month

    /** お試しの最後の日（最初の引き落としの前の日）。 */
    fun trialEnd(firstCharge: String): String = LocalDate.parse(firstCharge).minusDays(1).toString()

    /** サーバーの返事に、最後の確認画面に要る日付が全部あるか。欠けていれば申し込ませない。 */
    fun complete(terms: PurchasePrecheck?): Boolean =
        terms != null && terms.period in setOf("month", "year") && terms.trial_days >= 0 &&
            terms.first_charge_on?.matches(day) == true && terms.next_charge_on?.matches(day) == true

    /** 29 §3.1：最後の確認画面に全部出す項目。順番もこのとおり。 */
    fun finalLines(
        plan: Plan,
        terms: PurchasePrecheck,
        price: String,
    ): List<Line> {
        val first = checkNotNull(terms.first_charge_on)
        val next = checkNotNull(terms.next_charge_on)
        val yearly = terms.period == "year"
        return buildList {
            add(Line(if (yearly) R.string.sub_final_kind_year else R.string.sub_final_kind_month, listOf(plan.name)))
            add(Line(R.string.sub_final_apps, listOf(plan.apps.map { it.name }.distinct().joinToString("・"))))
            add(Line(if (yearly) R.string.sub_final_price_year else R.string.sub_final_price_month, listOf(price)))
            if (terms.trial_days > 0) {
                add(Line(R.string.sub_final_trial, listOf(terms.trial_days.toString(), date(trialEnd(first)), date(first), price)))
            }
            add(Line(R.string.sub_final_first, listOf(date(first))))
            add(Line(R.string.sub_final_next, listOf(date(next))))
            add(Line(R.string.sub_final_term))
            add(Line(R.string.final_no_shipping))
            add(Line(R.string.sub_final_method))
            add(Line(R.string.sub_final_delivery))
            add(Line(R.string.sub_final_cancel))
            add(Line(R.string.sub_final_refund))
            add(Line(R.string.final_terms))
        }
    }

    /** 契約の画面の、今の状態の 1 行。 */
    fun status(item: Subscription): Line =
        when {
            item.status == "starting" -> Line(R.string.sub_starting)
            item.status == "past_due" -> Line(R.string.sub_past_due, listOf(date(item.usable_until.orEmpty())))
            item.status == "active" && !item.renew -> Line(R.string.sub_stopped, listOf(date(item.usable_until.orEmpty())))
            item.status == "active" && item.in_trial -> Line(R.string.sub_trial, listOf(date(item.next_charge_on.orEmpty())))
            item.status == "active" -> Line(R.string.sub_active, listOf(date(item.next_charge_on.orEmpty())))
            else -> Line(R.string.sub_ended)
        }

    fun canCancel(item: Subscription) = item.renew && item.status in setOf("starting", "active", "past_due")

    /** サーバーの断り方 → 画面の言葉。 */
    fun error(code: String): Int? =
        when (code) {
            "card_declined" -> R.string.sub_err_declined
            "card_required", "card_not_found" -> R.string.sub_err_card
            "card_in_use" -> R.string.sub_err_in_use
            "renewing" -> R.string.sub_err_renewing
            "subscription_state", "subscription_busy" -> R.string.sub_err_state
            "already_owned" -> R.string.sub_err_owned
            "monthly_limit" -> R.string.sub_err_limit
            else -> null
        }
}

private val idShape = Regex("[0-9a-f-]{36}")

private fun contract(
    id: String,
    action: String = "",
): String {
    require(id.matches(idShape))
    return "/v1/me/subscriptions/$id$action"
}

internal fun PurchaseApi.plans(slug: String): List<Plan> = decode<Plans>(get("/v1/plans", mapOf("app" to slug))).items

internal fun PurchaseApi.subscribe(input: SubscribeRequest): Subscription =
    decode(post("/v1/subscriptions", api.json.encodeToString(input)))

internal fun PurchaseApi.subscriptions(): List<Subscription> = decode<Subscriptions>(get("/v1/me/subscriptions")).items

internal fun PurchaseApi.subscription(id: String): Subscription = decode(get(contract(id)))

internal fun PurchaseApi.cancelSubscription(id: String): Subscription = decode(post(contract(id, "/cancel"), "{}"))

internal fun PurchaseApi.resumeSubscription(id: String): Subscription = decode(post(contract(id, "/resume"), "{}"))

internal fun PurchaseApi.changeCard(
    id: String,
    card: String,
): Subscription = decode(post(contract(id, "/card"), api.json.encodeToString(SubscriptionCard(card))))

internal fun PurchaseApi.repay(
    id: String,
    card: String,
    key: String,
): PurchaseOrder = decode(post(contract(id, "/repay"), api.json.encodeToString(SubscriptionRepay(card, key))))
