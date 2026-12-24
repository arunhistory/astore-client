package com.arunhistory.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class AccountPage(val title: Int) {
    MENU(R.string.account_settings),
    CHOICES(R.string.account_prefs),
    PASSWORD(R.string.account_password),
    QUESTION(R.string.account_question),
    ENABLE(R.string.account_2fa_enable),
    DISABLE(R.string.account_2fa_disable),
    REPLACE(R.string.account_reissue),
    REMOTE(R.string.account_remote),
    BILLING(R.string.account_billing),
    CODES(R.string.account_copy_codes),
    EXPORT(R.string.export_title),
    DELETE(R.string.delete_title),
    SUPPORT(R.string.support_title),
    FAMILY(R.string.family_title),
    PASSKEYS(R.string.passkey_title),
    CARDS(R.string.card_title),
}

internal class AccountEditor(
    val activity: MainActivity,
    private val scope: CoroutineScope,
    private val owner: String,
    val api: AccountApi,
    initial: AccountPage,
    private val close: () -> Unit = {},
) {
    /** 本人確認のパスワードを忘れたとき：画面を閉じ、メールのコードでパスワードを作り直す流れへ。 */
    fun forgotPassword(email: String) {
        if (busy) return
        close()
        activity.authFlow.openResetFor(email)
    }

    var page by mutableStateOf(initial)
    var verified by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")
    var codes by mutableStateOf(emptyList<String>())
    var error by mutableStateOf(false)

    fun go(target: AccountPage) {
        if (busy) return
        message = ""
        verified = false
        codes = emptyList()
        page = target
    }

    fun <T> execute(
        task: AccountApi.() -> T,
        done: (T) -> Unit,
    ) {
        if (busy || activity.state.me?.id != owner) return
        busy = true
        message = ""
        error = false
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { api.task() }
                if (activity.state.me?.id == owner) done(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ApiException) {
                error = true
                val fallback =
                    when (failure.code) {
                        "reauth_required", "strong_reauth_required", "challenge_expired" -> {
                            verified = false
                            R.string.account_expired
                        }
                        "secret_question_required" -> R.string.account_setup_first
                        "totp_locked" -> R.string.account_locked
                        else -> null
                    }
                message =
                    fallback?.let { activity.getString(it) }
                        ?: failure.message ?: activity.getString(R.string.account_failed)
            } catch (_: Exception) {
                error = true
                message = activity.getString(R.string.account_failed)
            } finally {
                busy = false
            }
        }
    }

    fun done(text: Int) {
        page = AccountPage.MENU
        verified = false
        message = activity.getString(text)
        activity.refreshAccount()
    }

    fun updated(me: Me) {
        activity.state.me = me
        page = AccountPage.MENU
        verified = false
        message = activity.getString(R.string.account_done)
    }
}

@Composable
internal fun PendingPreferences(
    activity: MainActivity,
    me: Me,
) {
    var later by remember { mutableStateOf(false) }
    if (later || me.settings?.needsChoice != true || me.status != "active") return
    if (activity.state.screen !in listOf(Screen.HOME, Screen.SETTINGS)) return
    AccountDialog(activity, me, AccountPage.CHOICES) { later = true }
}

@Composable
internal fun AccountButton(
    activity: MainActivity,
    me: Me,
) {
    var open by remember(me.id) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.account_settings)) }
    if (open) key(me.id) { AccountDialog(activity, me, AccountPage.MENU) { open = false } }
}

@Composable
internal fun AccountDialog(
    activity: MainActivity,
    me: Me,
    initial: AccountPage,
    close: () -> Unit,
) {
    val app = activity.application as StoreApplication
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf<AccountEditor?>(null) }
    LaunchedEffect(me.id) {
        val id = withContext(Dispatchers.IO) { app.vault.identity() }
        if (id == null || activity.state.me?.id != me.id) {
            close()
        } else {
            editor = AccountEditor(activity, scope, me.id, AccountApi(app.api, id), initial, close)
        }
    }
    val form = editor ?: return
    val back = {
        if (!form.busy && form.page != AccountPage.CODES) {
            if (initial != AccountPage.MENU || form.page == AccountPage.MENU) {
                close()
            } else {
                form.go(AccountPage.MENU)
            }
        }
    }
    Dialog(
        onDismissRequest = back,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
    ) {
        Surface(shape = MaterialTheme.shapes.large) {
            key(form.page, form.verified) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(form.page.title), style = MaterialTheme.typography.titleLarge)
                    if (form.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (form.message.isNotBlank()) {
                        val colors = MaterialTheme.colorScheme
                        Text(form.message, color = if (form.error) colors.error else colors.onSurface)
                    }
                    AccountContent(form, me)
                    if (form.page != AccountPage.CODES) {
                        TextButton(onClick = back, enabled = !form.busy) {
                            Text(stringResource(R.string.account_close))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountContent(
    form: AccountEditor,
    me: Me,
) {
    val needsCheck =
        when (form.page) {
            AccountPage.ENABLE, AccountPage.DISABLE, AccountPage.REPLACE, AccountPage.BILLING,
            AccountPage.EXPORT, AccountPage.DELETE,
            -> true
            AccountPage.QUESTION, AccountPage.PASSWORD -> !me.has_password
            else -> false
        }
    if (needsCheck && !form.verified) {
        VerifyAccount(form, me)
        return
    }
    when (form.page) {
        AccountPage.MENU -> {
            Text(me.display_name)
            Text(me.email)
            if (me.two_factor) Text(stringResource(R.string.account_remaining, me.recovery_remaining))
            val links =
                if (me.status == "suspended") {
                    listOf(AccountPage.SUPPORT)
                } else {
                    buildList {
                        if (me.settings != null) add(AccountPage.CHOICES)
                        add(AccountPage.QUESTION)
                        add(AccountPage.PASSWORD)
                        if (me.two_factor) {
                            add(AccountPage.DISABLE)
                            add(AccountPage.REPLACE)
                        } else {
                            add(AccountPage.ENABLE)
                        }
                        add(AccountPage.REMOTE)
                        add(AccountPage.BILLING)
                        add(AccountPage.SUPPORT)
                        add(AccountPage.EXPORT)
                        add(AccountPage.DELETE)
                    }
                }
            links.forEach { next ->
                TextButton(enabled = !form.busy, onClick = { form.go(next) }) {
                    Text(stringResource(next.title))
                }
            }
        }
        AccountPage.CHOICES -> me.settings?.let { PreferencesForm(form, me, it) }
        AccountPage.QUESTION -> QuestionForm(form, me)
        AccountPage.PASSWORD -> PasswordForm(form, me)
        AccountPage.BILLING -> BillingForm(form, me)
        AccountPage.REMOTE -> RemoteForm(form, me)
        AccountPage.CODES -> BackupCodes(form)
        AccountPage.EXPORT -> ExportForm(form)
        AccountPage.DELETE -> DeleteForm(form, me)
        AccountPage.SUPPORT -> SupportForm(form, me)
        AccountPage.FAMILY -> FamilyForm(form, me)
        AccountPage.PASSKEYS -> PasskeyForm(form, me)
        AccountPage.CARDS -> CardsForm(form)
        else -> FactorForm(form, me)
    }
}

@Composable
internal fun AccountSubmit(
    form: AccountEditor,
    enabled: Boolean,
    label: Int = R.string.account_save,
    action: () -> Unit,
) {
    Button(onClick = action, enabled = !form.busy && enabled) { Text(stringResource(label)) }
}
