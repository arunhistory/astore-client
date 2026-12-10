package com.arunhistory.astore.sdk

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal val sdkJson = Json { ignoreUnknownKeys = true }

private val sharedHttp = OkHttpClient.Builder()
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

internal class UpdateClient(
    private val base: HttpUrl,
    private val http: OkHttpClient = sharedHttp,
) {
    suspend fun check(slug: String, versionCode: Long): SdkUpdate {
        if (!slug.matches(Regex("[a-z0-9][a-z0-9-]{0,40}")) || versionCode <= 0) {
            return SdkUpdate.failure("SDK設定が不正です")
        }
        val url = base.newBuilder()
            .addPathSegments("v1/sdk/update")
            .addQueryParameter("app", slug)
            .addQueryParameter("platform", "android")
            .addQueryParameter("version_code", versionCode.toString())
            .build()
        val request = Request.Builder().url(url).get().build()
        return suspendCoroutine { continuation ->
            http.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(SdkUpdate.failure("通信に失敗しました"))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = try {
                        response.use { parse(it, slug) }
                    } catch (_: Exception) {
                        SdkUpdate.failure("応答を解析できません")
                    }
                    continuation.resume(result)
                }
            })
        }
    }

    private fun parse(response: Response, slug: String): SdkUpdate {
        if (response.code == 429) {
            return SdkUpdate.failure("確認回数の上限に達しました")
        }
        if (response.code != 200) return SdkUpdate.failure("HTTP " + response.code)
        val body = response.body ?: return SdkUpdate.failure("空の応答")
        // 読み込みサイズを制限し、異常に大きな応答をメモリに蓄積しない。
        val source = body.source()
        if (source.request(65537L)) return SdkUpdate.failure("応答が大きすぎます")
        val update = sdkJson.decodeFromString<SdkUpdate>(source.readUtf8())
        if (update.error != null || update.skipped ||
            update.storeUrl != "astore://app/$slug" ||
            ((update.updateAvailable || update.required) &&
                (update.latest == null || update.latest.versionName.isBlank()))
        ) {
            return SdkUpdate.failure("応答を解析できません")
        }
        return update
    }
}
