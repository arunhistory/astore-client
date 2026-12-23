package com.arunhistory.penace.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class PaymentFlowTest {
    // 24 §16.2：条件のコードごとに案内の画面が決まる（10 のコード → 画面）。
    @Test fun conditionScreens() {
        val expected =
            mapOf(
                "account_suspended" to PurchaseStep.SUSPENDED,
                "already_owned" to PurchaseStep.OWNED,
                "age_restricted" to PurchaseStep.AGE_BLOCKED,
                "age_ack_required" to PurchaseStep.AGE_ACK,
                "adult_attest_required" to PurchaseStep.ADULT_ATTEST,
                "two_factor_required" to PurchaseStep.TWO_FACTOR,
                "secret_question_required" to PurchaseStep.SECRET_QUESTION,
                "age_attest_required" to PurchaseStep.AGE_ATTEST,
                "billing_required" to PurchaseStep.BILLING,
                "approval_required" to PurchaseStep.FAMILY_APPROVAL,
                "monthly_limit" to PurchaseStep.MONTHLY_LIMIT,
                "platform_mismatch" to PurchaseStep.NOT_AVAILABLE,
                "rate_limited" to PurchaseStep.RETRY,
            )
        expected.forEach { (code, step) -> assertEquals(code, step, PaymentFlow.step(code)) }
    }

    // 24 §16.2：2 秒ごとに聞き、paid で止まる・閉じて 60 秒で「処理しています」。
    @Test fun polling() {
        val poll = OrderPolling()
        assertEquals(2_000, poll.delayMs())
        assertEquals(OrderPolling.Next.WAIT, poll.next("pending", 0))
        assertEquals(OrderPolling.Next.WAIT, poll.next("pending", 120_000))
        poll.sheetClosed(10_000)
        poll.sheetClosed(30_000)
        assertEquals(OrderPolling.Next.WAIT, poll.next("pending", 69_999))
        assertEquals(OrderPolling.Next.SLOW, poll.next("pending", 70_000))
        assertEquals(OrderPolling.Next.DONE, poll.next("paid", 3_000))
        assertEquals(OrderPolling.Next.DONE, poll.next("awaiting_payment", 3_000))
        assertEquals(OrderPolling.Next.WAIT, poll.next(null, 3_000))
    }

    // 24 §16.2：spend の request_id を作り直さない（つなぎ直しで同じ値）。
    @Test fun spendRequestId() {
        val request = SpendRequest("coin", 10)
        val first = request.requestId
        repeat(3) { assertEquals(first, request.requestId) }
        assertNotEquals(first, SpendRequest("coin", 10).requestId)
        assertThrows(IllegalArgumentException::class.java) { SpendRequest("coin", 0) }
    }

    // 24 §16.2：価格の表示 ¥1,200（税込）。
    @Test fun price() {
        assertEquals("¥1,200（税込）", PaymentFlow.priceLabel(1200))
        assertEquals("¥120（税込）", PaymentFlow.priceLabel(120))
        assertThrows(IllegalArgumentException::class.java) { PaymentFlow.priceLabel(0) }
    }

    // 24 §16.2：receipt の JWS の確認。
    @Test fun receipt() {
        val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val raw = pair.public.encoded.takeLast(32).toByteArray()
        val b64 = Base64.getUrlEncoder().withoutPadding()
        val keys = mapOf("k1" to b64.encodeToString(raw))
        fun sign(header: String, claims: String): String {
            val input = b64.encodeToString(header.toByteArray()) + "." + b64.encodeToString(claims.toByteArray())
            val sig = Signature.getInstance("Ed25519").run {
                initSign(pair.private)
                update(input.toByteArray())
                sign()
            }
            return input + "." + b64.encodeToString(sig)
        }
        val claims = """{"sub":"s","app":"kingdom30","sku":"gold","kind":"iap","order_id":"o","iat":1}"""
        val good = sign("""{"alg":"EdDSA","typ":"JWT","kid":"k1"}""", claims)
        assertEquals(claims, ReceiptJws.verify(good, keys))
        val tampered = good.split('.').let { it[0] + "." + b64.encodeToString("{}".toByteArray()) + "." + it[2] }
        assertEquals("bad_signature", assertThrows(ReceiptException::class.java) { ReceiptJws.verify(tampered, keys) }.code)
        assertEquals("unknown_key", assertThrows(ReceiptException::class.java) { ReceiptJws.verify(good, mapOf("k2" to keys["k1"]!!)) }.code)
        val none = sign("""{"alg":"none","typ":"JWT","kid":"k1"}""", claims)
        assertEquals("bad_header", assertThrows(ReceiptException::class.java) { ReceiptJws.verify(none, keys) }.code)
    }
}
