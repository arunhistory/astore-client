package com.arunhistory.store.admin

import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import javax.security.auth.x500.X500Principal

// PKCS#10の固定構造。署名はKeystore内の鍵に委ね、秘密鍵を取り出さない。
internal object Csr {
    private fun length(n: Int): ByteArray {
        require(n >= 0)
        if (n < 128) return byteArrayOf(n.toByte())
        var remaining = n
        val bytes = mutableListOf<Byte>()
        while (remaining > 0) {
            bytes.add(0, remaining.toByte())
            remaining = remaining ushr 8
        }
        return byteArrayOf((128 or bytes.size).toByte()) + bytes.toByteArray()
    }

    private fun der(
        tag: Int,
        body: ByteArray,
    ): ByteArray = byteArrayOf(tag.toByte()) + length(body.size) + body

    fun create(
        publicKey: PublicKey,
        privateKey: PrivateKey,
    ): String {
        require(publicKey.algorithm == "EC" && privateKey.algorithm == "EC")
        val subject = X500Principal("CN=A Store Admin Device").encoded
        val info =
            der(
                0x30,
                byteArrayOf(2, 1, 0) + subject + publicKey.encoded + byteArrayOf(0xa0.toByte(), 0),
            )
        val signature =
            Signature.getInstance("SHA256withECDSA").run {
                initSign(privateKey)
                update(info)
                sign()
            }
        // ecdsa-with-SHA256 = 1.2.840.10045.4.3.2（パラメータなし）。
        val algorithm =
            byteArrayOf(
                0x30, 0x0a, 0x06, 0x08, 0x2a, 0x86.toByte(), 0x48,
                0xce.toByte(), 0x3d, 0x04, 0x03, 0x02,
            )
        val body = der(0x30, info + algorithm + der(3, byteArrayOf(0) + signature))
        val encoded = Base64.getMimeEncoder(64, byteArrayOf(10)).encodeToString(body)
        return "-----BEGIN CERTIFICATE REQUEST-----\n$encoded\n-----END CERTIFICATE REQUEST-----\n"
    }
}
