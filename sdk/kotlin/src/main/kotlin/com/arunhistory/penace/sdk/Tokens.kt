package com.arunhistory.penace.sdk

import android.os.Build
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** 券（JWS）の確かめ（15 §8.1）。 */
object PenaceTokens {
    private val url = Base64.getUrlDecoder()
    private val header = Regex("^\\{\"alg\":\"EdDSA\",\"typ\":\"JWT\",\"kid\":\"([A-Za-z0-9_-]{1,64})\"\\}$")
    private val spki = byteArrayOf(0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00)

    class Checked(val claims: JsonObject) {
        fun text(name: String) = claims[name]?.jsonPrimitive?.content.orEmpty()

        fun number(name: String) = claims[name]?.jsonPrimitive?.longOrNull ?: 0
    }

    class Rejected(val reason: String) : Exception(reason)

    internal var useJca: () -> Boolean = { Build.VERSION.SDK_INT >= 33 }

    private fun bytes(value: String): ByteArray =
        try {
            if ('=' in value) throw Rejected("bad_token")
            url.decode(value)
        } catch (_: IllegalArgumentException) {
            throw Rejected("bad_token")
        }

    private fun signed(
        key: ByteArray,
        input: ByteArray,
        sig: ByteArray,
    ): Boolean =
        if (useJca()) {
            val pub = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(spki + key))
            Signature.getInstance("Ed25519").run {
                initVerify(pub)
                update(input)
                verify(sig)
            }
        } else {
            Ed25519.verify(key, input, sig)
        }

    /**
     * 署名・typ・aud・exp を確かめる。keys は kid → 公開鍵 32 バイトの base64url。
     * 理由：bad_token・unknown_kid・bad_signature・wrong_audience・expired。
     */
    fun verify(
        jws: String,
        keys: Map<String, String>,
        typ: String,
        audience: String,
        nowSec: Long,
        checkSignature: Boolean = true,
        audienceClaim: String = "aud",
    ): Checked {
        val parts = jws.split('.')
        if (parts.size != 3) throw Rejected("bad_token")
        val kid = header.find(String(bytes(parts[0]), Charsets.UTF_8))?.groupValues?.get(1) ?: throw Rejected("bad_token")
        if (checkSignature) {
            val key = bytes(keys[kid] ?: throw Rejected("unknown_kid"))
            if (key.size != 32) throw Rejected("unknown_kid")
            val ok = runCatching { signed(key, (parts[0] + "." + parts[1]).toByteArray(Charsets.US_ASCII), bytes(parts[2])) }.getOrDefault(false)
            if (!ok) throw Rejected("bad_signature")
        }
        val claims =
            runCatching { Json.decodeFromString<JsonObject>(String(bytes(parts[1]), Charsets.UTF_8)) }.getOrNull()
                ?.let(::Checked) ?: throw Rejected("bad_token")
        if (claims.text("typ") != typ) throw Rejected("bad_token")
        if (claims.text(audienceClaim) != audience) throw Rejected("wrong_audience")
        if (claims.number("exp") <= nowSec) throw Rejected("expired")
        return claims
    }

    /** /v1/services/keys の答え → kid の表。 */
    fun keys(raw: String): Map<String, String> {
        val list = Json.decodeFromString<JsonObject>(raw)["keys"]?.jsonArray ?: return emptyMap()
        return list.associate {
            val item = it.jsonObject
            item.getValue("kid").jsonPrimitive.content to item.getValue("x").jsonPrimitive.content
        }
    }
}
