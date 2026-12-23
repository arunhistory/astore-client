package com.arunhistory.store

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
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
    val nativeAuth by lazy { NativeAuthApi(api, vault) }
    val driven by lazy { DrivenCache(this, api) }
    val legal by lazy { LegalStore(this, api) }
    val releaseTrust by lazy { ReleaseTrust(this, api) }

    override fun onCreate() {
        super.onCreate()
        Words.init(this)
        DownloadJobs.notification(this, getString(R.string.app_name), "ダウンロード")
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    inForeground = true
                }

                override fun onStop(owner: LifecycleOwner) {
                    inForeground = false
                    SelfUpdates.schedule(this@StoreApplication)
                }
            },
        )
        SelfUpdates.periodic(this)
        InboxJobs.periodic(this)
        val constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresCharging(true)
                .setRequiresDeviceIdle(true)
                .setRequiresBatteryNotLow(true)
                .build()
        val work =
            PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
        WorkManager.getInstance(this).cancelUniqueWork("store-updates")
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "penace-auto-update",
            ExistingPeriodicWorkPolicy.UPDATE,
            work,
        )
    }

    companion object {
        @Volatile var inForeground = false
    }
}

data class LibraryEntry(val detail: AppDetail, val build: Build?, val state: AppState)

fun loadLibrary(
    context: Context,
    api: StoreApi,
): List<LibraryEntry> =
    api.library().map { item ->
        val detail = api.detail(item.app.slug)
        val build = detail.builds.firstOrNull { it.platform == "android" }
        LibraryEntry(
            detail,
            build,
            StorePolicy.state(true, build, Packages.installed(context, detail.android_package)),
        )
    }

fun enqueueUpdate(
    context: Context,
    entry: LibraryEntry,
    automatic: Boolean = false,
) {
    val file = entry.build?.files?.singleOrNull { it.arch == "universal" } ?: return
    val pkg = entry.detail.android_package ?: return
    if (entry.state == AppState.UPDATE || entry.state == AppState.INSTALL) {
        DownloadJobs.enqueue(
            context,
            file.copy(signoff = entry.build?.signoff, app_slug = entry.detail.slug),
            pkg,
            name = entry.detail.name,
            automatic = automatic,
        )
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val app = applicationContext as StoreApplication
            try {
                app.releaseTrust.refresh(0)
                if (app.packageManager.canRequestPackageInstalls()) {
                    if (app.vault.token() != null && app.vault.setting("auto_update", true)) {
                        loadLibrary(app, app.api).filter { it.state == AppState.UPDATE }
                            .sortedBy { it.build?.files?.firstOrNull()?.size_bytes ?: Long.MAX_VALUE }
                            .take(5).forEach {
                                enqueueUpdate(app, it, automatic = true)
                            }
                    }
                }
                Result.success()
            } catch (_: Exception) {
                Result.retry()
            }
        }
}
