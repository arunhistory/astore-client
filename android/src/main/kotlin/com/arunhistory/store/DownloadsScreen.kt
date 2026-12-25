package com.arunhistory.store

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager

@Composable
fun DownloadsScreen(activity: MainActivity) {
    val manager = remember { WorkManager.getInstance(activity) }
    val work by manager.getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN)
        .collectAsState(initial = emptyList())
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val prefs = DownloadJobs.prefs(activity)
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                revision++
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val currentRevision = revision
    // 終わった作業の記録（「最新版です」など）は出さない。動いているものと、手当てが要るものだけ。
    val shown =
        work.filter { info ->
            info.tags.any { it.startsWith("release:") } &&
                DownloadsPolicy.visible(
                    info.state.isFinished,
                    DownloadJobs.command(activity, info.id),
                    DownloadJobs.installationStatus(activity, info.id) ?: info.outputData.getString("message").orEmpty(),
                )
        }
    if (shown.isEmpty()) EmptyNote(stringResource(R.string.ui_dl_empty))
    shown.forEach { info ->
        val release =
            info.tags.firstOrNull { it.startsWith("release:") }?.substringAfter(":")
                ?: return@forEach
        val installStatus =
            remember(info.id, currentRevision) {
                DownloadJobs.installationStatus(activity, info.id)
            }
        val command =
            remember(info.id, currentRevision) {
                DownloadJobs.command(activity, info.id)
            }
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(DownloadJobs.displayName(activity, info.id) ?: release)
                val size = info.progress.getLong("size", 0)
                val bytes = info.progress.getLong("bytes", 0)
                if (size > 0) LinearProgressIndicator(progress = { bytes.toFloat() / size })
                Text(
                    if (command == "cancel" && info.state.isFinished) {
                        "取消"
                    } else {
                        installStatus ?: if (command.isNotEmpty() && !info.state.isFinished) {
                            if (command == "pause") "一時停止中" else "取消中"
                        } else {
                            when (info.state) {
                                WorkInfo.State.RUNNING -> "進行中"
                                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> "待ち"
                                WorkInfo.State.CANCELLED -> "取消"
                                WorkInfo.State.FAILED -> "失敗"
                                WorkInfo.State.SUCCEEDED -> info.outputData.getString("message") ?: "終了"
                            }
                        }
                    },
                )
                val outcome = installStatus ?: info.outputData.getString("message").orEmpty()
                if (!info.state.isFinished && installStatus == null && command.isEmpty()) {
                    Row {
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.control(activity, info.id, "pause") })
                        }) { Text("一時停止") }
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.control(activity, info.id, "cancel") })
                        }) { Text("取消") }
                    }
                } else if (command != "cancel" && DownloadsPolicy.needsAction(outcome)) {
                    Row {
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.resume(activity, info.id) })
                        }) { Text("再開") }
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.discardPaused(activity, info.id) })
                        }) { Text("取消") }
                    }
                }
            }
        }
    }
}

/** ダウンロード画面に出すかどうか。 */
object DownloadsPolicy {
    /** 再開・取消のボタンが要る結果（失敗・一時停止・許可・空き容量・規約の同意）。 */
    fun needsAction(outcome: String): Boolean =
        outcome == "一時停止" || outcome.contains("失敗") || outcome.contains("許可") ||
            outcome.contains("容量") || outcome == DownloadJobs.CONSENT_MESSAGE

    fun visible(
        finished: Boolean,
        command: String,
        outcome: String,
    ): Boolean = !finished || (command != "cancel" && needsAction(outcome))
}
