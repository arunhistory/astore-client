package com.arunhistory.store

import android.os.SystemClock
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.delay

@Composable
internal fun EmailField(
    value: String,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        label = { Text("メールアドレス") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun PasswordField(
    value: String,
    change: (String) -> Unit,
    label: String = "パスワード",
) {
    OutlinedTextField(
        value,
        change,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun LoginScreen(activity: MainActivity) {
    val flow = activity.authFlow
    Text("ログイン", style = MaterialTheme.typography.titleLarge)
    EmailField(flow.email) { flow.email = it }
    PasswordField(flow.password, { flow.password = it })
    Button(onClick = flow::login, enabled = !flow.busy && flow.email.isNotBlank() && flow.password.isNotEmpty()) {
        Text("ログイン")
    }
    TextButton(onClick = flow::openSignup, enabled = !flow.busy && activity.state.config?.signup_enabled == true) {
        Text("新規登録")
    }
    TextButton(onClick = flow::openReset, enabled = !flow.busy) { Text("パスワードを忘れた") }
    TextButton(onClick = flow::passkeyLogin, enabled = !flow.busy) { Text(stringResource(R.string.passkey_login)) }
}

@Composable
fun CodeScreen(activity: MainActivity) {
    val flow = activity.authFlow
    Text("確認コード", style = MaterialTheme.typography.titleLarge)
    Text(
        when (flow.purpose) {
            CodePurpose.TOTP -> stringResource(R.string.auth_factor_title)
            CodePurpose.NEW_DEVICE -> "新しい端末からのログイン"
            CodePurpose.VERIFY_EMAIL -> "メールアドレスの確認"
            CodePurpose.RESET -> "パスワードの再設定"
        },
    )
    val totp = flow.purpose == CodePurpose.TOTP
    if (flow.hint.isNotEmpty()) Text(flow.hint)
    OutlinedTextField(
        flow.code,
        { flow.code = it.filter { c -> c in '0'..'9' }.take(if (totp) 8 else 6) },
        label = {
            Text(if (totp) stringResource(R.string.auth_factor_code) else "6桁の確認コード")
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    flow.remaining?.let { Text("残り${it}回") }
    Button(onClick = flow::confirmCode, enabled = !flow.busy && flow.validCode) {
        Text("確認する")
    }
    if (totp) return
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(flow.sentAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val seconds = if (flow.sentAt == 0L) 0 else ((60_000 - (now - flow.sentAt)).coerceAtLeast(0) + 999) / 1000
    TextButton(onClick = flow::resend, enabled = !flow.busy && seconds == 0L) {
        Text(if (seconds > 0) "コードを送り直す（${seconds}秒）" else "コードを送り直す")
    }
}

@Composable
internal fun ExplicitChoice(
    title: Int,
    value: Boolean?,
    enabled: Boolean,
    choose: (Boolean) -> Unit,
) {
    Text(stringResource(title))
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (choice in listOf(true, false)) {
            val label = stringResource(if (choice) R.string.option_yes else R.string.option_no)
            TextButton(onClick = { choose(choice) }, enabled = enabled) {
                RadioButton(selected = value == choice, onClick = null, enabled = enabled)
                Text(label)
            }
        }
    }
}

@Composable
internal fun QuestionFields(
    question: String,
    answer: String,
    setQuestion: (String) -> Unit,
    setAnswer: (String) -> Unit,
) {
    Text(stringResource(R.string.secret_help))
    OutlinedTextField(
        question,
        setQuestion,
        label = { Text(stringResource(R.string.secret_question)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordField(answer, setAnswer, stringResource(R.string.secret_answer))
}

@Composable
fun SignupScreen(activity: MainActivity) {
    val flow = activity.authFlow
    Text("新規登録", style = MaterialTheme.typography.titleLarge)
    EmailField(flow.email) { flow.email = it }
    PasswordField(flow.password, { flow.password = it })
    Text(if (AuthPolicy.password(flow.password)) "パスワード：条件を満たしています" else "パスワード：10〜128文字")
    OutlinedTextField(flow.name, { flow.name = it }, label = { Text("表示名") }, singleLine = true)
    ProfileFields(flow.profile) { flow.profile = it }
    QuestionFields(flow.question, flow.answer, { flow.question = it }, { flow.answer = it })
    ExplicitChoice(R.string.promo_choice, flow.promo, !flow.busy) { flow.promo = it }
    ExplicitChoice(R.string.crash_choice, flow.crash, !flow.busy) { flow.crash = it }
    flow.consents.kinds.forEach { kind ->
        Text(LegalKinds.names.getValue(kind))
        flow.consents.views[kind]?.let { Text("版 ${it.doc.version}") }
        TextButton(onClick = { activity.openLegal(kind) }, enabled = !flow.busy) { Text("読む") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = kind in flow.consents.checked,
                onCheckedChange = { flow.checkLegal(kind, it) },
                enabled = flow.consents.online && !flow.busy,
            )
            Text("読んで同意します")
        }
    }
    if (!flow.consents.online) {
        Text("最新の規約を取得してください")
        TextButton(onClick = flow::refreshLegal, enabled = !flow.busy) { Text("再取得") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(flow.marketing, { flow.marketing = it })
        Text("お知らせメールを受け取る")
    }
    Button(
        onClick = flow::signup,
        enabled =
            !flow.busy && AuthPolicy.profileValid(flow.profile) &&
                AuthPolicy.password(flow.password) && flow.email.isNotBlank() &&
                flow.name.isNotBlank() && flow.name.codePointCount(0, flow.name.length) <= 40 &&
                flow.recoveryReady && AuthPolicy.signupIds(flow.consents) != null,
    ) { Text("登録する") }
}

@Composable
fun ResetScreen(activity: MainActivity) {
    val flow = activity.authFlow
    Text("パスワードの再設定", style = MaterialTheme.typography.titleLarge)
    if (flow.fromAccount) {
        // ログイン中のアカウントのメールに送る（書き換えさせない）。
        Text(stringResource(R.string.reset_account_mail, flow.email))
    } else {
        EmailField(flow.email) { flow.email = it }
    }
    Button(onClick = flow::requestReset, enabled = !flow.busy && flow.email.isNotBlank()) {
        Text("コードを送る")
    }
}

@Composable
fun NewPasswordScreen(activity: MainActivity) {
    val flow = activity.authFlow
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Text("新しいパスワード", style = MaterialTheme.typography.titleLarge)
    PasswordField(password, { password = it })
    PasswordField(confirmation, { confirmation = it }, "パスワード（確認）")
    Text(AuthPolicy.newPasswordHint(password, confirmation))
    Text(stringResource(R.string.reset_factor))
    PasswordField(
        flow.resetFactor,
        { flow.resetFactor = it.filter { c -> c in '0'..'9' }.take(8) },
        stringResource(R.string.auth_factor_code),
    )
    Button(
        onClick = { flow.resetPassword(password, confirmation) },
        enabled =
            !flow.busy && AuthPolicy.password(password) && password == confirmation &&
                (flow.resetFactor.isEmpty() || AuthPolicy.factor(flow.resetFactor)),
    ) { Text("再設定する") }
    TextButton(onClick = { activity.state.screen = Screen.CODE }, enabled = !flow.busy) {
        Text("確認コードを入力し直す")
    }
}

@Composable
fun ProfileScreen(activity: MainActivity) {
    val flow = activity.authFlow
    Text("プロフィールを入力してください", style = MaterialTheme.typography.titleLarge)
    ProfileFields(flow.profile) { flow.profile = it }
    Button(onClick = flow::submitProfile, enabled = !flow.busy && AuthPolicy.profileValid(flow.profile)) {
        Text("保存する")
    }
}
