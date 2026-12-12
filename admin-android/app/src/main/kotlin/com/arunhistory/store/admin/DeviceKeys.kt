package com.arunhistory.store.admin

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import javax.security.auth.x500.X500Principal

internal data class Credentials(val key: PrivateKey, val certificate: X509Certificate)

internal class DeviceKeys(context: Context) {
    private val alias = "astore-admin-device-v1"
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val certificateFile = AtomicFile(context.noBackupFilesDir.resolve("device.pem"))

    @Synchronized
    fun keyPair(): KeyPair {
        if (!store.containsAlias(alias)) {
            check(!certificateFile.baseFile.exists()) { "登録済みの鍵がありません" }
            KeyPairGenerator.getInstance("EC", "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        // TLS のクライアント認証では Android が「ハッシュ済みの値」に署名させる（NONEwithECDSA）。
                        // DIGEST_NONE が無いと、ハンドシェイクの途中で署名に失敗して接続が切れる。
                        .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
                        .setCertificateSubject(X500Principal("CN=A Store Admin Device"))
                        .setUserAuthenticationRequired(true)
                        .setUserAuthenticationParameters(
                            300,
                            KeyProperties.AUTH_BIOMETRIC_STRONG or
                                KeyProperties.AUTH_DEVICE_CREDENTIAL,
                        )
                        .build(),
                )
            }.generateKeyPair()
        }
        val key = store.getKey(alias, null) as PrivateKey
        val publicKey = store.getCertificate(alias).publicKey
        return KeyPair(publicKey, key)
    }

    @Synchronized
    fun certificate(): X509Certificate? {
        if (!certificateFile.baseFile.exists() &&
            !certificateFile.baseFile.resolveSibling("device.pem.bak").exists()
        ) {
            return null
        }
        val cert =
            certificateFile.openRead().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
            }
        check(store.containsAlias(alias)) { "端末鍵が失われています" }
        check(cert.publicKey.encoded.contentEquals(store.getCertificate(alias).publicKey.encoded))
        return cert
    }

    @Synchronized
    fun credentials(): Credentials {
        val cert = checkNotNull(certificate()) { "端末を登録してください" }
        cert.checkValidity()
        return Credentials(store.getKey(alias, null) as PrivateKey, cert)
    }

    @Synchronized
    fun csr(): String {
        val pair = keyPair()
        return Csr.create(pair.public, pair.private)
    }

    @Synchronized
    fun save(
        pem: String,
        expiry: Instant,
    ) {
        check(pem.length <= 16384)
        val cert =
            CertificateFactory.getInstance("X.509")
                .generateCertificate(pem.byteInputStream()) as X509Certificate
        cert.checkValidity()
        check(cert.basicConstraints == -1)
        check(cert.extendedKeyUsage?.contains("1.3.6.1.5.5.7.3.2") == true)
        check(cert.subjectX500Principal != cert.issuerX500Principal)
        check(cert.notAfter.toInstant() == expiry)
        check(store.containsAlias(alias))
        check(cert.publicKey.encoded.contentEquals(store.getCertificate(alias).publicKey.encoded))
        val old = certificate()
        check(old == null || cert.notAfter.after(old.notAfter)) { "証明書の期限が不正です" }
        val out = certificateFile.startWrite()
        try {
            out.write(pem.toByteArray(Charsets.US_ASCII))
            certificateFile.finishWrite(out)
        } catch (e: Exception) {
            certificateFile.failWrite(out)
            throw e
        }
    }
}
