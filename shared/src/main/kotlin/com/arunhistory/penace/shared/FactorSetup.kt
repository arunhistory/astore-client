package com.arunhistory.penace.shared

import java.net.URI

object FactorSetup {
    fun matches(uri: String, secret: String): Boolean {
        if (!secret.matches(Regex("[A-Z2-7]{32}"))) return false
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return false
        if (parsed.scheme != "otpauth" || parsed.rawAuthority != "totp" ||
            !parsed.rawPath.orEmpty().startsWith("/PenACE.oc:") || parsed.rawFragment != null
        ) {
            return false
        }
        val fields = parsed.rawQuery?.split('&') ?: return false
        return fields.size == 5 &&
            fields.toSet() ==
            setOf("secret=$secret", "issuer=PenACE.oc", "digits=6", "period=30", "algorithm=SHA1")
    }

    fun formatted(value: String): String {
        require(value.matches(Regex("[0-9]{4}-?[0-9]{4}")))
        return value.take(4) + "-" + value.takeLast(4)
    }
}
