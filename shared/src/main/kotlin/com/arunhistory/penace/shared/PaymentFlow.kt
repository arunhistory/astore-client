package com.arunhistory.penace.shared

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

// 24 §3〜§6：ストアアプリとランチャーで同じに動く課金の決まり。

/** 購入の条件のコード（24 §3.1）ごとに出す画面。 */
enum class PurchaseStep {
    SUSPENDED,
    NOT_AVAILABLE,
    OWNED,
    AGE_BLOCKED,
    AGE_ACK,
    ADULT_ATTEST,
    TWO_FACTOR,
    SECRET_QUESTION,
    AGE_ATTEST,
    BILLING,
    FAMILY_APPROVAL,
    MONTHLY_LIMIT,
    RETRY,
}

object PaymentFlow {
    fun step(code: String): PurchaseStep =
        when (code) {
            "account_suspended" -> PurchaseStep.SUSPENDED
            "not_found", "platform_mismatch" -> PurchaseStep.NOT_AVAILABLE
            "already_owned" -> PurchaseStep.OWNED
            "age_restricted" -> PurchaseStep.AGE_BLOCKED
            "age_ack_required" -> PurchaseStep.AGE_ACK
            "adult_attest_required" -> PurchaseStep.ADULT_ATTEST
            "two_factor_required" -> PurchaseStep.TWO_FACTOR
            "secret_question_required" -> PurchaseStep.SECRET_QUESTION
            "age_attest_required" -> PurchaseStep.AGE_ATTEST
            "billing_required" -> PurchaseStep.BILLING
            "approval_required" -> PurchaseStep.FAMILY_APPROVAL
            "monthly_limit" -> PurchaseStep.MONTHLY_LIMIT
            else -> PurchaseStep.RETRY
        }

    /** 価格の表示「¥1,200（税込）」。 */
    fun priceLabel(price: Long): String {
        require(price in 1..9_999_999)
        return "¥" + PurchasePolicy.formattedAmount(price.toInt()) + Words.text("price.tax_included")
    }
}

/** 注文の状態の聞き方（24 §4.2）：2 秒ごと、決まったら止める、シートを閉じて 60 秒で「処理しています」。 */
class OrderPolling(
    private val intervalMs: Long = 2_000,
    private val graceMs: Long = 60_000,
) {
    enum class Next { WAIT, DONE, SLOW }

    private var closedAt: Long? = null

    fun sheetClosed(now: Long) {
        if (closedAt == null) closedAt = now
    }

    fun next(
        status: String?,
        now: Long,
    ): Next =
        when {
            status != null && status != "pending" -> Next.DONE
            closedAt?.let { now - it >= graceMs } == true -> Next.SLOW
            else -> Next.WAIT
        }

    fun delayMs() = intervalMs
}

/** アプリ内課金の spend（24 §6.3）。つなぎ直しでも request_id を作り直さない。 */
class SpendRequest(
    val currency: String,
    val amount: Long,
    val requestId: String = UUID.randomUUID().toString(),
) {
    init {
        require(currency.matches(Regex("[a-z0-9_]{1,32}")) && amount in 1..9_000_000_000_000_000_000)
    }
}

class ReceiptException(val code: String) : Exception(code)

/** 受け取りの証明（JWS、EdDSA。15 §6.4 と同じ形）を確かめ、中身の JSON を返す。 */
object ReceiptJws {
    private val url = Base64.getUrlDecoder()
    private val spkiPrefix = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00)

    private fun decode(value: String): ByteArray =
        try {
            if (value.contains('=')) throw ReceiptException("bad_encoding")
            url.decode(value)
        } catch (_: IllegalArgumentException) {
            throw ReceiptException("bad_encoding")
        }

    /** keys は kid → 公開鍵（32 バイトの base64url、`/v1/services/keys` の x）。 */
    fun verify(
        token: String,
        keys: Map<String, String>,
    ): String {
        val parts = token.split('.')
        if (parts.size != 3) throw ReceiptException("bad_format")
        val header = decode(parts[0]).toString(Charsets.UTF_8)
        val kid = Regex("^\\{\"alg\":\"EdDSA\",\"typ\":\"JWT\",\"kid\":\"([A-Za-z0-9_-]{1,64})\"\\}$")
            .find(header)?.groupValues?.get(1) ?: throw ReceiptException("bad_header")
        val raw = decode(keys[kid] ?: throw ReceiptException("unknown_key"))
        if (raw.size != 32) throw ReceiptException("bad_key")
        val key = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(spkiPrefix + raw))
        val ok =
            Signature.getInstance("Ed25519").run {
                initVerify(key)
                update((parts[0] + "." + parts[1]).toByteArray(Charsets.US_ASCII))
                verify(decode(parts[2]))
            }
        if (!ok) throw ReceiptException("bad_signature")
        return decode(parts[1]).toString(Charsets.UTF_8)
    }
}
