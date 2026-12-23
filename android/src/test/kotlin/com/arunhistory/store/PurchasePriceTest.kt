package com.arunhistory.store

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchasePriceTest {
    @Test
    fun priceIsRequiredForEveryConfirmationMethod() {
        for (method in listOf("password", "email", "device_key")) {
            val json = Json.encodeToString(PurchaseConfirmRequest("product", 1200, method))
            assertTrue(json.contains("\"expected_price_jpy\":1200"))
        }
        assertTrue(
            Json.encodeToString(PurchaseEmailRequest("product", 1200))
                .contains("\"expected_price_jpy\":1200"),
        )
    }

    @Test
    fun pageMethodIsPresentWithDefaultSerializer() {
        val standard = PurchaseOrderRequest("product", "fixture", "order", false)
        val approval = standard.copy(purchase_token = "")
        for (input in listOf(standard, approval)) {
            assertTrue(Json.encodeToString(input).contains("\"pay_with\":\"page\""))
        }
    }

    @Test
    fun changedPriceRequiresNewConfirmation() {
        val state = PurchaseConfirmationState(1200).changed(1300)
        assertEquals(1300L, state.price)
        assertEquals(1, state.revision)
    }

    @Test
    fun onlyFincodePaymentPageIsAccepted() {
        assertTrue(validPaymentPage("https://secure.fincode.jp/payment"))
        assertTrue(validPaymentPage("https://secure.test.fincode.jp/payment"))
        assertFalse(validPaymentPage("https://secure.fincode.jp.evil.test/payment"))
        assertFalse(validPaymentPage("https://secure.fincode.jp@evil.test/payment"))
        assertFalse(validPaymentPage("http://secure.fincode.jp/payment"))
    }
}
