package com.arunhistory.penace.shared

import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

data class TrustKeys(val seq: Long, val keys: Map<String, String>)
data class SignedKeyset(val seq: Long, val statement: String, val signature: String)

object OperatorTrust {
    private fun fail(code: String): Nothing = throw StatementException(code)

    private fun decode(value: String): ByteArray {
        val raw = runCatching { Base64.getUrlDecoder().decode(value) }.getOrElse { fail("bad_value") }
        if (Base64.getUrlEncoder().withoutPadding().encodeToString(raw) != value) fail("bad_value")
        return raw
    }

    fun keyId(spki: String): String =
        MessageDigest.getInstance("SHA-256").digest(decode(spki)).take(8).joinToString("") { "%02x".format(it) }

    private fun publicKey(spki: String): ECPublicKey {
        val key = runCatching {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decode(spki))) as ECPublicKey
        }.getOrElse { fail("bad_value") }
        val expected = AlgorithmParameters.getInstance("EC").apply {
            init(ECGenParameterSpec("secp256r1"))
        }.getParameterSpec(ECParameterSpec::class.java)
        val p = key.params
        if (p.curve != expected.curve || p.generator != expected.generator ||
            p.order != expected.order || p.cofactor != expected.cofactor
        ) fail("bad_value")
        return key
    }

    fun initial(keys: Map<String, String>): TrustKeys {
        if (keys.isEmpty()) fail("no_key")
        keys.forEach { (id, spki) ->
            if (id != keyId(spki)) fail("bad_value")
            publicKey(spki)
        }
        return TrustKeys(0, keys.toMap())
    }

    private fun verify(text: String, signature: String, spki: String) {
        val ok = runCatching {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(publicKey(spki))
                update(text.toByteArray(Charsets.UTF_8))
                verify(decode(signature))
            }
        }.getOrDefault(false)
        if (!ok) fail("bad_signature")
    }

    fun release(text: String, signature: String, keyId: String, current: TrustKeys): ReleaseStatement {
        verify(text, signature, current.keys[keyId] ?: fail("untrusted_key"))
        return ReleaseStatements.parse(text).also {
            if (it.keyId != keyId) fail("bad_value")
        }
    }

    fun apply(current: TrustKeys, signed: SignedKeyset): TrustKeys {
        val text = signed.statement
        if (!text.endsWith("\n") || '\r' in text) fail("bad_newline")
        val lines = text.dropLast(1).split('\n')
        if (lines.any { it.isEmpty() }) fail("bad_newline")
        if (lines.first() != "PENACE-KEYSET-V1") fail("bad_header")
        var i = 1
        fun take(name: String): String {
            val line = lines.getOrNull(i++) ?: fail("bad_order")
            if (!line.startsWith("$name=")) fail("bad_order")
            return line.substringAfter('=')
        }
        fun number(s: String): Long {
            if (!s.matches(Regex("0|[1-9][0-9]*"))) fail("bad_value")
            return s.toLongOrNull() ?: fail("bad_value")
        }
        val seq = number(take("seq"))
        if (seq <= 0 || seq != signed.seq || seq - 1 != current.seq) fail("bad_order")
        val keys = linkedMapOf<String, String>()
        while (lines.getOrNull(i)?.startsWith("key=") == true) {
            val pair = take("key").split(':')
            if (pair.size != 2 || pair[0] != keyId(pair[1])) fail("bad_value")
            if (keys.keys.lastOrNull()?.let { it >= pair[0] } == true) fail("bad_order")
            publicKey(pair[1])
            keys[pair[0]] = pair[1]
        }
        if (keys.isEmpty()) fail("no_key")
        number(take("issued_at"))
        val signer = take("signer")
        if (i != lines.size) fail("bad_order")
        if (!signer.matches(Regex("[0-9a-f]{16}"))) fail("bad_value")
        verify(text, signed.signature, current.keys[signer] ?: fail("untrusted_key"))
        return TrustKeys(seq, keys.toMap())
    }
}
