package com.arunhistory.store.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class SignoffStatementTest {
    @Suppress("UNCHECKED_CAST")
    private val vectors = MiniJson(javaClass.classLoader!!.getResource("penace-services-v1.json")!!.readText()).read() as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.obj(k: String) = this[k] as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.list(k: String) = this[k] as List<Map<String, Any?>>

    private fun Map<String, Any?>.str(k: String) = this[k] as String

    // 15 §2.1：vectors の release を読んで表の値が合う。
    @Test
    fun parseRelease() {
        val release = vectors.obj("release")
        val parsed = SignoffStatement.parse(release.str("statement"))
        assertEquals("kingdom30", parsed.app)
        assertEquals("jp.arun.kingdom30", parsed.pkg)
        assertEquals(16L, parsed.versionCode)
        assertEquals("50.0 MB", SignoffStatement.megabytes(parsed.files.single().size))
        assertEquals("fde9a3cd085bca33", parsed.files.single().signer!!.take(16))
        val windows = SignoffStatement.parse(vectors.obj("release_windows").str("statement"))
        assertEquals(null, windows.pkg)
        assertEquals(null, windows.files.single().signer)
    }

    // 15 §2.3：読み方のエラー（vectors の release_syntax_errors 全件）。
    @Test
    fun syntaxErrors() {
        val list = vectors.list("release_syntax_errors")
        assertTrue(list.size >= 5)
        for (item in list) {
            val code =
                try {
                    SignoffStatement.parse(item.str("statement"))
                    "ok"
                } catch (e: StatementError) {
                    e.code
                }
            assertEquals(item.str("name"), item.str("error"), code)
        }
    }

    // 15 §3.1：key_id は SPKI の SHA-256 の先頭 8 バイト（K1・K2）。
    @Test
    fun keyIds() {
        for (k in vectors.list("keys")) {
            assertEquals(k.str("key_id"), SignoffStatement.keyId(Base64.getUrlDecoder().decode(k.str("spki_b64url"))))
        }
        assertEquals("243f 8afd 5b18 d987", SignoffStatement.spaced("243f8afd5b18d987"))
    }

    // 15 §2.2：管理アプリの署名の形（SHA256withECDSA・DER）でサーバーと同じに確かめられる。
    @Test
    fun releaseSignatureVerifies() {
        val k1 = vectors.list("keys")[0]
        val release = vectors.obj("release")
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getUrlDecoder().decode(k1.str("spki_b64url"))))
        val ok =
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(release.str("statement").toByteArray(Charsets.UTF_8))
                verify(Base64.getUrlDecoder().decode(release.str("signature_b64url")))
            }
        assertTrue(ok)
    }

    // 15 §3.3：鍵の一覧の文（key_id の辞書順）と、自分の鍵を外す・0 本・変更なしは送れない。
    @Test
    fun keysetStatement() {
        val text = SignoffStatement.keyset(2, mapOf("5f9b65258e66c20f" to "B", "243f8afd5b18d987" to "A"), 1797000200, "243f8afd5b18d987")
        assertEquals(
            "PENACE-KEYSET-V1\nseq=2\nkey=243f8afd5b18d987:A\nkey=5f9b65258e66c20f:B\nissued_at=1797000200\nsigner=243f8afd5b18d987\n",
            text,
        )
        val current = setOf("243f8afd5b18d987")
        assertTrue(SignoffStatement.canUpdateKeyset(setOf("243f8afd5b18d987", "5f9b65258e66c20f"), "243f8afd5b18d987", current))
        assertFalse(SignoffStatement.canUpdateKeyset(setOf("5f9b65258e66c20f"), "243f8afd5b18d987", current))
        assertFalse(SignoffStatement.canUpdateKeyset(emptySet(), "243f8afd5b18d987", current))
        assertFalse(SignoffStatement.canUpdateKeyset(current, "243f8afd5b18d987", current))
    }
}
