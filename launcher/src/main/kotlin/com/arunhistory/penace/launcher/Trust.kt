package com.arunhistory.penace.launcher

import com.arunhistory.penace.shared.OperatorTrust
import com.arunhistory.penace.shared.SignedKeyset
import com.arunhistory.penace.shared.StatementException
import com.arunhistory.penace.shared.TrustKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class TrustEntry(val key_id: String, val spki_b64url: String)

@Serializable
private data class InitialTrust(val test_only: Boolean, val pending: Boolean = false, val keys: List<TrustEntry>)

@Serializable
private data class StoredTrust(val seq: Long, val keys: Map<String, String>, val checked: Long = 0)

@Serializable
private data class KeysetResponse(val keysets: List<KeysetWire>)

@Serializable
private data class KeysetWire(val seq: Long, val statement: String, val signature: String)

/** 確かめる材料：ダウンロードしたファイルの大きさと sha256。 */
data class FileFacts(val size: Long, val sha256: String)

/**
 * 15 §3.4 の確認を Windows に当てはめる（20 §3.4 の 3）：運営者の署名（signoff）があり、正しく、key_id が今の一覧にあり、
 * app・platform=windows・version_code が合い、ファイルの sha256・size が file= の行と一致（signer は - ）。
 * 鍵の一覧は組み込み（resources/penace/signoff-keys.json）から始め、/v1/services/keysets で更新して keyset.json に置く。
 */
class ReleaseTrust(
    private val api: StoreApi,
    private val dir: File,
    initialText: String =
        ReleaseTrust::class.java.getResourceAsStream("/penace/signoff-keys.json")!!.use {
            it.readBytes().toString(Charsets.UTF_8)
        },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val initial = json.decodeFromString<InitialTrust>(initialText)
    private val file get() = File(dir, "keyset.json")

    init {
        require(!initial.test_only || PlatformKit.dev) { "test keys" }
        require(!initial.pending && initial.keys.isNotEmpty()) { "no_key" }
    }

    @Synchronized
    fun refresh(maxAgeMs: Long): TrustKeys {
        var current = OperatorTrust.initial(initial.keys.associate { it.key_id to it.spki_b64url })
        val saved = file.takeIf { it.isFile }?.let { runCatching { json.decodeFromString<StoredTrust>(it.readText()) }.getOrNull() }
        if (saved != null && saved.seq >= 0) current = OperatorTrust.initial(saved.keys).copy(seq = saved.seq)
        val t = now()
        if (saved != null && t - saved.checked in 0 until maxAgeMs) return current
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
                for (item in page) current = OperatorTrust.apply(current, SignedKeyset(item.seq, item.statement, item.signature))
                if (page.size < 100) break
            }
            AtomicFile.write(file, json.encodeToString(StoredTrust(current.seq, current.keys, t)).toByteArray())
        } catch (_: Exception) {
            // 取れないときは今の一覧のまま（古い鍵で確かめる）。
        }
        return current
    }

    /** 問題が無ければ null、あれば理由の符号。 */
    fun verify(
        file: BuildFile,
        slug: String,
        facts: FileFacts,
    ): String? =
        try {
            val signature = file.signoff ?: throw StatementException("no_signoff")
            val statement = OperatorTrust.release(signature.statement, signature.signature, signature.key_id, refresh(600_000))
            when {
                statement.app != slug || (file.app_slug != null && file.app_slug != slug) -> "mismatch_app"
                statement.platform != "windows" -> "mismatch_platform"
                file.version_code == null || statement.versionCode != file.version_code -> "mismatch_version_code"
                statement.files.none { it.arch == file.arch && it.sha256 == facts.sha256 && it.size == facts.size && it.signer == null } -> "mismatch_file"
                facts.sha256 != file.sha256 || facts.size != file.size_bytes -> "mismatch_file"
                else -> null
            }
        } catch (e: StatementException) {
            e.code
        } catch (_: Exception) {
            "bad_value"
        }
}
