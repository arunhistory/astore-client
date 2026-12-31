package com.arunhistory.store

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * ダウンロードの様子。専用の画面は持たず、ライブラリの各行とアプリの詳細ページに出す（Google Play と同じ）。
 * 出すのは、動いているものと手当てが要るもの（失敗・一時停止など）だけ。
 */
data class AppDownload(
    val id: UUID,
    val target: DownloadJobs.Target,
    val state: WorkInfo.State,
    val command: String,
    val install: String?,
    val outcome: String,
    val bytes: Long,
    val size: Long,
) {
    val finished get() = state.isFinished
    val active get() = !finished && install == null && command.isEmpty()

    /** 確認画面なしで Android が入れている最中。 */
    val installing get() = install == Words.get(R.string.ui_dl_installing)

    /** もう一度押せる。 */
    val idle get() = finished && !installing
}

/** 「更新しました」など、終わったことの知らせ。 */
@Composable
fun InstallNoticeLine(
    activity: MainActivity,
    packageName: String?,
) {
    val notice = activity.state.installNotice ?: return
    if (notice.packageName != packageName) return
    Text(notice.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun rememberDownloads(activity: MainActivity): List<AppDownload> {
    val manager = remember { WorkManager.getInstance(activity) }
    val work by manager.getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN).collectAsState(initial = emptyList())
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val prefs = DownloadJobs.prefs(activity)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val current = revision
    val list =
        remember(work, current) {
            work.filter { info -> info.tags.any { it.startsWith("release:") } }.mapNotNull { info ->
                val target = DownloadJobs.target(activity, info.id) ?: return@mapNotNull null
                val install = DownloadJobs.installationStatus(activity, info.id)
                AppDownload(
                    info.id,
                    target,
                    info.state,
                    DownloadJobs.command(activity, info.id),
                    install,
                    install ?: info.outputData.getString("message").orEmpty(),
                    info.progress.getLong("bytes", 0),
                    info.progress.getLong("size", 0),
                )
            }.filter { DownloadsPolicy.visible(it.finished, it.command, it.outcome) }
        }
    // ストア自身の更新：もう目当ての版以上が入っていれば、失敗や取消の記録は片付ける。
    LaunchedEffect(list) {
        list.filter {
            it.target.self && it.finished && (it.target.versionCode ?: Long.MAX_VALUE) <= BuildConfig.VERSION_CODE
        }.forEach { activity.task({ DownloadJobs.discardPaused(activity, it.id) }) }
    }
    return list.filterNot {
        it.target.self && it.finished && (it.target.versionCode ?: Long.MAX_VALUE) <= BuildConfig.VERSION_CODE
    }
}

/** 1 件の様子：進み具合・状態の文・一時停止／取消、または再開／取消。 */
@Composable
fun DownloadLine(
    activity: MainActivity,
    job: AppDownload,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (job.active && job.size > 0) {
            LinearProgressIndicator(progress = { job.bytes.toFloat() / job.size }, modifier = Modifier.fillMaxWidth())
        } else if (job.active || job.installing || job.install == Words.get(R.string.ui_dl_confirming)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        // 止まっていないかを、開いている間も時々見直す。
        var now by remember(job.id) { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(job.id, job.install) {
            while (job.install != null) {
                now = System.currentTimeMillis()
                delay(10_000)
            }
        }
        val age = DownloadJobs.installStarted(activity, job.id)?.let { now - it }
        val restartable = job.finished && InstallSync.mayRestart(job.install, age)
        val problem = job.finished && DownloadsPolicy.needsAction(job.outcome)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                downloadText(job),
                style = MaterialTheme.typography.bodySmall,
                color = if (problem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (job.active) {
                TextButton(onClick = { activity.task({ DownloadJobs.control(activity, job.id, "pause") }) }) {
                    Text(stringResource(R.string.ui_dl_pause))
                }
                TextButton(onClick = { activity.task({ DownloadJobs.control(activity, job.id, "cancel") }) }) {
                    Text(stringResource(R.string.ui_dl_cancel))
                }
            } else if (restartable) {
                TextButton(onClick = { activity.task({ DownloadJobs.restartInstall(activity, job.id) }) }) {
                    Text(stringResource(R.string.ui_install_restart))
                }
                TextButton(onClick = { activity.task({ DownloadJobs.cancelInstall(activity, job.id) }) }) {
                    Text(stringResource(R.string.ui_dl_cancel))
                }
            } else if (job.command != "cancel" && problem) {
                TextButton(onClick = { activity.task({ DownloadJobs.resume(activity, job.id) }) }) {
                    Text(stringResource(R.string.ui_dl_retry))
                }
                TextButton(onClick = { activity.task({ DownloadJobs.discardPaused(activity, job.id) }) }) {
                    Text(stringResource(R.string.ui_dl_cancel))
                }
            }
        }
    }
}

@Composable
private fun downloadText(job: AppDownload): String {
    job.install?.let { return it }
    if (job.command.isNotEmpty() && !job.finished) {
        return stringResource(if (job.command == "pause") R.string.ui_dl_pausing else R.string.ui_dl_cancelling)
    }
    return when (job.state) {
        WorkInfo.State.RUNNING ->
            if (job.size > 0) {
                stringResource(R.string.ui_dl_progress, displaySize(job.bytes), displaySize(job.size))
            } else {
                stringResource(R.string.ui_dl_running)
            }
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> stringResource(R.string.ui_dl_waiting)
        WorkInfo.State.CANCELLED -> stringResource(R.string.ui_dl_cancelled)
        WorkInfo.State.FAILED -> stringResource(R.string.ui_dl_failed)
        WorkInfo.State.SUCCEEDED -> job.outcome.ifEmpty { stringResource(R.string.ui_dl_done) }
    }
}

/** 出すかどうか・ボタンが要るかどうか。 */
object DownloadsPolicy {
    // 1.3.0 までは「確認画面で取り消した」も番号付きの失敗として残していた（Android の 3 番）。
    private const val LEGACY_ABORTED = "（3）"

    /** 再開・取消のボタンが要る結果（失敗・一時停止・許可・空き容量・規約の同意）。自分で取り消したものは要らない。 */
    fun needsAction(outcome: String): Boolean =
        !outcome.endsWith(LEGACY_ABORTED) &&
            (
                outcome == Words.get(R.string.ui_dl_pause) ||
                    listOf(R.string.ui_dl_word_failed, R.string.ui_dl_word_permission, R.string.ui_dl_word_storage)
                        .any { outcome.contains(Words.get(it)) } ||
                    outcome in
                    setOf(
                        DownloadJobs.CONSENT_MESSAGE,
                        DownloadJobs.SIGNOFF_MESSAGE,
                        Words.get(R.string.ui_install_stopped),
                        PlayProtectGuide.BLOCKED,
                        Words.get(R.string.ui_install_lost),
                    )
            )

    fun visible(
        finished: Boolean,
        command: String,
        outcome: String,
    ): Boolean =
        !finished ||
            (
                command != "cancel" &&
                    (
                        needsAction(outcome) ||
                            outcome == Words.get(R.string.ui_dl_installing) ||
                            outcome == Words.get(R.string.ui_dl_confirming)
                    )
            )

    /** このアプリの行に出す 1 件。動いているものが先。もう最新版が入っていれば、前の失敗は出さない。 */
    fun pick(
        jobs: List<AppDownload>,
        entry: LibraryEntry,
    ): AppDownload? {
        val own = jobs.filter { !it.target.self && it.target.packageName == entry.detail.android_package }
        return own.firstOrNull { !it.finished }
            ?: own.firstOrNull { it.installing }
            ?: own.firstOrNull().takeIf { entry.state != AppState.OPEN }
    }
}
