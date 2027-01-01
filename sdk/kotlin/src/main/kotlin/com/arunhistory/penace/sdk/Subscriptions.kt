package com.arunhistory.penace.sdk

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant

// 29 §6：サブスク（自動更新の契約）。

/** period は month か year。trialDays はこの人がまだ使えるお試しの日数（使ったあとは 0）。 */
data class Plan(
    val sku: String,
    val name: String,
    val description: String,
    val priceJpy: Long,
    val period: String,
    val trialDays: Int,
    val features: List<String>,
    val owned: Boolean,
)

/** 使える機能。expiresAt を過ぎたら使わせない（続いている契約は、つながるたびに延びる）。 */
data class Subscribed(
    val feature: String,
    val sku: String,
    val expiresAt: Instant,
    val fromCache: Boolean,
)

internal object SubscriptionParse {
    fun plans(body: JsonObject): List<Plan> =
        body.getValue("items").jsonArray.map {
            val o = it.jsonObject
            val text = { key: String -> o.getValue(key).jsonPrimitive.content }
            Plan(
                text("sku"),
                text("name"),
                o["description"]?.jsonPrimitive?.content.orEmpty(),
                o["price_jpy"]?.jsonPrimitive?.longOrNull ?: 0,
                text("period"),
                o["trial_days"]?.jsonPrimitive?.longOrNull?.toInt() ?: 0,
                o["features"]?.jsonArray?.map { f -> f.jsonPrimitive.content }.orEmpty(),
                o["owned"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }

    fun receipts(body: JsonObject): List<String> =
        body.getValue("items").jsonArray.map { it.jsonObject.getValue("receipt").jsonPrimitive.content }
}

/** 契約の証明の扱い：毎回ストアに聞き、つながらないときだけ前の分を期限まで使う。 */
internal class SubscriptionKeeper(
    private val storage: PenaceStorage,
    private val pkg: String,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
    private val keys: suspend () -> Map<String, String>?,
    private val fetch: suspend () -> Answer,
) {
    suspend fun current(): PenaceResult<List<Subscribed>> {
        val known = keys() ?: return PenaceResult.Offline
        val answer = fetch()
        if (answer.code == 3) return saved(known)
        val result = Codes.map(answer.code, answer.json, answer.resolution, SubscriptionParse::receipts)
        if (result !is PenaceResult.Ok) {
            // ログインしていない・入手していないと分かったら、前の分も使わせない。
            if (answer.code == 1 || answer.code == 4) save(emptyList())
            @Suppress("UNCHECKED_CAST")
            return result as PenaceResult<List<Subscribed>>
        }
        save(result.value)
        return PenaceResult.Ok(check(result.value, known, false))
    }

    private fun save(list: List<String>) {
        storage.put("subscriptions", JsonArray(list.map(::JsonPrimitive)).toString())
        storage.put("subscriptions_at", now().toString())
    }

    private fun saved(known: Map<String, String>): PenaceResult<List<Subscribed>> {
        val raw = storage.get("subscriptions") ?: return PenaceResult.Offline
        // 端末の時計を戻して延ばすことはできない。
        if (now() < (storage.get("subscriptions_at")?.toLongOrNull() ?: 0) - 300) return PenaceResult.Offline
        val list = runCatching { Json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content } }.getOrDefault(emptyList())
        return PenaceResult.Ok(check(list, known, true))
    }

    private fun check(
        list: List<String>,
        known: Map<String, String>,
        cached: Boolean,
    ): List<Subscribed> =
        list.mapNotNull { jws ->
            runCatching { PenaceTokens.verify(jws, known, "subscription", pkg, now(), audienceClaim = "app") }.getOrNull()?.let {
                Subscribed(it.text("feature"), it.text("sku"), Instant.ofEpochSecond(it.number("exp")), cached)
            }
        }
}
