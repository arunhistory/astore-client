package com.arunhistory.store

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.decodeFromString
import okhttp3.Request

class DrivenCache(context: Context, private val api: StoreApi) {
    private val homeFile = AtomicFile(context.filesDir.resolve("driven-home.json"))
    private val configFile = AtomicFile(context.filesDir.resolve("driven-config.json"))

    private fun read(file: AtomicFile): String? = runCatching { file.readFully().decodeToString() }.getOrNull()

    private fun save(
        file: AtomicFile,
        value: String,
    ) {
        val out = file.startWrite()
        try {
            out.write(value.toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    fun cachedHome(): DrivenHome? =
        read(homeFile)?.let {
            runCatching { api.json.decodeFromString<DrivenHome>(it) }.getOrNull()
        }

    fun cachedConfig(): DrivenConfig? =
        read(configFile)?.let {
            runCatching { api.json.decodeFromString<DrivenConfig>(it) }.getOrNull()
        }

    @Synchronized
    fun home(): DrivenHome? {
        val saved = cachedHome()
        return runCatching {
            val request =
                Request.Builder()
                    .url(api.url("/v1/app/home", mapOf("platform" to "android")))
                    .apply { saved?.let { header("If-None-Match", "\"${it.version}\"") } }
                    .build()
            api.client.newCall(request).execute().use {
                if (it.code == 304) return@use saved
                check(it.isSuccessful)
                val body = requireNotNull(it.body).string()
                val result = api.json.decodeFromString<DrivenHome>(body)
                save(homeFile, body)
                result
            }
        }.getOrNull() ?: saved
    }

    @Synchronized
    fun config(): DrivenConfig {
        val saved = cachedConfig()
        return runCatching {
            val request =
                Request.Builder().url(api.url("/v1/app/config"))
                    .apply { saved?.let { header("If-None-Match", "\"${it.version}\"") } }
                    .build()
            api.client.newCall(request).execute().use {
                if (it.code == 304) return@use saved
                check(it.isSuccessful)
                val body = requireNotNull(it.body).string()
                val result = api.json.decodeFromString<DrivenConfig>(body)
                save(configFile, body)
                result
            }
        }.getOrNull() ?: saved ?: DrivenConfig()
    }
}
