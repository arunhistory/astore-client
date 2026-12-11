package com.arunhistory.store.admin

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Locale

internal object ServerIdentity {
    // 管理ホストの完全一致を要求。CNへのフォールバックをしない。
    fun matchesHost(host: String, dnsNames: Collection<String>): Boolean =
        dnsNames.any { it.lowercase(Locale.ROOT) == host.lowercase(Locale.ROOT) }

    // 標準TLS検証が成功したチェーンに対する追加確認。
    fun verify(host: String, chain: List<X509Certificate>, pins: Set<String>): Boolean {
        val leaf = chain.firstOrNull() ?: return false
        if (leaf.subjectX500Principal == leaf.issuerX500Principal) return false
        val names = leaf.subjectAlternativeNames.orEmpty().mapNotNull {
            if (it.size >= 2 && it[0] == 2) it[1] as? String else null
        }
        if (!matchesHost(host, names)) return false
        return chain.drop(1).any {
            val hash = MessageDigest.getInstance("SHA-256").digest(it.publicKey.encoded)
            it.basicConstraints >= 0 && Base64.getEncoder().encodeToString(hash) in pins
        }
    }
}
