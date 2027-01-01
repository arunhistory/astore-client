package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** ストア自身の新しい版の知らせと「今すぐ更新」。押さなくても、アプリを閉じたときに入る。 */
@Composable
internal fun SelfUpdateNotice(activity: MainActivity) {
    val latest = activity.state.selfUpdate ?: return
    Notice(
        stringResource(R.string.ui_self_available, latest.version_name),
        stringResource(R.string.ui_self_now),
        activity::updateSelf,
    )
}

/** ストア自身の更新の進み具合。動いているか、手当てが要るときだけ出す。 */
@Composable
internal fun SelfUpdateProgress(
    activity: MainActivity,
    downloads: List<AppDownload>,
) {
    downloads.filter { it.target.self }.forEach { job ->
        GroupCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.ui_dl_self, stringResource(R.string.app_name)), style = MaterialTheme.typography.titleSmall)
                DownloadLine(activity, job)
            }
        }
    }
}
