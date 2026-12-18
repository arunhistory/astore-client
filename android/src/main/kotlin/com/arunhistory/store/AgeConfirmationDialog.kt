package com.arunhistory.store

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun AgeConfirmationDialog(
    decision: AgeConfirmation,
    rating: String,
    birth: String?,
    actionLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Boolean) -> Unit,
) {
    val adult = decision == AgeConfirmation.ADULT
    var checked by remember(decision, birth) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("年齢の確認") },
        text = {
            Column {
                if (adult) {
                    Text("登録した生年月日：${birth.orEmpty()}")
                    Text("偽りがあった場合、アカウントを停止することがあります。")
                    Text("未成年者が年齢を偽って購入した場合は取り消しができないことがあります。")
                    Row {
                        Checkbox(checked, { checked = it })
                        Text("生年月日に偽りはありません")
                    }
                } else {
                    Text("この製品は${rating}歳以上向けです。")
                    Text("内容を確認してから進んでください。")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !adult || checked,
                onClick = { onConfirm(decision == AgeConfirmation.WARNING, adult) },
            ) { Text(actionLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("キャンセル") }
        },
    )
}
