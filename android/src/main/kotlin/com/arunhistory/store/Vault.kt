package com.arunhistory.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.storeData by preferencesDataStore("store_settings")

class Vault(private val context: Context) : Session {
    private val tokenKey = stringPreferencesKey("session")
    private val loginKey = stringPreferencesKey("login")
    private val installKey = stringPreferencesKey("install_id")
    private val alias = "astore-token"
    private val lock = Any()

    private fun key(): SecretKey =
        synchronized(lock) {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(alias, null) as? SecretKey) ?: KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                    init(
                        KeyGenParameterSpec.Builder(
                            alias,
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                            .setKeySize(256)
                            .build(),
                    )
                    generateKey()
                }
        }

    private fun seal(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.getEncoder().encodeToString(
            cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)),
        )
    }

    private fun open(value: String?): String? =
        value?.let {
            runCatching {
                val data = Base64.getDecoder().decode(it)
                require(data.size > 12)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
                String(cipher.doFinal(data.copyOfRange(12, data.size)), Charsets.UTF_8)
            }.getOrNull()
        }

    override fun token(): String? =
        runBlocking {
            open(context.storeData.data.first()[tokenKey])
        }

    fun saveToken(value: String) =
        runBlocking {
            context.storeData.edit { it[tokenKey] = seal(value) }
            Unit
        }

    override fun invalidate(expected: String?) {
        runBlocking {
            context.storeData.edit {
                if (open(it[tokenKey]) == expected) it.remove(tokenKey)
            }
        }
    }

    fun begin(): LoginAttempt =
        runBlocking {
            val attempt = Pkce.start()
            context.storeData.edit { it[loginKey] = seal(attempt.state + ":" + attempt.verifier) }
            attempt
        }

    fun consume(url: String): Pair<Callback, LoginAttempt?> =
        runBlocking {
            var result: Pair<Callback, LoginAttempt?> = Callback.Invalid to null
            context.storeData.edit {
                val value = open(it[loginKey])?.split(':') ?: return@edit
                if (value.size != 2) return@edit
                val attempt = LoginAttempt(value[0], value[1])
                val callback = Pkce.callback(url, attempt)
                if (callback != Callback.Invalid) {
                    it.remove(loginKey)
                    result = callback to attempt
                }
            }
            result
        }

    fun installId(): String =
        runBlocking {
            var id = ""
            context.storeData.edit {
                id = it[installKey] ?: UUID.randomUUID().toString()
                it[installKey] = id
            }
            id
        }

    fun setting(
        name: String,
        fallback: Boolean,
    ): Boolean =
        runBlocking {
            context.storeData.data.first()[stringPreferencesKey(name)]?.toBooleanStrictOrNull()
                ?: fallback
        }

    fun set(
        name: String,
        value: Boolean,
    ) = runBlocking {
        context.storeData.edit { it[stringPreferencesKey(name)] = value.toString() }
        Unit
    }
}
