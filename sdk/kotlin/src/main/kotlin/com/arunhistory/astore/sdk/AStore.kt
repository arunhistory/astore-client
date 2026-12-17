package com.arunhistory.astore.sdk

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

object AStore {
    private const val INTERVAL_MS = 86_400_000L
    private val lock = Any()
    private val inFlight = mutableSetOf<String>()
    internal const val DEFAULT_BASE_URL = "https://penaceoc.com/"
    @Volatile private var base = DEFAULT_BASE_URL.toHttpUrl()

    // アプリ側の固定設定として指定する。平文通信・任意のパスを許さない。
    fun configure(baseUrl: String) {
        val url = baseUrl.toHttpUrl()
        require(url.isHttps && url.encodedPath == "/" && url.query == null &&
            url.fragment == null && url.username.isEmpty() && url.password.isEmpty() &&
            url.port == 443)
        base = url
    }

    suspend fun checkUpdate(context: Context, slug: String, versionCode: Long): SdkUpdate {
        if (!slug.matches(Regex("[a-z0-9][a-z0-9-]{0,40}")) || versionCode <= 0) {
            return SdkUpdate.failure("SDK設定が不正です")
        }
        val origin = base
        val prefs = context.applicationContext.getSharedPreferences("astore_sdk", Context.MODE_PRIVATE)
        val key = origin.host + ":" + slug
        val resultKey = "$key:$versionCode:result"
        synchronized(lock) {
            if (key in inFlight) return SdkUpdate.skipped()
            val now = System.currentTimeMillis()
            val last = prefs.getLong("$key:last", 0)
            if (last > 0 && now - last < INTERVAL_MS) {
                val cached = prefs.getString(resultKey, null)
                return cached?.let {
                    runCatching { sdkJson.decodeFromString<SdkUpdate>(it) }.getOrNull()
                } ?: SdkUpdate.skipped()
            }
            if (!prefs.edit().putLong("$key:last", now).remove(resultKey).commit()) {
                return SdkUpdate.failure("確認時刻を保存できません")
            }
            inFlight.add(key)
        }
        return try {
            val update = UpdateClient(origin).check(slug, versionCode)
            synchronized(lock) {
                prefs.edit().putString(resultKey, sdkJson.encodeToString(SdkUpdate.serializer(), update)).apply()
            }
            update
        } finally {
            synchronized(lock) { inFlight.remove(key) }
        }
    }

    fun showUpdateDialog(activity: Activity, update: SdkUpdate) {
        if (update.error != null || update.skipped || (!update.updateAvailable && !update.required)) {
            return
        }
        val latest = update.latest ?: return
        val origin = base
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
            val builder = AlertDialog.Builder(activity)
                .setTitle("新しい版があります（" + latest.versionName + "）")
                .setMessage(update.changelog.take(2000))
                .setPositiveButton("ストアを開く", null)
                .setCancelable(!update.required)
            if (!update.required) builder.setNegativeButton("あとで", null)
            val dialog = builder.create()
            dialog.setCanceledOnTouchOutside(!update.required)
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (openStore(activity, update.storeUrl, origin)) {
                    if (!update.required) dialog.dismiss()
                } else {
                    dialog.setMessage("ストアを開けませんでした。\n" + update.changelog.take(2000))
                }
            }
        }
    }

    private fun openStore(activity: Activity, value: String, origin: HttpUrl): Boolean {
        if (!value.matches(Regex("astore://app/[a-z0-9][a-z0-9-]{0,40}"))) return false
        fun launch(uri: String): Boolean = try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
        return launch(value) || launch(origin.newBuilder().addPathSegment("get-app").build().toString())
    }
}
