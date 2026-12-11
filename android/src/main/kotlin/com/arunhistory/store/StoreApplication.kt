package com.arunhistory.store

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class StoreApplication : Application() {
    val vault by lazy { Vault(this) }
    val api by lazy { StoreApi(vault) }

    override fun onCreate() {
        super.onCreate()
        DownloadJobs.notification(this, "A Store", "ダウンロード")
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresCharging(true)
            .build()
        val work = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "store-updates", ExistingPeriodicWorkPolicy.KEEP, work,
        )
    }

    companion object {
        @Volatile var inForeground = false
    }
}

data class LibraryEntry(val detail: AppDetail, val build: Build?, val state: AppState)

fun loadLibrary(context: Context, api: StoreApi): List<LibraryEntry> =
    api.library().map { item ->
        val detail = api.detail(item.app.slug)
        val build = detail.builds.firstOrNull { it.platform == "android" }
        LibraryEntry(
            detail, build,
            StorePolicy.state(true, build, Packages.installed(context, detail.android_package)),
        )
    }

fun enqueueUpdate(context: Context, entry: LibraryEntry, automatic: Boolean = false) {
    val file = entry.build?.files?.singleOrNull { it.arch == "universal" } ?: return
    val pkg = entry.detail.android_package ?: return
    if (entry.state == AppState.UPDATE || entry.state == AppState.INSTALL) {
        DownloadJobs.enqueue(
            context, file, pkg, name = entry.detail.name, automatic = automatic,
        )
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as StoreApplication
        try {
            if (app.packageManager.canRequestPackageInstalls()) {
                if (app.vault.token() != null && app.vault.setting("auto_update", true)) {
                    loadLibrary(app, app.api).filter { it.state == AppState.UPDATE }.forEach {
                        enqueueUpdate(app, it, automatic = true)
                    }
                }
                val own = Packages.installed(app, app.packageName)
                val latest = runCatching { app.api.get<StoreBuild>("/v1/store-app") }.getOrNull()
                if (own != null && latest != null && StorePolicy.selfUpdate(own, latest)) {
                    DownloadJobs.enqueue(
                        app, latest.file(), app.packageName, true,
                        name = "A Store", automatic = true,
                    )
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
