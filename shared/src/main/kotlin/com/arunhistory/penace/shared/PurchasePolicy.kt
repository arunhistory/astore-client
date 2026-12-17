package com.arunhistory.penace.shared

import java.net.URI
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

object PurchasePolicy {
    fun isReturnUrl(value: String): Boolean {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            return false
        }
        return uri.scheme == "https" && uri.host == "penaceoc.com" &&
            uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            uri.rawPath.startsWith("/pay/return/") && uri.rawPath.length > "/pay/return/".length &&
            uri.normalize().rawPath == uri.rawPath && '%' !in uri.rawPath
    }

    fun confirmationMessage(challenge: String, productId: String, price: Int): ByteArray {
        require(challenge.isNotEmpty() && '\n' !in challenge && '\r' !in challenge)
        require(productId.isNotEmpty() && '\n' !in productId && '\r' !in productId)
        require(price in 1..9_999_999)
        return "penace-purchase\n$challenge\n$productId\n$price".toByteArray(Charsets.UTF_8)
    }

    fun formattedAmount(price: Int): String {
        require(price in 1..9_999_999)
        return NumberFormat.getIntegerInstance(Locale.JAPAN).format(price)
    }
}

class PurchaseAttempt(val idempotencyKey: UUID = UUID.randomUUID())
