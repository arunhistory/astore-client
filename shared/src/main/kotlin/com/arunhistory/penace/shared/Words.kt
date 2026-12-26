package com.arunhistory.penace.shared

// 20 §13：shared とランチャーの言葉は resources/i18n/ja.json・en.json（キー＝英小文字とドット）。
// 英語に無いキーは日本語を出す。
object Words {
    private val keyPattern = Regex("[a-z0-9_]+(\\.[a-z0-9_]+)+")

    @Volatile
    var language: String = "ja"

    internal fun parse(text: String): Map<String, String> {
        val body = text.trim()
        require(body.startsWith("{") && body.endsWith("}")) { "bad dictionary" }
        val out = LinkedHashMap<String, String>()
        val entry = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*(,|$)")
        var rest = body.substring(1, body.length - 1).trim()
        while (rest.isNotEmpty()) {
            val m = entry.find(rest) ?: error("bad dictionary")
            require(m.range.first == 0) { "bad dictionary" }
            val key = unescape(m.groupValues[1])
            require(keyPattern.matches(key)) { "bad key $key" }
            require(out.put(key, unescape(m.groupValues[2])) == null) { "duplicate key $key" }
            rest = rest.substring(m.range.last + 1).trim()
        }
        return out
    }

    private fun unescape(value: String) =
        Regex("\\\\(u[0-9a-fA-F]{4}|.)").replace(value) {
            val v = it.groupValues[1]
            when {
                v.startsWith("u") && v.length == 5 -> v.substring(1).toInt(16).toChar().toString()
                v == "n" -> "\n"
                else -> v
            }
        }

    // shared とランチャーがそれぞれ /i18n/<言語>.json を持つので、クラスパス上の全部をまとめる（キーの重複は不可）。
    private fun load(name: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val loader = Words::class.java.classLoader ?: ClassLoader.getSystemClassLoader()
        loader.getResources("i18n/$name.json").toList().forEach { url ->
            url.openStream().use { stream ->
                parse(stream.readBytes().toString(Charsets.UTF_8)).forEach { (key, value) ->
                    require(out.put(key, value) == null) { "duplicate key $key" }
                }
            }
        }
        return out
    }

    /** 置き換え口（{0}・{1}…）を埋めた言葉。 */
    fun text(
        key: String,
        vararg args: Any,
    ): String = args.foldIndexed(text(key)) { i, acc, v -> acc.replace("{$i}", v.toString()) }

    private val ja by lazy { load("ja") }
    private val en by lazy { load("en") }

    fun text(key: String): String {
        if (language == "en") en[key]?.takeIf { it.isNotEmpty() }?.let { return it }
        return ja[key] ?: error("missing word $key")
    }

    internal fun keys(name: String) = load(name).keys
}
