package com.arunhistory.store

import android.content.Context

// 20 §13：画面の言葉は辞書（res/values/strings.xml）から。Compose の外からも使えるようにアプリの Context を持つ。
object Words {
    private var context: Context? = null

    /** 試験（JVM）用：Context の代わりに辞書を引く。 */
    @Volatile
    var lookup: ((Int, Array<out Any?>) -> String)? = null

    fun init(app: Context) {
        context = app.applicationContext
    }

    fun get(
        id: Int,
        vararg args: Any?,
    ): String {
        lookup?.let { return it(id, args) }
        val app = checkNotNull(context) { "Words.init has not run" }
        return if (args.isEmpty()) app.getString(id) else app.getString(id, *args)
    }
}
