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
        title = { Text(Words.get(R.string.w_age_confirmation_dialog_1)) },
        text = {
            Column {
                if (adult) {
                    Text(Words.get(R.string.w_age_confirmation_dialog_2, birth.orEmpty()))
                    Text(Words.get(R.string.w_age_confirmation_dialog_3))
                    Text(Words.get(R.string.w_age_confirmation_dialog_4))
                    Row {
                        Checkbox(checked, { checked = it })
                        Text(Words.get(R.string.w_age_confirmation_dialog_5))
                    }
                } else {
                    Text(Words.get(R.string.w_age_confirmation_dialog_6, rating))
                    Text(Words.get(R.string.w_age_confirmation_dialog_7))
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
            TextButton(onClick = onDismiss) { Text(Words.get(R.string.account_cancel)) }
        },
    )
}
