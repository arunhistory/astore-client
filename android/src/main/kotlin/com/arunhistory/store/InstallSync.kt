package com.arunhistory.store

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** インストールの結果。画面の言葉とは別に残し、本人の取り消しと、止められたものを見分ける。 */
enum class InstallCode { DONE, CANCELLED, STOPPED, FAILED }

data class InstallNotice(val packageName: String, val text: String)

/** 詳細とライブラリの状態を、端末に入っている版で決め直す（通信はしない）。 */
object InstallSync {
    fun packages(
        detail: LibraryEntry?,
        library: List<LibraryEntry>,
    ): Set<String> = (library + listOfNotNull(detail)).mapNotNull { it.detail.android_package }.toSet()

    /** found は調べた時点の端末の様子（入っていないものは null）。調べていないアプリは変えない。 */
    fun recheck(
        entry: LibraryEntry,
        owned: Boolean,
        found: Map<String, Installed?>,
    ): LibraryEntry {
        val pkg = entry.detail.android_package ?: return entry
        if (pkg !in found) return entry
        return entry.copy(state = StorePolicy.state(owned, entry.build, found[pkg]))
    }

    fun owned(detail: AppDetail): Boolean = detail.products.any { it.owned && "android" in it.platforms }

    /**
     * Android は「本人が取り消した」も「Play プロテクトなどが止めた」も同じ ABORTED で返す。
     * 確認画面を一度も出していないか、検証で落ちたと書いてあれば、本人の取り消しではない。
     */
    fun code(
        status: Int,
        confirmed: Boolean,
        detail: String?,
    ): InstallCode =
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> InstallCode.DONE
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                if (confirmed && detail?.contains("VERIFICATION") != true) InstallCode.CANCELLED else InstallCode.STOPPED
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallCode.STOPPED
            else -> InstallCode.FAILED
        }

    fun text(
        status: Int,
        code: InstallCode,
    ): String =
        if (status == PackageInstaller.STATUS_FAILURE_ABORTED && code == InstallCode.STOPPED) {
            Words.get(R.string.ui_install_stopped)
        } else {
            PlayProtectGuide.installResult(status)
        }

    fun doneText(update: Boolean): String = Words.get(if (update) R.string.ui_install_updated else R.string.ui_install_installed)

    /** ダウンロードの仕事が終わったときに画面へ出す文。失敗は DownloadLine が出す。 */
    fun workText(outcome: String): String? = if (outcome == DownloadJobs.LATEST_MESSAGE) Words.get(R.string.ui_install_latest) else null
}

/** インストールの結果・アプリの出入り・仕事の終わりを見張り、開いている画面を取り直す。 */
class InstallObserver(private val activity: MainActivity) : DefaultLifecycleObserver {
    private var generation = 0
    private var finished: Set<UUID>? = null

    private val packages =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) = recheck()
        }

    private val results =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith(DownloadJobs.CODE) == true) {
                val id = runCatching { UUID.fromString(key.removePrefix(DownloadJobs.CODE)) }.getOrNull()
                if (id != null) installed(id)
            }
        }

    fun observe() {
        activity.lifecycle.addObserver(this)
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                WorkManager.getInstance(activity).getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN).collect { jobs ->
                    val ended = jobs.filter { it.state.isFinished }
                    val before = finished
                    finished = ended.map { it.id }.toSet()
                    // 最初の 1 回は前からの記録なので、知らせは出さない。
                    val fresh = if (before == null) emptyList() else ended.filter { it.id !in before }
                    fresh.forEach { info ->
                        val target = DownloadJobs.target(activity, info.id) ?: return@forEach
                        val text = InstallSync.workText(info.outputData.getString("message").orEmpty())
                        if (text != null && !target.self) {
                            activity.state.installNotice = InstallNotice(target.packageName, text)
                        }
                    }
                    if (fresh.isNotEmpty()) recheck()
                }
            }
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        // Android 自身からの放送だけなので、公開の指定は要らない。
        activity.registerReceiver(
            packages,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addDataScheme("package")
            },
        )
        DownloadJobs.prefs(activity).registerOnSharedPreferenceChangeListener(results)
        recheck()
    }

    override fun onResume(owner: LifecycleOwner) = recheck()

    override fun onStop(owner: LifecycleOwner) {
        activity.unregisterReceiver(packages)
        DownloadJobs.prefs(activity).unregisterOnSharedPreferenceChangeListener(results)
    }

    private fun installed(id: UUID) {
        val target = DownloadJobs.target(activity, id)
        if (target != null && !target.self && DownloadJobs.installCode(activity, id) == InstallCode.DONE) {
            activity.state.installNotice = InstallNotice(target.packageName, InstallSync.doneText(target.update))
        }
        recheck()
    }

    fun recheck() {
        val state = activity.state
        val names = InstallSync.packages(state.detail, state.library)
        if (names.isEmpty()) return
        val turn = ++generation
        activity.lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { names.associateWith { Packages.installed(activity, it) } }
            if (turn != generation) return@launch
            state.detail = state.detail?.let { InstallSync.recheck(it, InstallSync.owned(it.detail), found) }
            state.library = state.library.map { InstallSync.recheck(it, true, found) }
        }
    }
}
