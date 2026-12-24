package com.arunhistory.store

import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun PreferencesForm(
    form: AccountEditor,
    me: Me,
    prefs: NotificationSettings,
) {
    var inbox by remember { mutableStateOf(prefs.promo_inbox.takeIf { prefs.promo_inbox_asked }) }
    var report by remember {
        mutableStateOf(prefs.crash_reports.takeIf { prefs.crash_reports_asked })
    }
    var email by remember { mutableStateOf(prefs.marketing_email) }
    if (!prefs.needsChoice || !prefs.promo_inbox_asked) {
        ExplicitChoice(R.string.promo_choice, inbox, !form.busy) { inbox = it }
    }
    if (!prefs.needsChoice || !prefs.crash_reports_asked) {
        ExplicitChoice(R.string.crash_choice, report, !form.busy) { report = it }
    }
    if (!prefs.needsChoice) {
        ExplicitChoice(R.string.account_marketing, email, !form.busy) { email = it }
    }
    val changes =
        if (inbox == null || report == null) emptyMap() else prefs.changes(inbox, report, email)
    AccountSubmit(form, changes.isNotEmpty()) {
        val updated =
            prefs.copy(
                marketing_email = email,
                promo_inbox = inbox == true,
                promo_inbox_asked = true,
                crash_reports = report == true,
                crash_reports_asked = true,
            )
        form.execute({ settings(changes) }) {
            form.updated(me.copy(settings = updated, marketing_email = updated.marketing_email))
        }
    }
}

@Composable
internal fun VerifyAccount(
    form: AccountEditor,
    me: Me,
) {
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf<NativeChallenge?>(null) }
    val pending = reply
    Text(stringResource(R.string.account_check))
    if (pending == null) {
        if (me.has_password) {
            PasswordField(password, { password = it }, stringResource(R.string.account_current))
        }
        AccountSubmit(form, !me.has_password || password.isNotEmpty(), R.string.account_next) {
            val value = password
            password = ""
            form.execute({ start(value) }) { reply = it }
        }
        if (me.has_password) ForgotPassword(form, me)
    } else {
        val factor = pending.method == "totp"
        val label = if (factor) R.string.auth_factor_code else R.string.account_email_code
        FactorField(code, label) { code = it }
        val valid = if (factor) AuthPolicy.factor(code) else AuthPolicy.code(code)
        AccountSubmit(form, valid, R.string.account_check) {
            val value = code
            code = ""
            form.execute({ confirm(pending.challenge_id, value) }) { form.verified = true }
        }
        TextButton(onClick = { reply = null }, enabled = !form.busy) {
            Text(stringResource(R.string.account_cancel))
        }
    }
}

@Composable
internal fun QuestionForm(
    form: AccountEditor,
    me: Me,
) {
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var current by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        form.execute({ this.question() }) {
            question = it
            ready = true
        }
    }
    if (!ready) return
    QuestionFields(question, answer, { question = it }, { answer = it })
    if (me.has_password) {
        PasswordField(current, { current = it }, stringResource(R.string.account_current))
    }
    val valid =
        AuthPolicy.questionValid(question, answer) && (!me.has_password || current.isNotEmpty())
    AccountSubmit(form, valid) {
        val q = question
        val a = answer
        val p = current
        current = ""
        answer = ""
        form.execute({ saveQuestion(q, a, p) }) { form.updated(me) }
    }
}

@Composable
internal fun PasswordForm(
    form: AccountEditor,
    me: Me,
) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    if (me.has_password) {
        PasswordField(current, { current = it }, stringResource(R.string.account_current))
    }
    PasswordField(next, { next = it }, stringResource(R.string.account_new))
    PasswordField(repeat, { repeat = it }, stringResource(R.string.account_repeat))
    Text(AuthPolicy.newPasswordHint(next, repeat))
    val valid =
        AuthPolicy.password(next) && next == repeat && (!me.has_password || current.isNotEmpty())
    AccountSubmit(form, valid) {
        val old = current
        val value = next
        current = ""
        next = ""
        repeat = ""
        form.execute({ password(old, value) }) { form.updated(me.copy(has_password = true)) }
    }
    if (me.has_password) ForgotPassword(form, me)
}

@Composable
private fun ForgotPassword(
    form: AccountEditor,
    me: Me,
) {
    TextButton(onClick = { form.forgotPassword(me.email) }, enabled = !form.busy) {
        Text(stringResource(R.string.account_forgot))
    }
}

@Composable
private fun AddressField(
    value: String,
    label: Int,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        label = { Text(stringResource(label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun BillingForm(
    form: AccountEditor,
    me: Me,
) {
    var address by remember { mutableStateOf(PostalAddress()) }
    var ready by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        form.execute({ this.address() }) {
            saved = it != null
            address = it ?: PostalAddress()
            ready = true
        }
    }
    if (!ready) return
    if (remove) {
        Text(stringResource(R.string.account_confirm_delete))
        AccountSubmit(form, true, R.string.account_delete_billing) {
            form.execute({ saveAddress(null) }) { form.updated(me) }
        }
        TextButton(onClick = { remove = false }, enabled = !form.busy) {
            Text(stringResource(R.string.account_cancel))
        }
        return
    }
    AddressField(address.name, R.string.account_name) { address = address.copy(name = it) }
    AddressField(address.postal_code, R.string.account_postal) {
        address = address.copy(postal_code = it.replace("-", ""))
    }
    AddressField(address.prefecture, R.string.account_prefecture) {
        address = address.copy(prefecture = it)
    }
    AddressField(address.address1, R.string.account_street) { address = address.copy(address1 = it) }
    AddressField(address.address2, R.string.account_building) { address = address.copy(address2 = it) }
    AccountSubmit(form, address.complete) {
        val input = address
        form.execute({ saveAddress(input) }) { form.updated(me) }
    }
    if (saved) {
        TextButton(onClick = { remove = true }, enabled = !form.busy) {
            Text(stringResource(R.string.account_delete_billing))
        }
    }
}

@Suppress("DEPRECATION")
@Composable
internal fun RemoteForm(
    form: AccountEditor,
    me: Me,
) {
    val activity = form.activity
    var current by remember { mutableStateOf<AccountDevice?>(null) }
    var code by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            unlocked = it.resultCode == Activity.RESULT_OK
        }
    LaunchedEffect(Unit) { form.execute({ currentDevice() }) { current = it } }
    val device = current ?: return
    val enable = !device.remote_install_enabled
    if (enable) {
        Text(stringResource(R.string.account_remote_notice))
        if (!unlocked) {
            Text(stringResource(R.string.account_unlock))
            val manager = activity.getSystemService(KeyguardManager::class.java)
            val available = me.two_factor && manager?.isDeviceSecure == true
            AccountSubmit(form, available, R.string.account_unlock_action) {
                val title = activity.getString(R.string.account_remote)
                val intent = manager?.createConfirmDeviceCredentialIntent(title, null)
                if (intent != null) {
                    runCatching { launcher.launch(intent) }.onFailure {
                        form.message = activity.getString(R.string.account_failed)
                    }
                }
            }
            return
        }
        FactorField(code, R.string.account_totp) { code = it }
    } else {
        Text(stringResource(R.string.account_stop_notice))
    }
    val label = if (enable) R.string.account_start_receive else R.string.account_stop_receive
    AccountSubmit(form, !enable || (unlocked && AuthPolicy.code(code)), label) {
        val value = code
        code = ""
        unlocked = false
        form.execute({ remote(device, enable, value) }) {
            InboxJobs.periodic(activity, enable)
            form.updated(me)
        }
    }
}
