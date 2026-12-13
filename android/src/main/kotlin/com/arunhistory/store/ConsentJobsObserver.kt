package com.arunhistory.store

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// バックグラウンドの結果は起動中の同じアカウントでだけ処理する。
class ConsentJobsObserver(
    private val activity: MainActivity,
    private val requestConsent: () -> Unit,
    private val requestProfile: () -> Unit,
    private val requestEmail: () -> Unit,
) {
    private val handled = mutableSetOf<UUID>()
    private val manager get() = WorkManager.getInstance(activity)

    fun observe() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                manager.getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN).collect { jobs ->
                    handle(jobs)
                }
            }
        }
    }

    fun check() {
        if (activity.state.me == null) return
        activity.lifecycleScope.launch {
            val jobs =
                withContext(Dispatchers.IO) {
                    runCatching { manager.getWorkInfosForUniqueWork(DownloadJobs.CHAIN).get() }
                        .getOrDefault(emptyList())
                }
            handle(jobs)
        }
    }

    private suspend fun handle(jobs: List<WorkInfo>) {
        val owner = activity.state.me?.id ?: return
        val blocked =
            withContext(Dispatchers.IO) {
                runCatching {
                    val fingerprint = DownloadJobs.sessionFingerprint(activity)
                    jobs.filter {
                        it.state.isFinished &&
                            (
                                it.outputData.getBoolean("consent_required", false) ||
                                    it.outputData.getBoolean("profile_required", false) ||
                                    it.outputData.getBoolean("email_unverified", false)
                            ) &&
                            DownloadJobs.belongsToSession(activity, it.id, fingerprint)
                    }
                }.getOrDefault(emptyList())
            }
        val unseen = blocked.filter { it.id !in handled }
        if (activity.state.me?.id == owner && unseen.isNotEmpty()) {
            handled.addAll(unseen.map { it.id })
            if (unseen.any { it.outputData.getBoolean("email_unverified", false) }) {
                requestEmail()
            } else if (unseen.any { it.outputData.getBoolean("profile_required", false) }) {
                requestProfile()
            } else {
                requestConsent()
            }
        }
    }
}
