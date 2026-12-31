package com.arunhistory.store

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

object InitialPassword {
    const val PURPOSE = "initial_password"

    /** この誤りのときは続けられないので、ログイン画面からやり直す。 */
    fun restart(code: String?): Boolean = code in setOf("challenge_expired", "challenge_mismatch", "initial_password_expired")

    /** 空欄と今のアドレスは申し込まない。null は形の誤り。 */
    fun newEmail(
        value: String,
        current: String,
    ): String? {
        val next = value.trim()
        return when {
            next.isEmpty() || next.equals(current.trim(), ignoreCase = true) -> ""
            AuthPolicy.email(next) -> next
            else -> null
        }
    }
}

/** 初回パスワードで入ったあと、自分のパスワードを決める。決め終わるまでログインにならない。 */
@Composable
fun InitialPasswordScreen(activity: MainActivity) {
    val flow = activity.authFlow
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val next = InitialPassword.newEmail(address, flow.email)
    Text(stringResource(R.string.initial_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.initial_lead))
    PasswordField(password, { password = it }, stringResource(R.string.initial_new))
    PasswordField(confirmation, { confirmation = it }, stringResource(R.string.initial_confirm))
    Text(AuthPolicy.newPasswordHint(password, confirmation))
    Text(stringResource(R.string.initial_email_lead), style = MaterialTheme.typography.titleMedium)
    EmailField(address) { address = it.take(254) }
    if (next == null) Text(stringResource(R.string.initial_email_bad), color = MaterialTheme.colorScheme.error)
    Text(
        stringResource(R.string.initial_email_note, flow.email),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(
        onClick = { flow.setInitialPassword(password, confirmation, next.orEmpty()) },
        enabled = !flow.busy && next != null && AuthPolicy.password(password) && password == confirmation,
    ) { Text(stringResource(R.string.initial_submit)) }
}
