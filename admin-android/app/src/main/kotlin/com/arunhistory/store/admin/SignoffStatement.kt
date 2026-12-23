package com.arunhistory.store.admin

import java.security.MessageDigest
import java.util.Base64

// 15 §2.1・§2.3：運営者の署名の文。管理アプリは署名の前に自分で読み、表にして見せる。

internal data class StatementFile(val arch: String, val sha256: String, val size: Long, val signer: String?)

internal data class ReleaseStatement(
    val app: String,
    val platform: String,
    val pkg: String?,
    val versionCode: Long,
    val versionName: String,
    val files: List<StatementFile>,
    val approvedAt: Long,
    val keyId: String,
)

internal class StatementError(val code: String) : Exception(code)

internal object SignoffStatement {
    private val slug = Regex("^[a-z0-9][a-z0-9-]{1,40}$")
    private val pkg = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val versionName = Regex("^[0-9A-Za-z.+_-]{1,40}$")
    private val hex64 = Regex("^[0-9a-f]{64}$")
    private val keyId = Regex("^[0-9a-f]{16}$")
    private val number = Regex("^(0|[1-9][0-9]{0,18})$")
    private val arches = setOf("universal", "x64", "arm64")

    private fun positive(value: String): Long {
        if (!number.matches(value)) throw StatementError("bad_value")
        return value.toLongOrNull()?.takeIf { it >= 1 } ?: throw StatementError("bad_value")
    }

    fun parse(text: String): ReleaseStatement {
        if (text.contains('\r') || !text.endsWith("\n")) throw StatementError("bad_newline")
        val lines = text.dropLast(1).split('\n')
        if (lines.any { it.isEmpty() }) throw StatementError("bad_newline")
        if (lines.first() != "PENACE-RELEASE-V1") throw StatementError("bad_header")
        val pairs =
            lines.drop(1).map { line ->
                val i = line.indexOf('=')
                if (i <= 0) throw StatementError("bad_order")
                line.substring(0, i) to line.substring(i + 1)
            }
        val names = pairs.map { it.first }
        val head = listOf("app", "platform", "package", "version_code", "version_name")
        if (names.size < 7 || names.take(5) != head) throw StatementError("bad_order")
        val fileCount = names.drop(5).takeWhile { it == "file" }.size
        if (fileCount == 0) throw StatementError(if (names.getOrNull(5) == "approved_at") "no_file" else "bad_order")
        if (names.drop(5 + fileCount) != listOf("approved_at", "key_id")) throw StatementError("bad_order")
        val v = pairs.map { it.second }
        if (!slug.matches(v[0])) throw StatementError("bad_value")
        if (v[1] != "android" && v[1] != "windows") throw StatementError("bad_value")
        val packageName =
            when {
                v[1] == "windows" && v[2] == "-" -> null
                v[1] == "android" && pkg.matches(v[2]) -> v[2]
                else -> throw StatementError("bad_value")
            }
        val code = positive(v[3])
        if (!versionName.matches(v[4])) throw StatementError("bad_value")
        val files =
            v.subList(5, 5 + fileCount).map { raw ->
                val parts = raw.split(':')
                if (parts.size != 4 || parts[0] !in arches || !hex64.matches(parts[1])) throw StatementError("bad_value")
                if (parts[3] != "-" && !hex64.matches(parts[3])) throw StatementError("bad_value")
                StatementFile(parts[0], parts[1], positive(parts[2]), parts[3].takeIf { it != "-" })
            }
        if (files.map { it.arch } != files.map { it.arch }.sorted() || files.map { it.arch }.toSet().size != files.size) {
            throw StatementError("bad_order")
        }
        val approved = positive(v[5 + fileCount])
        if (!keyId.matches(v[6 + fileCount])) throw StatementError("bad_value")
        return ReleaseStatement(v[0], v[1], packageName, code, v[4], files, approved, v[6 + fileCount])
    }

    /** §3.1：key_id は SPKI（DER）の SHA-256 の先頭 8 バイトの小文字 16 進。 */
    fun keyId(spki: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(spki).take(8).joinToString("") { "%02x".format(it) }

    /** 4 桁ごとに空白（画面の表示）。 */
    fun spaced(id: String) = id.chunked(4).joinToString(" ")

    /** 大きさは MB・小数 1 桁（1 MB＝1,048,576 バイト）。 */
    fun megabytes(size: Long): String = String.format(java.util.Locale.ROOT, "%.1f MB", size / 1_048_576.0)

    fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** §3.3：鍵の一覧の変更の文。key は key_id の辞書順・重複なし・1 本以上、自分の鍵を外すことはできない。 */
    fun keyset(
        seq: Long,
        keys: Map<String, String>,
        issuedAt: Long,
        signer: String,
    ): String {
        require(seq >= 1 && keys.isNotEmpty() && signer in keys)
        return buildString {
            append("PENACE-KEYSET-V1\n")
            append("seq=").append(seq).append('\n')
            keys.toSortedMap().forEach { (id, spki) -> append("key=").append(id).append(':').append(spki).append('\n') }
            append("issued_at=").append(issuedAt).append('\n')
            append("signer=").append(signer).append('\n')
        }
    }

    fun canUpdateKeyset(
        chosen: Set<String>,
        mine: String,
        current: Set<String>,
    ) = chosen.isNotEmpty() && mine in chosen && chosen != current
}
