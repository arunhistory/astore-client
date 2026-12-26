package com.arunhistory.penace.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** L08 の設定（秘密ではないので平文の JSON）。 */
@Serializable
data class LauncherSettings(
    val theme: String = "system",
    val appsDir: String? = null,
    val startWithWindows: Boolean = true,
    val openOnStart: String = "home",
    val notifications: Boolean = true,
    val crashReports: Boolean = false,
    val language: String = "ja",
    val remoteTarget: String? = null,
)

@Serializable
private data class StoredToken(val token: String, val rotatedAt: Long)

/**
 * 20 §3.5：session.dat（ログインの券）と device_key.dat（14 の端末の鍵）は DPAPI で暗号化して置く。
 * ランチャーはログアウトしない（22 の決定）。券は使っている限り更新し続ける。
 */
class Vault(private val kit: PlatformKit) : Session {
    private val json = Json { ignoreUnknownKeys = true }
    private val dir get() = kit.launcherDir
    private val lock = Any()

    @Volatile private var cached: StoredToken? = load()

    @Volatile var settings: LauncherSettings = loadSettings()
        private set

    private fun read(name: String): ByteArray? =
        File(dir, name).takeIf { it.isFile }?.let { runCatching { kit.secrets.unprotect(it.readBytes()) }.getOrNull() }

    private fun write(
        name: String,
        bytes: ByteArray,
    ) = AtomicFile.write(File(dir, name), kit.secrets.protect(bytes))

    private fun load(): StoredToken? =
        read("session.dat")?.let {
            runCatching { json.decodeFromString<StoredToken>(it.toString(Charsets.UTF_8)) }.getOrNull()
        }

    private fun loadSettings(): LauncherSettings =
        File(dir, "settings.json").takeIf { it.isFile }?.let { runCatching { json.decodeFromString<LauncherSettings>(it.readText()) }.getOrNull() }
            ?: LauncherSettings()

    fun update(change: (LauncherSettings) -> LauncherSettings) =
        synchronized(lock) {
            settings = change(settings)
            AtomicFile.write(File(dir, "settings.json"), json.encodeToString(settings).toByteArray())
        }

    override fun token(): String? = cached?.token

    override fun identity(): String? = cached?.token?.let(::fingerprint)

    fun rotatedAt(): Long = cached?.rotatedAt ?: 0L

    fun saveToken(
        value: String,
        at: Long,
    ) = synchronized(lock) {
        require(value.isNotBlank())
        val next = StoredToken(value, at)
        write("session.dat", json.encodeToString(next).toByteArray())
        cached = next
    }

    fun replaceToken(
        expected: String,
        value: String,
        at: Long,
    ): Boolean =
        synchronized(lock) {
            if (cached?.token != expected) return false
            saveToken(value, at)
            true
        }

    override fun invalidate(expected: String?) =
        synchronized(lock) {
            if (expected != null && cached?.token != expected) return
            File(dir, "session.dat").delete()
            cached = null
        }

    override fun afterRotation() {
        cached = load()
    }

    /** 端末の鍵（32 バイトの乱数の base64url）。最初の 1 回だけ作る。 */
    fun deviceKey(): String =
        synchronized(lock) {
            read("device_key.dat")?.toString(Charsets.UTF_8)?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{43}")) }
                ?: Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))
                    .also { write("device_key.dat", it.toByteArray()) }
        }

    companion object {
        fun fingerprint(token: String): String =
            MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
