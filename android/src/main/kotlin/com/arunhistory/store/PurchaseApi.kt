package com.arunhistory.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject

@Serializable
data class PurchaseSettings(
    val enabled: Boolean = false,
    val consumable_enabled: Boolean = false,
    val methods: List<String> = emptyList(),
    val konbini_term_days: Int = 3,
    val transfer_term_days: Int = 3,
)

@Serializable
data class PurchasePrecheck(val price_jpy: Long)

@Serializable
data class PurchaseEmailRequest(val product_id: String, val expected_price_jpy: Long)

@Serializable
data class PurchaseConfirmRequest(
    val product_id: String,
    val expected_price_jpy: Long,
    val method: String,
    val password: String = "",
    val code: String = "",
    val challenge_id: String = "",
    val signature: String = "",
)

@Serializable
data class PurchaseToken(val purchase_token: String)

@Serializable
data class PurchaseOrderRequest(
    val product_id: String,
    val purchase_token: String,
    val idempotency_key: String,
    val age_ack: Boolean,
    val pay_with: String = "page",
)

@Serializable
data class PurchaseOrder(
    val order_id: String,
    val product_id: String,
    val product_name: String,
    val amount_jpy: Long,
    val status: String,
    val pay_type: String? = null,
    val link_url: String? = null,
    val expires_at: String? = null,
    val pay_info: JsonObject? = null,
    val pay_due_at: String? = null,
)

@Serializable
data class AgeAttestation(val birth_date: String)

class PurchaseApi(private val api: StoreApi) {
    fun precheck(product: String, ageAck: Boolean): PurchasePrecheck =
        api.get("/v1/purchase/precheck", mapOf(
            "product_id" to product, "age_ack" to ageAck.toString(),
        ))

    fun email(product: String, price: Long) {
        require(price in 1..9_999_999)
        api.call(
            "/v1/purchase/email-code",
            body = api.json.encodeToString(PurchaseEmailRequest(product, price)),
            retryTransient = false,
        )
    }

    fun confirm(input: PurchaseConfirmRequest): PurchaseToken {
        require(input.expected_price_jpy in 1..9_999_999)
        return api.json.decodeFromString(api.call(
            "/v1/purchase/confirm",
            body = api.json.encodeToString(input),
            retryTransient = false,
        ))
    }

    fun create(input: PurchaseOrderRequest): PurchaseOrder =
        api.json.decodeFromString(api.call(
            "/v1/orders",
            body = api.json.encodeToString(input),
            retryTransient = false,
        ))

    fun order(id: String): PurchaseOrder {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        return api.json.decodeFromString(api.call("/v1/orders/$id", retryTransient = false))
    }

    fun attest(birth: String) {
        api.call("/v1/me/age-attest", body = api.json.encodeToString(AgeAttestation(birth)))
    }

    fun history(): Page<PurchaseOrder> = api.get("/v1/me/orders")
}
