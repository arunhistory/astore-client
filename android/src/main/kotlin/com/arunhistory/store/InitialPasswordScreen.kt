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
}

/** 初回パスワードで入ったあと、自分のパスワードを決める。決め終わるまでログインにならない。 */
@Composable
fun InitialPasswordScreen(activity: MainActivity) {
    val flow = activity.authFlow
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Text(stringResource(R.string.initial_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.initial_lead))
    PasswordField(password, { password = it }, stringResource(R.string.initial_new))
    PasswordField(confirmation, { confirmation = it }, stringResource(R.string.initial_confirm))
    Text(AuthPolicy.newPasswordHint(password, confirmation))
    Button(
        onClick = { flow.setInitialPassword(password, confirmation) },
        enabled = !flow.busy && AuthPolicy.password(password) && password == confirmation,
    ) { Text(stringResource(R.string.initial_submit)) }
}
