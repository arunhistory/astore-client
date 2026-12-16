package com.arunhistory.store

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object SelfUpdates {
    private val connected =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun periodic(context: Context) {
        val request =
            PeriodicWorkRequestBuilder<SelfUpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(connected).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "self-update-periodic",
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun schedule(context: Context) {
        val request =
            OneTimeWorkRequestBuilder<SelfUpdateWorker>()
                .setConstraints(connected).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "self-update-check",
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}

class SelfUpdateWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val app = applicationContext as StoreApplication
            try {
                val own = Packages.installed(app, app.packageName) ?: return@withContext Result.failure()
                val latest = app.api.get<StoreBuild>("/v1/store-app")
                if (latest.version_code <= own.version) return@withContext Result.success()
                if (!StorePolicy.selfUpdate(own, latest)) {
                    DownloadJobs.file(app, latest.release_file_id).delete()
                    android.util.Log.w("AStore", "自己更新の署名不一致")
                    return@withContext Result.success()
                }
                if (!app.packageManager.canRequestPackageInstalls()) return@withContext Result.success()
                DownloadJobs.enqueue(
                    app,
                    latest.file(),
                    app.packageName,
                    true,
                    app.getString(R.string.app_name),
                )
                Result.success()
            } catch (e: ApiException) {
                if (e.status == 404) Result.success() else Result.retry()
            } catch (_: Exception) {
                Result.retry()
            }
        }
}
