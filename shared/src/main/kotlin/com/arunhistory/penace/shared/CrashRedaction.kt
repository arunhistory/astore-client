package com.arunhistory.penace.shared

object CrashRedaction {
    private val OMITTED get() = Words.text("crash.omitted")
    private val windowsUser = Regex("""(?i)([a-z]:[/\\]users[/\\])[^/\\\r\n]+([/\\])""")
    private val androidFile = Regex("""(/storage/emulated/[0-9]+/)[^\r\n]*""")
    private val email = Regex("""[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+""")
    private val query = Regex("""\?[^\s"<>']+""")
    private val number = Regex("[0-9]{7,}")

    fun redact(value: String): String {
        val windows = windowsUser.replace(value) {
            it.groupValues[1] + OMITTED + it.groupValues[2]
        }
        val android = androidFile.replace(windows) { it.groupValues[1] + OMITTED }
        return number.replace(email.replace(query.replace(android, OMITTED), OMITTED), OMITTED)
    }

    // スタック以外のログは送らない。
    fun godotStack(log: String): String {
        val groups = ArrayDeque<String>()
        var current: MutableList<String>? = null
        fun finish() {
            current?.let {
                if (groups.size == 20) groups.removeFirst()
                groups.addLast(it.joinToString("\n"))
            }
            current = null
        }
        for (line in log.lineSequence()) {
            when {
                line.startsWith("ERROR:") || line.startsWith("SCRIPT ERROR:") -> {
                    finish()
                    current = mutableListOf(line)
                }
                current != null && line.trimStart().startsWith("at:") -> current?.add(line)
                else -> finish()
            }
        }
        finish()
        return redact(groups.joinToString("\n")).take(20_000)
    }
}
