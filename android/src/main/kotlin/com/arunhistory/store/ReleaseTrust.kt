package com.arunhistory.store

import android.content.Context
import android.util.Log
import com.arunhistory.penace.shared.OperatorTrust
import com.arunhistory.penace.shared.SignedKeyset
import com.arunhistory.penace.shared.StatementException
import com.arunhistory.penace.shared.TrustKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class TrustEntry(val key_id: String, val spki_b64url: String)

@Serializable
private data class InitialTrust(val test_only: Boolean, val pending: Boolean = false, val keys: List<TrustEntry>)

/**
 * 15 §10.4 の追加（2026-12-24）：運営者の鍵の登録前に出すストアアプリ 1.2.0 は「鍵の登録待ち」。
 * 入れる版に組み込みの鍵が 1 本も無いときだけ、運営者の署名の確かめを飛ばす（1.1.0 までと同じ扱い）。
 * 鍵を入れた 1.2.1 からは必ず確かめる。test_only との組み合わせや、鍵があるのに待ちの形は認めない。
 */
object SignoffMode {
    fun pending(
        testOnly: Boolean,
        pending: Boolean,
        keyCount: Int,
    ): Boolean {
        require(!(pending && (testOnly || keyCount > 0))) { "bad_signoff_keys" }
        require(pending || keyCount > 0) { "no_key" }
        return pending
    }
}

@Serializable
private data class StoredTrust(val seq: Long, val keys: Map<String, String>)

@Serializable
private data class KeysetResponse(val keysets: List<KeysetWire>)

@Serializable
private data class KeysetWire(val seq: Long, val statement: String, val signature: String)

class ReleaseTrust(private val context: Context, private val api: StoreApi) {
    private val prefs = context.getSharedPreferences("penace_signoff", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val initial by lazy {
        json.decodeFromString<InitialTrust>(
            context.assets.open("penace/signoff-keys.json").bufferedReader().use { it.readText() },
        )
    }

    /** 鍵の登録待ち（1.2.0）。このときは鍵の一覧を取りに行かず、版の署名も確かめない。 */
    val pending: Boolean
        get() = SignoffMode.pending(initial.test_only, initial.pending, initial.keys.size)

    @Synchronized
    fun refresh(maxAgeMs: Long): TrustKeys {
        check(!initial.test_only || BuildConfig.DEBUG)
        if (pending) return TrustKeys(0, emptyMap())
        var current = OperatorTrust.initial(initial.keys.associate { it.key_id to it.spki_b64url })
        val saved = prefs.getString("keys", null)?.let { json.decodeFromString<StoredTrust>(it) }
        if (saved != null) {
            require(saved.seq >= 0)
            current = OperatorTrust.initial(saved.keys).copy(seq = saved.seq)
        }
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("checked", 0L) in 0 until maxAgeMs) return current
        try {
            while (true) {
                val page =
                    json.decodeFromString<KeysetResponse>(
                        api.call(
                            "/v1/services/keysets",
                            mapOf("after" to current.seq.toString()),
                            authenticated = false,
                            retryTransient = false,
                        ),
                    ).keysets
                for (item in page) {
                    current = OperatorTrust.apply(current, SignedKeyset(item.seq, item.statement, item.signature))
                    check(prefs.edit().putString("keys", json.encodeToString(StoredTrust(current.seq, current.keys))).commit())
                }
                if (page.size < 100) break
            }
            prefs.edit().putLong("checked", now).apply()
        } catch (e: Exception) {
            Log.w("PenACE", (e as? StatementException)?.code ?: "keyset_unavailable")
        }
        return current
    }

    fun verify(
        file: BuildFile,
        pkg: String,
        facts: ApkFacts,
    ): String? {
        return try {
            if (pending) return null
            val signature = file.signoff ?: throw StatementException("no_signoff")
            val statement =
                OperatorTrust.release(
                    signature.statement,
                    signature.signature,
                    signature.key_id,
                    refresh(600_000),
                )
            val metadata = facts.metadata ?: throw StatementException("mismatch_package")
            when {
                file.app_slug == null || statement.app != file.app_slug -> "mismatch_app"
                statement.platform != "android" -> "mismatch_platform"
                statement.packageName != pkg || metadata.packageName != pkg -> "mismatch_package"
                statement.versionCode != metadata.version -> "mismatch_version_code"
                statement.files.none {
                    it.sha256 == facts.sha256 && it.size == facts.size &&
                        it.signer == metadata.signer
                } -> "mismatch_file"
                else -> null
            }
        } catch (e: StatementException) {
            e.code
        } catch (_: Exception) {
            "bad_value"
        }
    }
}
