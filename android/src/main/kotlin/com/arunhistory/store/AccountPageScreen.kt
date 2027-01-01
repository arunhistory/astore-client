package com.arunhistory.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * アカウントのページ（ポップアップではない普通の画面）。一覧から項目を開き、左上の「←」で一覧へ戻る。
 * 本人確認は、確認が要る項目を初めて開いたときだけ（[ReauthWindow]）。
 */
@Composable
fun AccountScreen(activity: MainActivity) {
    val state = activity.state
    val me = state.me
    if (me == null) {
        LaunchedEffect(Unit) { state.screen = Screen.LOGIN }
        return
    }
    val app = activity.application as StoreApplication
    val scope = rememberCoroutineScope()
    var editor by remember(me.id) { mutableStateOf<AccountEditor?>(null) }
    LaunchedEffect(me.id) {
        val id = withContext(Dispatchers.IO) { app.vault.identity() }
        if (id == null || activity.state.me?.id != me.id) {
            state.screen = Screen.SETTINGS
        } else {
            editor =
                AccountEditor(activity, scope, me.id, AccountApi(app.api, id), state.accountPageState) {
                    state.screen = Screen.SETTINGS
                }.also { state.accountEditor = it }
        }
    }
    // 画面の撮影は止めない（オーナー判断：ストアの画面は撮られても問題ない）。
    DisposableEffect(Unit) {
        onDispose { state.accountEditor = null }
    }
    val form = editor ?: return
    BackHandler(form.page != AccountPage.MENU) { form.back() }
    key(form.page, form.verified, form.forceCheck) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (form.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (form.message.isNotBlank()) {
                val colors = MaterialTheme.colorScheme
                Text(form.message, color = if (form.error) colors.error else colors.onSurface)
            }
            AccountContent(form, me) { AccountHome(form, me) }
        }
    }
}

/** アカウントの一覧。項目ごとに今の状態を下に出す（Google アカウントと同じ形）。 */
@Composable
private fun AccountHome(
    form: AccountEditor,
    me: Me,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Avatar(me.display_name, 72.dp)
        Text(me.display_name, style = MaterialTheme.typography.titleLarge)
        Text(me.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val enabled = !form.busy
    if (me.status == "suspended") {
        Text(stringResource(R.string.ui_acc_suspended))
        GroupCard {
            NavRow(Icons.Default.MailOutline, stringResource(R.string.ui_acc_support), enabled = enabled) {
                form.go(AccountPage.SUPPORT)
            }
        }
        return
    }
    GroupCard(stringResource(R.string.ui_acc_section_profile)) {
        NavRow(Icons.Default.Email, stringResource(R.string.ui_acc_email), me.email, enabled = enabled) {
            form.go(AccountPage.EMAIL)
        }
        if (me.settings != null) {
            GroupDivider()
            NavRow(
                Icons.Default.Notifications,
                stringResource(R.string.account_prefs),
                stringResource(R.string.ui_acc_prefs_desc),
                enabled = enabled,
            ) { form.go(AccountPage.CHOICES) }
        }
    }
    GroupCard(stringResource(R.string.ui_acc_section_security)) {
        val password =
            stringResource(if (me.has_password) R.string.ui_acc_password_set else R.string.ui_acc_password_none)
        NavRow(Icons.Default.Lock, stringResource(R.string.ui_acc_password), password, enabled = enabled) {
            form.go(AccountPage.PASSWORD)
        }
        GroupDivider()
        NavRow(
            Icons.Default.Info,
            stringResource(R.string.ui_acc_question),
            stringResource(R.string.ui_acc_question_desc),
            enabled = enabled,
        ) { form.go(AccountPage.QUESTION) }
        GroupDivider()
        NavRow(
            Icons.Default.Phone,
            stringResource(R.string.ui_acc_2fa),
            stringResource(if (me.two_factor) R.string.ui_on else R.string.ui_off),
            enabled = enabled,
        ) { form.go(if (me.two_factor) AccountPage.DISABLE else AccountPage.ENABLE) }
        if (me.two_factor) {
            GroupDivider()
            NavRow(
                Icons.Default.Refresh,
                stringResource(R.string.ui_acc_codes),
                stringResource(R.string.ui_acc_codes_left, me.recovery_remaining),
                enabled = enabled,
            ) { form.go(AccountPage.REPLACE) }
        }
        GroupDivider()
        NavRow(
            Icons.Default.Face,
            stringResource(R.string.ui_acc_passkeys),
            stringResource(R.string.ui_acc_passkeys_desc),
            enabled = enabled,
        ) { form.go(AccountPage.PASSKEYS) }
        GroupDivider()
        NavRow(
            Icons.Default.Send,
            stringResource(R.string.ui_acc_remote),
            stringResource(R.string.ui_acc_remote_desc),
            enabled = enabled,
        ) { form.go(AccountPage.REMOTE) }
        if (me.google_linked) {
            GroupDivider()
            NavRow(Icons.Default.AccountBox, stringResource(R.string.ui_acc_google), enabled = false) {}
        }
    }
    GroupCard(stringResource(R.string.ui_acc_section_payment)) {
        NavRow(
            Icons.Default.Place,
            stringResource(R.string.ui_acc_billing),
            stringResource(R.string.ui_acc_billing_desc),
            enabled = enabled,
        ) { form.go(AccountPage.BILLING) }
        GroupDivider()
        NavRow(Icons.Default.ShoppingCart, stringResource(R.string.ui_acc_cards), enabled = enabled) {
            form.go(AccountPage.CARDS)
        }
        GroupDivider()
        NavRow(
            Icons.Default.DateRange,
            stringResource(R.string.sub_title),
            stringResource(R.string.sub_desc),
            enabled = enabled,
        ) { form.go(AccountPage.SUBSCRIPTIONS) }
    }
    GroupCard(stringResource(R.string.ui_acc_section_family)) {
        NavRow(
            Icons.Default.Favorite,
            stringResource(R.string.ui_acc_family),
            stringResource(R.string.ui_acc_family_desc),
            enabled = enabled,
        ) { form.go(AccountPage.FAMILY) }
    }
    GroupCard(stringResource(R.string.ui_acc_section_data)) {
        NavRow(Icons.Default.Build, stringResource(R.string.ui_acc_export), enabled = enabled) {
            form.go(AccountPage.EXPORT)
        }
        GroupDivider()
        NavRow(Icons.Default.Star, stringResource(R.string.ui_acc_support), enabled = enabled) {
            form.go(AccountPage.SUPPORT)
        }
        GroupDivider()
        NavRow(Icons.Default.Delete, stringResource(R.string.ui_acc_delete), enabled = enabled, danger = true) {
            form.go(AccountPage.DELETE)
        }
    }
}
