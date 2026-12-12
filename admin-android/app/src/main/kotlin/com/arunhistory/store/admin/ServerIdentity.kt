package com.arunhistory.store.admin

import java.security.cert.X509Certificate
import java.util.Locale

internal object ServerIdentity {
    // 管理ホストの完全一致を要求。CNへのフォールバックをしない。
    fun matchesHost(
        host: String,
        dnsNames: Collection<String>,
    ): Boolean = dnsNames.any { it.lowercase(Locale.ROOT) == host.lowercase(Locale.ROOT) }

    // 標準TLSで信頼性を検証した後に、管理ホストの名前を確認する。
    fun verify(
        host: String,
        chain: List<X509Certificate>,
    ): Boolean {
        val leaf = chain.firstOrNull() ?: return false
        val names =
            leaf.subjectAlternativeNames.orEmpty().mapNotNull {
                if (it.size >= 2 && it[0] == 2) it[1] as? String else null
            }
        return matchesHost(host, names)
    }
}
