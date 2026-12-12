package com.arunhistory.store

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.math.roundToLong

data class LoginAttempt(val state: String, val verifier: String) {
    val challenge: String get() = Pkce.challenge(verifier)
}

sealed interface Callback {
    data class Code(val code: String) : Callback

    data object Cancelled : Callback

    data object Invalid : Callback
}

object Pkce {
    private val random = SecureRandom()
    private val pattern = Regex("[A-Za-z0-9_-]{43}")

    private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun challenge(verifier: String): String = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    fun start(): LoginAttempt =
        LoginAttempt(
            encode(ByteArray(32).also(random::nextBytes)),
            encode(ByteArray(32).also(random::nextBytes)),
        )

    fun callback(
        url: String,
        attempt: LoginAttempt,
    ): Callback {
        val uri = runCatching { URI(url) }.getOrNull() ?: return Callback.Invalid
        if (uri.scheme != "astore" || uri.rawAuthority != "login" ||
            !uri.rawPath.isNullOrEmpty() || uri.rawFragment != null
        ) {
            return Callback.Invalid
        }
        val parts = uri.rawQuery.orEmpty().split('&').map { it.split('=', limit = 2) }
        if (parts.any { it.size != 2 } || parts.map { it[0] }.distinct().size != parts.size) {
            return Callback.Invalid
        }
        val fields = parts.associate { it[0] to it[1] }
        if (!MessageDigest.isEqual(
                attempt.state.toByteArray(),
                fields["state"].orEmpty().toByteArray(),
            )
        ) {
            return Callback.Invalid
        }
        if (fields.keys == setOf("state", "error") && fields["error"] == "cancelled") {
            return Callback.Cancelled
        }
        val code = fields["code"] ?: return Callback.Invalid
        return if (fields.keys == setOf("state", "code") && pattern.matches(code)) {
            Callback.Code(code)
        } else {
            Callback.Invalid
        }
    }
}

enum class AppState { ACQUIRE, INSTALL, UPDATE, OPEN, HALTED, OTHER_SOURCE }

data class Installed(val version: Long, val signer: String)

object StorePolicy {
    fun state(
        owned: Boolean,
        build: Build?,
        installed: Installed?,
    ): AppState {
        if (build?.status != "available") return AppState.HALTED
        val file = build.files.singleOrNull { it.arch == "universal" } ?: return AppState.HALTED
        val signer = file.signer_sha256 ?: return AppState.HALTED
        val version = file.version_code ?: return AppState.HALTED
        if (installed != null && !installed.signer.equals(signer, true)) {
            return AppState.OTHER_SOURCE
        }
        if (!owned) return AppState.ACQUIRE
        if (installed == null) return AppState.INSTALL
        return if (installed.version < version) AppState.UPDATE else AppState.OPEN
    }

    fun retryMillis(
        seconds: Long,
        jitter: Double,
    ): Long =
        (
            seconds.coerceIn(0, Long.MAX_VALUE / 2000) * 1000.0 *
                (1 + jitter.coerceIn(0.0, 1.0) * 0.2)
        ).roundToLong()

    fun mayRetry(retries: Int): Boolean = retries < 5

    fun mayReticket(retries: Int): Boolean = retries < 3

    fun enoughSpace(
        free: Long,
        size: Long,
    ): Boolean = size > 0 && free / 2 >= size

    fun appendResponse(
        existing: Long,
        status: Int,
    ): Boolean = existing > 0 && status == 206

    fun range(existing: Long): String? = if (existing > 0) "bytes=$existing-" else null

    fun updates(states: List<AppState>): Int = states.count { it == AppState.UPDATE }

    fun automatic(
        states: List<AppState>,
        enabled: Boolean,
    ): List<Int> = if (enabled) states.indices.filter { states[it] == AppState.UPDATE } else emptyList()

    fun selfUpdate(
        installed: Installed,
        latest: StoreBuild,
    ): Boolean = installed.version < latest.version_code && installed.signer.equals(latest.signer_sha256, true)
}

data class ApkMetadata(val packageName: String, val version: Long, val signer: String)

data class ApkFacts(val size: Long, val sha256: String, val metadata: ApkMetadata?)

object ApkVerifier {
    fun matches(
        file: BuildFile,
        packageName: String,
        facts: ApkFacts,
    ): Boolean =
        facts.size == file.size_bytes && facts.sha256.equals(file.sha256, true) &&
            facts.metadata?.let {
                it.packageName == packageName && it.version == file.version_code &&
                    it.signer.equals(file.signer_sha256, true)
            } == true
}

class SerialQueue<T> {
    private val waiting = ArrayDeque<T>()
    var active: T? = null
        private set

    fun add(value: T) {
        if (active == null) active = value else waiting.addLast(value)
    }

    fun finish(): T? {
        active = waiting.removeFirstOrNull()
        return active
    }

    fun cancel(value: T): T? {
        if (active == value) return finish()
        waiting.remove(value)
        return active
    }
}
