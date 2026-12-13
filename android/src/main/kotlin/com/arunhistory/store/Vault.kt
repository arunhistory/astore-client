package com.arunhistory.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.storeData by preferencesDataStore("store_settings")

class Vault(private val context: Context) : NativeSession {
    private val tokenKey = stringPreferencesKey("session")
    private val rotatedKey = stringPreferencesKey("token_rotated_at")
    private val deviceKey = stringPreferencesKey("device_key")
    private val ownerKey = stringPreferencesKey("session_owner")
    private val rotationGuard = Any()
    val invalidations = MutableStateFlow(0L)
    private val loginKey = stringPreferencesKey("login")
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

    override fun saveToken(
        value: String,
        at: Long,
    ) = rotating {
        runBlocking {
            context.storeData.edit {
                it[tokenKey] = seal(value)
                it[rotatedKey] = seal(at.toString())
                it[ownerKey] = seal(AuthPolicy.fingerprint(value))
                it.remove(loginKey)
            }
            Unit
        }
    }

    fun saveToken(value: String) = saveToken(value, System.currentTimeMillis())

    override fun snapshot(): SessionSnapshot =
        runBlocking {
            val prefs = context.storeData.data.first()
            val token = open(prefs[tokenKey])
            val owner = token?.let { open(prefs[ownerKey]) ?: AuthPolicy.fingerprint(it) }
            SessionSnapshot(token, owner)
        }

    override fun identity(): String? = snapshot().identity

    override fun rotatedAt(): Long =
        runBlocking {
            open(context.storeData.data.first()[rotatedKey])?.toLongOrNull() ?: 0L
        }

    override fun replaceToken(
        expected: String,
        value: String,
        at: Long,
    ): Boolean =
        runBlocking {
            var replaced = false
            context.storeData.edit {
                if (open(it[tokenKey]) == expected) {
                    val owner = open(it[ownerKey]) ?: AuthPolicy.fingerprint(expected)
                    it[ownerKey] = seal(owner)
                    it[tokenKey] = seal(value)
                    it[rotatedKey] = seal(at.toString())
                    replaced = true
                }
            }
            replaced
        }

    override fun <T> rotating(action: () -> T): T = synchronized(rotationGuard) { action() }

    override fun afterRotation(): String? = rotating { token() }

    override fun invalidate(expected: String?) =
        rotating {
            if (expected == null) return@rotating
            var removed = false
            runBlocking {
                context.storeData.edit {
                    if (open(it[tokenKey]) == expected) {
                        it.remove(tokenKey)
                        it.remove(rotatedKey)
                        it.remove(ownerKey)
                        removed = true
                    }
                }
            }
            if (removed) invalidations.value += 1
            Unit
        }

    override fun deviceKey(): String =
        runBlocking {
            var result = ""
            context.storeData.edit {
                val stored = it[deviceKey]
                result = AuthPolicy.deviceKey(stored?.let { value -> checkNotNull(open(value)) })
                if (stored == null) it[deviceKey] = seal(result)
            }
            result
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
