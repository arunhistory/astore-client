package com.arunhistory.store.admin

// テスト用の小さな JSON 読み取り（android.jar の org.json はテストでは中身が無いため）。
class MiniJson(private val s: String) {
    private var i = 0

    fun read(): Any? {
        skip()
        val v =
            when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        skip()
        return v
    }

    private fun skip() {
        while (i < s.length && s[i].isWhitespace()) i++
    }

    private fun lit(
        word: String,
        v: Any?,
    ): Any? {
        i += word.length
        return v
    }

    private fun num(): Any {
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
        val t = s.substring(start, i)
        return t.toLongOrNull() ?: t.toDouble()
    }

    private fun str(): String {
        val b = StringBuilder()
        i++
        while (s[i] != '"') {
            if (s[i] == '\\') {
                i++
                when (s[i]) {
                    'n' -> b.append('\n')
                    't' -> b.append('\t')
                    'r' -> b.append('\r')
                    'u' -> {
                        b.append(s.substring(i + 1, i + 5).toInt(16).toChar())
                        i += 4
                    }
                    else -> b.append(s[i])
                }
            } else {
                b.append(s[i])
            }
            i++
        }
        i++
        return b.toString()
    }

    private fun arr(): List<Any?> {
        val out = mutableListOf<Any?>()
        i++
        skip()
        if (s[i] == ']') {
            i++
            return out
        }
        while (true) {
            out.add(read())
            if (s[i++] == ']') return out
        }
    }

    private fun obj(): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        i++
        skip()
        if (s[i] == '}') {
            i++
            return out
        }
        while (true) {
            skip()
            val k = str()
            skip()
            i++
            out[k] = read()
            if (s[i++] == '}') return out
        }
    }
}
