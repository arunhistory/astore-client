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
                if (!info.state.isFinished) {
                    TextButton(onClick = {
                        activity.task({
                            manager.cancelWorkById(info.id).result.get()
                            DownloadJobs.file(activity, release).delete()
                        })
                    }) { Text("取消") }
                }
            }
        }
    }
}
