package com.arunhistory.store.admin

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

// 15 §3.2：運営者の署名の鍵（Android Keystore、P-256、使うたびに本人確認、1 台に 1 本）。
internal class SignoffKeys(context: android.content.Context) {
    private val alias = "penace-signoff-v1"
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val prefs = context.getSharedPreferences("signoff", android.content.Context.MODE_PRIVATE)

    fun exists() = store.containsAlias(alias)

    fun spki(): ByteArray = store.getCertificate(alias).publicKey.encoded

    fun keyId(): String = SignoffStatement.keyId(spki())

    fun chain(): List<ByteArray> = store.getCertificateChain(alias).orEmpty().map { it.encoded }

    /** 「StrongBox」か「TEE」か（作ったときに覚える）。 */
    fun strongBox(): Boolean = prefs.getBoolean("strongbox", false)

    private fun spec(
        challenge: ByteArray,
        strong: Boolean,
    ) = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
        .setDigests(KeyProperties.DIGEST_SHA256)
        .setUserAuthenticationRequired(true)
        .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
        .setInvalidatedByBiometricEnrollment(false)
        .setAttestationChallenge(challenge)
        .setIsStrongBoxBacked(strong)
        .build()

    /** 鍵を作る（StrongBox が無ければ TEE で作り直す）。作り直しのときは前の鍵を消す。 */
    fun create(challenge: ByteArray) {
        require(challenge.size == 32)
        if (exists()) store.deleteEntry(alias)
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        try {
            generator.initialize(spec(challenge, true))
            generator.generateKeyPair()
            prefs.edit().putBoolean("strongbox", true).apply()
        } catch (_: StrongBoxUnavailableException) {
            generator.initialize(spec(challenge, false))
            generator.generateKeyPair()
            prefs.edit().putBoolean("strongbox", false).apply()
        }
    }

    fun delete() {
        if (exists()) store.deleteEntry(alias)
    }

    /** 本人確認（指紋・顔・画面ロック）をして文に署名する。取り消しは null。 */
    fun sign(
        activity: Activity,
        title: String,
        description: String,
        message: ByteArray,
        done: (ByteArray?) -> Unit,
    ) {
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(store.getKey(alias, null) as PrivateKey)
        val prompt =
            BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setDescription(description)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
        prompt.authenticate(
            BiometricPrompt.CryptoObject(signature),
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val signed =
                        runCatching {
                            val s = checkNotNull(result.cryptoObject?.signature)
                            s.update(message)
                            s.sign()
                        }.getOrNull()
                    done(signed)
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence,
                ) = done(null)
            },
        )
    }
}
