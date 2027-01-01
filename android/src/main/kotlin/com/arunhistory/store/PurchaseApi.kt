package com.arunhistory.store

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject

@Serializable
data class PurchaseSettings(
    val enabled: Boolean = false,
    val consumable_enabled: Boolean = false,
    val subscription_enabled: Boolean = false,
    val methods: List<String> = emptyList(),
    val konbini_term_days: Int = 3,
    val transfer_term_days: Int = 3,
)

@Serializable
data class PurchasePrecheck(
    val price_jpy: Long,
    // サブスクだけ（29 §3.1）
    val period: String? = null,
    val trial_days: Int = 0,
    val first_charge_on: String? = null,
    val next_charge_on: String? = null,
)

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
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val pay_with: String = "page",
    val card_id: String? = null,
    val adult_attest: Boolean = false,
)

@Serializable
data class PurchaseChallenge(val challenge_id: String, val challenge: String)

@Serializable
data class PurchaseKeyRequest(val device_id: String, val public_key: String, val alg: String = "ES256")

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

class PurchaseApi(internal val api: StoreApi) {
    private val identity = api.session.identity()

    private fun call(
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
    ) = api.call(
        path,
        query = query,
        body = body,
        expectedIdentity = requireNotNull(identity),
        retryTransient = false,
    )

    fun precheck(
        product: String,
        ageAck: Boolean,
        adultAttest: Boolean = false,
    ): PurchasePrecheck {
        val query =
            mapOf("product_id" to product, "age_ack" to ageAck.toString()) +
                if (adultAttest) mapOf("adult_attest" to "true") else emptyMap()
        return api.json.decodeFromString(call("/v1/purchase/precheck", query))
    }

    fun email(
        product: String,
        price: Long,
    ) {
        require(price in 1..9_999_999)
        call(
            "/v1/purchase/email-code",
            body = api.json.encodeToString(PurchaseEmailRequest(product, price)),
        )
    }

    fun confirm(input: PurchaseConfirmRequest): PurchaseToken {
        require(input.expected_price_jpy in 1..9_999_999)
        val raw = call("/v1/purchase/confirm", body = api.json.encodeToString(input))
        return api.json.decodeFromString(raw)
    }

    fun create(input: PurchaseOrderRequest): PurchaseOrder {
        val raw = call("/v1/orders", body = api.json.encodeToString(input))
        return api.json.decodeFromString(raw)
    }

    fun order(id: String): PurchaseOrder {
        require(id.matches(Regex("[0-9a-f-]{36}")))
        return api.json.decodeFromString(call("/v1/orders/$id"))
    }

    fun attest(birth: String) {
        call("/v1/me/age-attest", body = api.json.encodeToString(AgeAttestation(birth)))
    }

    fun history(): Page<PurchaseOrder> = api.json.decodeFromString(call("/v1/me/orders"))

    internal fun get(
        path: String,
        query: Map<String, String> = emptyMap(),
    ) = call(path, query)

    internal fun post(
        path: String,
        body: String,
    ) = call(path, body = body)

    internal fun delete(path: String) {
        api.call(path, method = "DELETE", expectedIdentity = requireNotNull(identity), retryTransient = false, allowAnySuccess = true)
    }

    internal fun bytes(path: String) = api.bytes(path, requireNotNull(identity))

    internal inline fun <reified T> decode(raw: String): T = api.json.decodeFromString(raw)

    fun challenge(product: String): PurchaseChallenge =
        decode(post("/v1/purchase/challenge", api.json.encodeToString(mapOf("product_id" to product))))

    fun currentDevice(): String? = api.accountDevices().firstOrNull { it.current }?.id

    fun saveKey(input: PurchaseKeyRequest) {
        post("/v1/me/purchase-keys", api.json.encodeToString(input))
    }

    fun forgetKey(device: String) {
        require(device.matches(Regex("[0-9a-fA-F-]{36}")))
        delete("/v1/me/purchase-keys/$device")
    }
}
