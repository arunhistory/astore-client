package com.arunhistory.store

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType

/**
 * メールアドレスの変更。本人確認（2 段階がオンなら認証アプリ、オフならメールのコード）のあと、
 * 新しいアドレスに確認のメールを送る。メールのリンクを開いたときに切り替わる（それまでは今のまま）。
 */
@Composable
internal fun EmailForm(
    form: AccountEditor,
    me: Me,
) {
    var email by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf<String?>(null) }
    val done = sent
    if (done != null) {
        Text(stringResource(R.string.ui_email_sent, done))
        Text(
            stringResource(R.string.ui_email_sent_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Text(stringResource(R.string.ui_email_current, me.email))
    OutlinedTextField(
        email,
        { email = it.trim().take(254) },
        label = { Text(stringResource(R.string.ui_email_new)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    val valid = AuthPolicy.email(email) && !email.equals(me.email, ignoreCase = true)
    AccountSubmit(form, valid, R.string.ui_email_send) {
        val value = email
        form.execute({ requestEmail(value) }) { sent = value }
    }
    Text(
        stringResource(R.string.ui_email_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
