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

/** 落とし終えたストア自身の更新を、どうするか。 */
enum class SelfStep { INSTALL, PREPARED, WAIT }

object SelfUpdatePolicy {
    /** 運営者の署名がまだ付いていない。鍵の登録待ちの版（1.2.0）では見ない。 */
    fun unsigned(
        signoff: OperatorSignature?,
        pending: Boolean,
    ): Boolean = signoff == null && !pending

    /** 画面に「今すぐ更新」を出してよい版か。 */
    fun offered(
        own: Installed?,
        latest: StoreBuild?,
        pending: Boolean,
    ): Boolean = own != null && latest != null && StorePolicy.selfUpdate(own, latest) && !unsigned(latest.signoff, pending)

    fun step(
        required: Boolean,
        asked: Boolean,
        foreground: Boolean,
        busy: Boolean,
    ): SelfStep =
        when {
            DrivenPolicy.installAllowed(required || asked, foreground, busy) -> SelfStep.INSTALL
            foreground && !required && !asked -> SelfStep.PREPARED
            else -> SelfStep.WAIT
        }
}

object SelfUpdates {
    fun latest(app: StoreApplication): StoreBuild = app.api.get("/v1/store-app")

    /** 「今すぐ更新」。始められないときは、画面に出す理由を返す。 */
    fun start(app: StoreApplication): String? {
        val own = Packages.installed(app, app.packageName)
        val latest = latest(app)
        return when {
            own == null || latest.version_code <= own.version -> Words.get(R.string.ui_install_latest)
            !StorePolicy.selfUpdate(own, latest) -> Words.get(R.string.ui_self_signer)
            SelfUpdatePolicy.unsigned(latest.signoff, app.releaseTrust.pending) -> Words.get(R.string.ui_self_unsigned)
            else -> {
                DownloadJobs.updateSelf(app, latest)
                null
            }
        }
    }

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
                val latest = SelfUpdates.latest(app)
                if (latest.version_code <= own.version) return@withContext Result.success()
                if (!StorePolicy.selfUpdate(own, latest)) {
                    DownloadJobs.file(app, latest.release_file_id).delete()
                    android.util.Log.w("AStore", "自己更新の署名不一致")
                    return@withContext Result.success()
                }
                // 署名が付くまでは落とさない（開くたびに落とし直さないため）。次の確認でまた見る。
                if (SelfUpdatePolicy.unsigned(latest.signoff, app.releaseTrust.pending)) return@withContext Result.success()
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
