package com.arunhistory.penace.shared

import org.junit.Assert.*
import org.junit.Test

class PurchasePolicyTest {
    @Test fun idempotency() {
        val attempt = PurchaseAttempt()
        val initial = attempt.idempotencyKey
        repeat(3) { assertEquals(initial, attempt.idempotencyKey) }
        assertNotEquals(initial, PurchaseAttempt().idempotencyKey)
    }

    @Test fun returnUrl() {
        assertTrue(PurchasePolicy.isReturnUrl("https://penaceoc.com/pay/return/order?r=ok"))
        assertFalse(PurchasePolicy.isReturnUrl("https://penaceoc.com/pay/3ds/order"))
        assertFalse(PurchasePolicy.isReturnUrl("https://penaceoc.com.example/pay/return/order"))
        assertFalse(PurchasePolicy.isReturnUrl("https://penaceoc.com@evil.example/pay/return/order"))
        assertFalse(PurchasePolicy.isReturnUrl("https://penaceoc.com/pay/return/../3ds/order"))
        assertFalse(PurchasePolicy.isReturnUrl("http://penaceoc.com/pay/return/order"))
    }

    @Test fun confirmation() {
        assertEquals("penace-purchase\nchallenge\nproduct\n1200",
            PurchasePolicy.confirmationMessage("challenge", "product", 1200).toString(Charsets.UTF_8))
    }
}
