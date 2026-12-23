package com.arunhistory.store

import java.io.File

// JVM の試験で Words を使えるように、strings.xml を読んで R.string の番号から言葉を引く。
object TestWords {
    private val table: Map<Int, String> by lazy {
        val xml = File("src/main/res/values/strings.xml").readText()
        val values =
            Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
                .associate { it.groupValues[1] to unescape(it.groupValues[2]) }
        R.string::class.java.fields.mapNotNull { field ->
            values[field.name]?.let { field.getInt(null) to it }
        }.toMap()
    }

    private fun unescape(value: String) =
        value.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    fun install() {
        Words.lookup = { id, args ->
            val text = checkNotNull(table[id]) { "辞書に無い番号 $id" }
            if (args.isEmpty()) text else String.format(text, *args)
        }
    }
}
