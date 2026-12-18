package com.arunhistory.penace.shared

data class ReleaseFile(val arch: String, val sha256: String, val size: Long, val signer: String?)
data class ReleaseStatement(
    val app: String,
    val platform: String,
    val packageName: String?,
    val versionCode: Long,
    val versionName: String,
    val files: List<ReleaseFile>,
    val approvedAt: Long,
    val keyId: String,
)

class StatementException(val code: String) : IllegalArgumentException(code)

object ReleaseStatements {
    private fun fail(code: String): Nothing = throw StatementException(code)

    private fun number(value: String, positive: Boolean): Long {
        if (!value.matches(Regex("0|[1-9][0-9]*"))) fail("bad_value")
        val n = value.toLongOrNull() ?: fail("bad_value")
        if (positive && n == 0L) fail("bad_value")
        return n
    }

    private fun hex(value: String, length: Int): Boolean =
        value.length == length && value.all { it in '0'..'9' || it in 'a'..'f' }

    fun parse(statement: String): ReleaseStatement {
        if (!statement.endsWith("\n") || '\r' in statement) fail("bad_newline")
        val lines = statement.dropLast(1).split('\n')
        if (lines.any { it.isEmpty() }) fail("bad_newline")
        if (lines.first() != "PENACE-RELEASE-V1") fail("bad_header")
        var i = 1
        fun take(name: String): String {
            val line = lines.getOrNull(i++) ?: fail("bad_order")
            if (!line.startsWith("$name=")) fail("bad_order")
            return line.substringAfter('=')
        }
        val app = take("app")
        if (!app.matches(Regex("[a-z0-9][a-z0-9-]{1,40}"))) fail("bad_value")
        val platform = take("platform")
        if (platform !in setOf("android", "windows")) fail("bad_value")
        val pkg = take("package")
        if (platform == "android") {
            if (!pkg.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+"))) fail("bad_value")
        } else if (pkg != "-") {
            fail("bad_value")
        }
        val code = number(take("version_code"), true)
        val version = take("version_name")
        if (!version.matches(Regex("[0-9A-Za-z.+_-]{1,40}"))) fail("bad_value")
        val files = mutableListOf<ReleaseFile>()
        while (lines.getOrNull(i)?.startsWith("file=") == true) {
            val p = take("file").split(':')
            if (p.size != 4 || p[0] !in setOf("universal", "x64", "arm64") ||
                !hex(p[1], 64) || (p[3] != "-" && !hex(p[3], 64))
            ) fail("bad_value")
            if (files.lastOrNull()?.let { it.arch >= p[0] } == true) fail("bad_order")
            files += ReleaseFile(p[0], p[1], number(p[2], false), p[3].takeUnless { it == "-" })
        }
        if (files.isEmpty()) fail("no_file")
        val approved = number(take("approved_at"), false)
        val key = take("key_id")
        if (!hex(key, 16)) fail("bad_value")
        if (i != lines.size) fail("bad_order")
        return ReleaseStatement(app, platform, pkg.takeUnless { it == "-" }, code, version, files, approved, key)
    }
}
