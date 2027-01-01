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
import androidx.compose.runtime.MutableState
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
    SUBSCRIPTIONS(R.string.sub_title),
    EMAIL(R.string.ui_acc_email_change),
}

internal class AccountEditor(
    val activity: MainActivity,
    private val scope: CoroutineScope,
    private val owner: String,
    val api: AccountApi,
    pageState: MutableState<AccountPage>,
    private val close: () -> Unit = {},
) {
    /** 本人確認のパスワードを忘れたとき：画面を閉じ、メールのコードでパスワードを作り直す流れへ。 */
    fun forgotPassword(email: String) {
        if (busy) return
        close()
        activity.authFlow.openResetFor(email)
    }

    var page by pageState

    /**
     * 本人確認が通っているか。1 回通ったら期限（[ReauthWindow]）までは、どの項目を開いても聞き直さない。
     * 期限はアプリ全体で 1 つ（サーバーもセッションごとに 1 つ）。
     */
    var verified: Boolean
        get() = ReauthWindow.valid(activity.state.reauthUntil, System.currentTimeMillis())
        set(value) {
            activity.state.reauthUntil = if (value) ReauthWindow.until(System.currentTimeMillis()) else 0L
            if (value) forceCheck = false
        }

    /** 本人確認の要らない項目でも、サーバーが確認を求めたら確認の欄を出す。 */
    var forceCheck by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")
    var codes by mutableStateOf(emptyList<String>())
    var error by mutableStateOf(false)

    fun go(target: AccountPage) {
        if (busy) return
        if (page == AccountPage.SUPPORT && target != AccountPage.SUPPORT) activity.state.inquiry = null
        message = ""
        forceCheck = false
        codes = emptyList()
        page = target
    }

    /** 左上の「←」。項目の中なら一覧へ戻して true。一覧なら false（呼んだ側がページを閉じる）。 */
    fun back(): Boolean {
        if (busy || page == AccountPage.CODES) return true
        if (page == AccountPage.MENU) return false
        go(AccountPage.MENU)
        return true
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
                            forceCheck = true
                            R.string.account_expired
                        }
                        "secret_question_required" -> R.string.account_setup_first
                        "totp_locked" -> R.string.account_locked
                        else -> SubscriptionRules.error(failure.code)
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
        message = activity.getString(text)
        activity.refreshAccount()
    }

    fun updated(me: Me) {
        activity.state.me = me
        page = AccountPage.MENU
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
            editor = AccountEditor(activity, scope, me.id, AccountApi(app.api, id), mutableStateOf(initial), close)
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
                    AccountContent(form, me) {
                        // ポップアップで項目を 1 つ済ませたあと：結果の文だけ出して閉じてもらう。
                    }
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
internal fun AccountContent(
    form: AccountEditor,
    me: Me,
    menu: @Composable () -> Unit,
) {
    val needsCheck =
        when (form.page) {
            AccountPage.ENABLE, AccountPage.DISABLE, AccountPage.REPLACE, AccountPage.BILLING,
            AccountPage.EXPORT, AccountPage.DELETE, AccountPage.EMAIL,
            -> true
            AccountPage.QUESTION, AccountPage.PASSWORD -> !me.has_password
            else -> false
        }
    if ((needsCheck || form.forceCheck) && !form.verified) {
        VerifyAccount(form, me)
        return
    }
    when (form.page) {
        AccountPage.MENU -> menu()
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
        AccountPage.SUBSCRIPTIONS -> SubscriptionsForm(form)
        AccountPage.EMAIL -> EmailForm(form, me)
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
