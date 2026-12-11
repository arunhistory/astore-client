package com.arunhistory.store

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager

@Composable
fun DownloadsScreen(activity: MainActivity) {
    val manager = remember { WorkManager.getInstance(activity) }
    val work by manager.getWorkInfosForUniqueWorkFlow(DownloadJobs.CHAIN)
        .collectAsState(initial = emptyList())
    Text("ダウンロード", style = MaterialTheme.typography.titleLarge)
    work.forEach { info ->
        val release = info.tags.firstOrNull { it.startsWith("release:") }?.substringAfter(":")
            ?: return@forEach
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(release)
                val size = info.progress.getLong("size", 0)
                val bytes = info.progress.getLong("bytes", 0)
                if (size > 0) LinearProgressIndicator(progress = { bytes.toFloat() / size })
                Text(when (info.state) {
                    WorkInfo.State.RUNNING -> "進行中"
                    WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> "待ち"
                    WorkInfo.State.CANCELLED -> "取消"
                    WorkInfo.State.FAILED -> "失敗"
                    WorkInfo.State.SUCCEEDED -> info.outputData.getString("message") ?: "終了"
                })
                val outcome = info.outputData.getString("message").orEmpty()
                if (!info.state.isFinished) {
                    Row {
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.control(activity, info.id, "pause") })
                        }) { Text("一時停止") }
                        TextButton(onClick = {
                            activity.task({ DownloadJobs.control(activity, info.id, "cancel") })
                        }) { Text("取消") }
                    }
                } else if (outcome == "一時停止" || outcome.contains("失敗") ||
                    outcome.contains("許可") || outcome.contains("容量")
                ) {
                    TextButton(onClick = {
                        activity.task({ DownloadJobs.resume(activity, info.id) })
                    }) { Text("再開") }
                }
            }
        }
    }
}
