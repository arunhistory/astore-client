package com.arunhistory.penace.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.time.Instant

private enum class AccountPage { HOME, PROFILE, DEVICES, SECURITY, DATA, SUPPORT, DELETE }

@Composable
fun AccountScreen(store: Store) {
    val me = store.me
    if (me == null) {
        SignIn(store)
        return
    }
    if (me.profile_required) {
        ProfileForm(store)
        return
    }
    if (!me.email_verified) {
        VerifyEmail(store, me)
        return
    }
    var page by remember(me.id) { mutableStateOf(AccountPage.HOME) }
    if (page != AccountPage.HOME) {
        TextButton(onClick = { page = AccountPage.HOME }) { Text(t("launcher.account.back")) }
    }
    val features = remember { FeatureApi(store.api) }
    Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (me.consent_required.isNotEmpty()) ConsentBanner(store, me)
        when (page) {
            AccountPage.HOME -> AccountHome(store, me) { page = it }
            AccountPage.PROFILE -> ProfilePage(store, me, features)
            AccountPage.DEVICES -> DevicesPage(store, features)
            AccountPage.SECURITY -> SecurityPage(store, me, features)
            AccountPage.DATA -> DataPage(store, features)
            AccountPage.SUPPORT -> SupportPage(store, me, features)
            AccountPage.DELETE -> DeletePage(store, me, features)
        }
    }
}

@Composable
private fun NavLine(
    title: String,
    body: String?,
    click: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Lines(title, body, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
private fun AccountHome(
    store: Store,
    me: Me,
    go: (AccountPage) -> Unit,
) {
    Text(me.display_name, style = MaterialTheme.typography.headlineSmall)
    Note(me.email)
    if (me.purge_at != null) Text(t("launcher.delete.scheduled", dateText(me.purge_at)), color = MaterialTheme.colorScheme.error)
    Group(t("launcher.account.group.personal")) {
        NavLine(t("launcher.account.profile"), me.display_name) { go(AccountPage.PROFILE) }
    }
    Group(t("launcher.account.group.security")) {
        NavLine(
            t("launcher.account.security"),
            t(if (me.two_factor) "launcher.factor.on" else "launcher.factor.off"),
        ) { go(AccountPage.SECURITY) }
        GroupDivider()
        NavLine(t("launcher.account.devices"), null) { go(AccountPage.DEVICES) }
    }
    Group(t("launcher.account.group.data")) {
        NavLine(t("launcher.account.data"), null) { go(AccountPage.DATA) }
        GroupDivider()
        NavLine(t("launcher.account.support"), null) { go(AccountPage.SUPPORT) }
        GroupDivider()
        NavLine(t("launcher.account.delete"), null) { go(AccountPage.DELETE) }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = { store.task({ FeatureApi(store.api).logout() }) { store.signOutLocal() } },
    ) { Text(t("launcher.account.logout")) }
}

// ---- ログイン・登録・再設定（14） ----

private enum class Auth { LOGIN, CODE, SIGNUP, RESET, RESET_CONFIRM }

@Composable
private fun SignIn(store: Store) {
    var mode by remember { mutableStateOf(Auth.LOGIN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var challenge by remember { mutableStateOf<NativeChallenge?>(null) }
    var code by remember { mutableStateOf("") }
    Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(DrivenPolicy.text(store.config, "login.lead"), style = MaterialTheme.typography.headlineSmall)
        when (mode) {
            Auth.LOGIN -> {
                OutlinedTextField(email, {
                    email = it.trim().take(254)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.email")) }, singleLine = true)
                OutlinedTextField(password, {
                    password = it.take(128)
                }, Modifier.fillMaxWidth(), label = {
                    Text(t("launcher.auth.password"))
                }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Button(onClick = {
                    store.task({ store.auth.login(email, password) }) { r ->
                        when (r) {
                            is LoginOutcome.SignedIn -> store.signedIn(r.me)
                            is LoginOutcome.Challenge -> {
                                challenge = r.value
                                code = ""
                                mode = Auth.CODE
                            }
                        }
                    }
                }, enabled = AuthPolicy.email(email) && password.isNotEmpty() && !store.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(t("launcher.auth.login"))
                }
                Row {
                    TextButton(onClick = { mode = Auth.SIGNUP }) { Text(t("launcher.auth.signup")) }
                    TextButton(onClick = { mode = Auth.RESET }) { Text(t("launcher.auth.forgot")) }
                }
                Note(t("launcher.auth.stay"))
            }
            Auth.CODE -> {
                val c = challenge ?: return@Column
                val totp = c.purpose == "totp" || c.method == "totp"
                Text(if (totp) t("launcher.auth.code_totp") else t("launcher.auth.code_email", c.email_hint ?: email))
                OutlinedTextField(code, {
                    code = it.filter(Char::isDigit).take(8)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.code")) }, singleLine = true)
                Button(onClick = {
                    store.task({
                        if (totp) store.auth.verifyFactor(c.challenge_id, code) else store.auth.verifyLogin(c.challenge_id, code)
                    }) { store.signedIn(it) }
                }, enabled = if (totp) AuthPolicy.factor(code) else AuthPolicy.code(code), modifier = Modifier.fillMaxWidth()) {
                    Text(t("launcher.auth.confirm"))
                }
                TextButton(onClick = { mode = Auth.LOGIN }) { Text(t("launcher.action.back")) }
            }
            Auth.SIGNUP -> SignupForm(store) { mode = Auth.LOGIN }
            Auth.RESET -> {
                Text(t("launcher.auth.reset_lead"))
                OutlinedTextField(email, {
                    email = it.trim().take(254)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.email")) }, singleLine = true)
                Button(onClick = {
                    store.task({ store.auth.resetRequest(email) }) {
                        challenge = it
                        mode = Auth.RESET_CONFIRM
                    }
                }, enabled = AuthPolicy.email(email)) { Text(t("launcher.auth.send_code")) }
                TextButton(onClick = { mode = Auth.LOGIN }) { Text(t("launcher.action.back")) }
            }
            Auth.RESET_CONFIRM -> {
                val c = challenge ?: return@Column
                var next by remember { mutableStateOf("") }
                var factor by remember { mutableStateOf("") }
                Text(t("launcher.auth.code_email", c.email_hint ?: email))
                OutlinedTextField(code, {
                    code = it.filter(Char::isDigit).take(6)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.code")) }, singleLine = true)
                OutlinedTextField(next, {
                    next = it.take(128)
                }, Modifier.fillMaxWidth(), label = {
                    Text(t("launcher.auth.new_password"))
                }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Note(t("launcher.auth.password_rule"))
                OutlinedTextField(factor, {
                    factor = it.filter(Char::isDigit).take(8)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.factor_optional")) }, singleLine = true)
                Button(onClick = {
                    store.task({ store.auth.resetConfirm(c.challenge_id, code, next, factor) }) { store.signedIn(it) }
                }, enabled = AuthPolicy.code(code) && AuthPolicy.password(next) && (factor.isEmpty() || AuthPolicy.factor(factor))) {
                    Text(t("launcher.auth.reset"))
                }
            }
        }
    }
}

@Composable
private fun SignupForm(
    store: Store,
    back: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var birth by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("none") }
    var guardian by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var marketing by remember { mutableStateOf(false) }
    var crash by remember { mutableStateOf(false) }
    var docs by remember { mutableStateOf<List<LegalDoc>?>(null) }
    var agreed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<LegalDoc?>(null) }
    LaunchedEffect(Unit) { store.task({ listOf("terms", "privacy").map { store.auth.legal(it) } }) { docs = it } }
    OutlinedTextField(email, {
        email = it.trim().take(254)
    }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.email")) }, singleLine = true)
    OutlinedTextField(password, {
        password = it.take(128)
    }, Modifier.fillMaxWidth(), label = {
        Text(t("launcher.auth.password"))
    }, singleLine = true, visualTransformation = PasswordVisualTransformation())
    OutlinedTextField(confirm, {
        confirm = it.take(128)
    }, Modifier.fillMaxWidth(), label = {
        Text(t("launcher.auth.password_again"))
    }, singleLine = true, visualTransformation = PasswordVisualTransformation())
    Note(t("launcher.auth.password_rule"))
    OutlinedTextField(name, {
        name = it.take(30)
    }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.display_name")) }, singleLine = true)
    OutlinedTextField(birth, {
        birth = it.take(10)
    }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.birth")) }, placeholder = { Text("2000-01-31") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("male", "female", "other", "none").forEach {
                g ->
            FilterChip(gender == g, { gender = g }, { Text(t("launcher.gender.$g")) })
        }
    }
    val age = AuthPolicy.age(birth)
    if (age != null && age < 18) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(guardian, { guardian = it })
            Text(t("launcher.auth.guardian"))
        }
    }
    OutlinedTextField(question, {
        question = it.take(60)
    }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.question")) }, singleLine = true)
    OutlinedTextField(
        answer,
        { answer = it.take(60) },
        Modifier.fillMaxWidth(),
        label = { Text(t("launcher.auth.answer")) },
        singleLine = true,
    )
    Note(t("launcher.auth.question_rule"))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(crash, { crash = it })
        Text(t("launcher.auth.crash"))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(marketing, { marketing = it })
        Text(t("launcher.auth.marketing"))
    }
    docs?.let { list ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach {
                    d ->
                TextButton(onClick = { reading = d }) { Text(t("launcher.legal.${d.kind}")) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(agreed, { agreed = it })
            Text(t("launcher.auth.agree"))
        }
    }
    val ready =
        AuthPolicy.email(email) && AuthPolicy.password(password) && password == confirm && name.isNotBlank() &&
            AuthPolicy.profileValid(ProfileRequest(birth, gender, guardian)) && AuthPolicy.questionValid(question, answer) && agreed && docs != null
    Button(onClick = {
        val ids = docs!!.map { it.document_id }
        store.task({
            store.auth.signup(
                SignupRequest(
                    email = email,
                    password = password,
                    display_name = name.trim(),
                    birth_date = birth,
                    gender = gender,
                    guardian_consent = guardian,
                    consents = ids,
                    marketing_email = marketing,
                    device_key = store.vault.deviceKey(),
                    device_label = "Windows",
                    secret_question = question.trim(),
                    secret_answer = answer,
                    promo_inbox = false,
                    crash_reports = crash,
                ),
            )
        }) { store.signedIn(it) }
    }, enabled = ready && !store.busy, modifier = Modifier.fillMaxWidth()) { Text(t("launcher.auth.create")) }
    TextButton(onClick = back) { Text(t("launcher.action.back")) }
    reading?.let { LegalDialog(it) { reading = null } }
}

@Composable
fun LegalDialog(
    d: LegalDoc,
    close: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(t("launcher.legal.${d.kind}")) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                SelectionContainer { Text(d.body_md, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(t("launcher.action.close")) } },
    )
}

@Composable
private fun VerifyEmail(
    store: Store,
    me: Me,
) {
    var code by remember { mutableStateOf("") }
    Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("launcher.auth.verify_title"), style = MaterialTheme.typography.headlineSmall)
        Text(t("launcher.auth.code_email", me.email))
        OutlinedTextField(code, {
            code = it.filter(Char::isDigit).take(6)
        }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.code")) }, singleLine = true)
        Button(onClick = {
            store.task({ store.auth.verifyEmail(code) }) { store.me = it }
        }, enabled = AuthPolicy.code(code)) { Text(t("launcher.auth.confirm")) }
        TextButton(onClick = {
            store.task({ store.auth.resendEmail() }) { store.message = t("launcher.auth.resent") }
        }) { Text(t("launcher.auth.resend")) }
    }
}

@Composable
private fun ProfileForm(store: Store) {
    var birth by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("none") }
    var guardian by remember { mutableStateOf(false) }
    Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("launcher.profile.title"), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(birth, {
            birth = it.take(10)
        }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.birth")) }, placeholder = { Text("2000-01-31") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("male", "female", "other", "none").forEach {
                    g ->
                FilterChip(gender == g, { gender = g }, { Text(t("launcher.gender.$g")) })
            }
        }
        if ((AuthPolicy.age(birth) ?: 18) < 18) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(guardian, { guardian = it })
                Text(t("launcher.auth.guardian"))
            }
        }
        val input = ProfileRequest(birth, gender, guardian)
        Button(onClick = {
            store.task({ store.auth.profile(input) }) { store.me = it }
        }, enabled = AuthPolicy.profileValid(input)) { Text(t("launcher.action.save")) }
    }
}

@Composable
private fun ConsentBanner(
    store: Store,
    me: Me,
) {
    var docs by remember(me.consent_required) { mutableStateOf<List<LegalDoc>?>(null) }
    var reading by remember { mutableStateOf<LegalDoc?>(null) }
    LaunchedEffect(me.consent_required) { store.task({ me.consent_required.map { store.auth.legal(it) } }, quiet = true) { docs = it } }
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("launcher.legal.banner"))
            docs?.let { list ->
                Row { list.forEach { d -> TextButton(onClick = { reading = d }) { Text(t("launcher.legal.${d.kind}")) } } }
                Button(
                    onClick = { store.task({ store.auth.consent(list.map { it.document_id }) }) { store.me = it } },
                ) { Text(t("launcher.legal.agree")) }
            }
        }
    }
    reading?.let { LegalDialog(it) { reading = null } }
}

// ---- 本人確認（大事な操作の前。パスワード → メールか認証アプリのコード） ----

@Composable
fun Reauth(
    store: Store,
    me: Me,
    features: FeatureApi,
    content: @Composable () -> Unit,
) {
    val valid = me.reauth_valid_until?.let { runCatching { Instant.parse(it).isAfter(Instant.now()) }.getOrDefault(false) } == true
    var done by remember(me.id) { mutableStateOf(valid) }
    if (done) {
        content()
        return
    }
    var password by remember { mutableStateOf("") }
    var challenge by remember { mutableStateOf<NativeChallenge?>(null) }
    var code by remember { mutableStateOf("") }
    Text(t("launcher.reauth.title"), style = MaterialTheme.typography.titleMedium)
    val c = challenge
    if (c == null) {
        if (me.has_password) {
            OutlinedTextField(password, {
                password = it.take(128)
            }, Modifier.fillMaxWidth(), label = {
                Text(t("launcher.auth.password"))
            }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        }
        Button(onClick = {
            store.task({
                features.reauth(password)
            }) { challenge = it }
        }, enabled = !me.has_password || password.isNotEmpty()) { Text(t("launcher.reauth.next")) }
    } else {
        Text(if (c.method == "totp") t("launcher.auth.code_totp") else t("launcher.auth.code_email", c.email_hint ?: me.email))
        OutlinedTextField(code, {
            code = it.filter(Char::isDigit).take(6)
        }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.code")) }, singleLine = true)
        Button(onClick = {
            store.task({
                features.reauthVerify(c.challenge_id, code)
                store.auth.me()
            }) {
                store.me = it
                done = true
            }
        }, enabled = AuthPolicy.code(code)) { Text(t("launcher.auth.confirm")) }
    }
}

// ---- 各ページ ----

@Composable
private fun ProfilePage(
    store: Store,
    me: Me,
    features: FeatureApi,
) {
    Group(t("launcher.account.profile")) {
        Lines(t("launcher.auth.display_name"), me.display_name, Modifier.padding(16.dp))
        GroupDivider()
        Lines(t("launcher.auth.email"), me.pending_email?.let { me.email + "  →  " + it } ?: me.email, Modifier.padding(16.dp))
        GroupDivider()
        Lines(t("launcher.auth.birth"), me.birth_date ?: "—", Modifier.padding(16.dp))
    }
    var email by remember { mutableStateOf("") }
    SectionTitle(t("launcher.email.change"))
    Reauth(store, me, features) {
        OutlinedTextField(email, {
            email = it.trim().take(254)
        }, Modifier.fillMaxWidth(), label = { Text(t("launcher.email.new")) }, singleLine = true)
        Note(t("launcher.email.note"))
        Button(onClick = {
            store.task({
                features.requestEmail(email)
            }) { store.message = t("launcher.email.sent", email) }
        }, enabled = AuthPolicy.email(email) && !email.equals(me.email, true)) {
            Text(t("launcher.email.send"))
        }
    }
}

@Composable
private fun DevicesPage(
    store: Store,
    features: FeatureApi,
) {
    var items by remember { mutableStateOf<List<AccountDevice>?>(null) }

    fun load() = store.task({ features.devices() }) { items = it }
    LaunchedEffect(Unit) { load() }
    Note(t("launcher.devices.lead"))
    val list = items ?: return
    val now = Instant.now()
    Group(t("launcher.devices.this")) { list.filter { it.current }.forEach { DeviceLine(it, now, null) } }
    Group(t("launcher.devices.others")) {
        val others = list.filter { !it.current && it.sessions > 0 }
        if (others.isEmpty()) Lines(t("launcher.devices.none"), null, Modifier.padding(16.dp))
        others.forEachIndexed { i, d ->
            if (i > 0) GroupDivider()
            DeviceLine(d, now) { store.task({ features.logoutDevice(d.id) }) { load() } }
        }
    }
}

@Composable
private fun DeviceLine(
    d: AccountDevice,
    now: Instant,
    logout: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val title = d.model?.takeIf { it.isNotBlank() } ?: DeviceNames.title(d.label, d.platform)
        val system =
            if (!d.model.isNullOrBlank()) {
                listOfNotNull(
                    DeviceNames.platformName(d.platform),
                    d.os_version,
                ).joinToString(" ")
            } else {
                null
            }
        Lines(title, listOfNotNull(system, DeviceNames.ago(d.last_seen, now)).joinToString("  ·  "), Modifier.weight(1f))
        if (logout != null) OutlinedButton(onClick = logout) { Text(t("launcher.devices.logout")) }
    }
}

@Composable
private fun SecurityPage(
    store: Store,
    me: Me,
    features: FeatureApi,
) {
    Reauth(store, me, features) {
        var current by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        if (me.has_password) {
            SectionTitle(t("launcher.security.password"))
            OutlinedTextField(current, {
                current = it.take(128)
            }, Modifier.fillMaxWidth(), label = {
                Text(t("launcher.security.current"))
            }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(next, {
                next = it.take(128)
            }, Modifier.fillMaxWidth(), label = {
                Text(t("launcher.auth.new_password"))
            }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Note(t("launcher.auth.password_rule"))
            Button(onClick = {
                store.task({ features.password(current, next) }) {
                    current = ""
                    next = ""
                    store.message = t("launcher.security.changed")
                }
            }, enabled = current.isNotEmpty() && AuthPolicy.password(next)) { Text(t("launcher.action.save")) }
        }
        SectionTitle(t("launcher.security.factor"))
        Note(t(if (me.two_factor) "launcher.factor.on" else "launcher.factor.off"))
        var enrollment by remember { mutableStateOf<Enrollment?>(null) }
        var code by remember { mutableStateOf("") }
        var codes by remember { mutableStateOf<List<String>?>(null) }
        if (!me.two_factor) {
            val e = enrollment
            if (e == null) {
                Button(onClick = { store.task({ features.setupFactor() }) { enrollment = it } }) { Text(t("launcher.factor.setup")) }
            } else {
                Text(t("launcher.factor.key_lead"))
                SelectionContainer { Text(e.secret_b32.chunked(4).joinToString(" "), style = MaterialTheme.typography.titleMedium) }
                OutlinedTextField(code, {
                    code = it.filter(Char::isDigit).take(6)
                }, Modifier.fillMaxWidth(), label = { Text(t("launcher.auth.code")) }, singleLine = true)
                Button(onClick = {
                    store.task({
                        val list = features.enableFactor(code)
                        list to store.auth.me()
                    }) { (list, fresh) ->
                        codes = list
                        store.me = fresh
                        enrollment = null
                    }
                }, enabled = AuthPolicy.code(code)) { Text(t("launcher.factor.enable")) }
            }
        } else {
            OutlinedTextField(code, {
                code = it.filter(Char::isDigit).take(8)
            }, Modifier.fillMaxWidth(), label = { Text(t("launcher.factor.disable_code")) }, singleLine = true)
            OutlinedButton(onClick = {
                store.task({
                    features.disableFactor(code).let {
                        store.auth.me()
                    }
                }) { store.me = it }
            }, enabled = AuthPolicy.factor(code)) { Text(t("launcher.factor.disable")) }
        }
        codes?.let { list ->
            AlertDialog(
                onDismissRequest = {},
                title = { Text(t("launcher.factor.codes_title")) },
                text = {
                    Column {
                        Text(t("launcher.factor.codes_lead"))
                        SelectionContainer { Text(list.joinToString("\n"), style = MaterialTheme.typography.titleMedium) }
                    }
                },
                confirmButton = { TextButton(onClick = { codes = null }) { Text(t("launcher.factor.codes_saved")) } },
            )
        }
    }
}

@Composable
private fun DataPage(
    store: Store,
    features: FeatureApi,
) {
    var items by remember { mutableStateOf<List<DataExport>?>(null) }

    fun load() = store.task({ features.exports() }) { items = it }
    LaunchedEffect(Unit) { load() }
    Note(t("launcher.data_export.lead"))
    Button(onClick = { store.task({ features.requestExport() }) { load() } }) { Text(t("launcher.data_export.request")) }
    items?.forEach { e ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Lines(
                dateText(e.created_at),
                t("launcher.data_export.status.${if (e.status in setOf("ready", "pending", "failed", "expired")) e.status else "pending"}"),
                Modifier.weight(1f),
            )
            if (e.status == "ready") {
                OutlinedButton(onClick = {
                    store.task({ store.saveExport(e.id) }) { store.message = t("launcher.data_export.saved", it) }
                }) { Text(t("launcher.data_export.save")) }
            }
        }
    }
}

@Composable
private fun SupportPage(
    store: Store,
    me: Me,
    features: FeatureApi,
) {
    var items by remember { mutableStateOf<List<TicketItem>?>(null) }
    var open by remember { mutableStateOf<TicketThread?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun load() = store.task({ features.tickets() }) { items = it }
    LaunchedEffect(Unit) { load() }
    val thread = open
    if (thread != null) {
        var reply by remember(thread.number) { mutableStateOf("") }
        TextButton(onClick = { open = null }) { Text(t("launcher.action.back")) }
        Text(
            t("launcher.support.number", thread.number) + "  ·  " + t("launcher.support.category.${thread.category}"),
            style = MaterialTheme.typography.titleMedium,
        )
        thread.messages.forEach { m ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Note(t(if (m.author == "user") "launcher.support.you" else "launcher.support.staff") + "  ·  " + dateText(m.created_at))
                Text(m.body, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (thread.status != "closed") {
            OutlinedTextField(
                reply,
                { reply = it.take(4000) },
                Modifier.fillMaxWidth().height(120.dp),
                label = { Text(t("launcher.support.reply")) },
            )
            Button(onClick = {
                store.task({
                    features.reply(thread.number, reply.trim()).let {
                        features.thread(thread.number)
                    }
                }) { open = it }
            }, enabled = SupportPolicy.valid(reply)) {
                Text(t("launcher.support.send"))
            }
        }
        return
    }
    if (creating) {
        var category by remember { mutableStateOf<String?>(null) }
        var body by remember { mutableStateOf("") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SupportPolicy.categoriesFor(me.status).forEach {
                    c ->
                FilterChip(category == c, { category = c }, { Text(t("launcher.support.category.$c")) })
            }
        }
        OutlinedTextField(
            body,
            { body = it.take(4000) },
            Modifier.fillMaxWidth().height(160.dp),
            label = { Text(t("launcher.support.body")) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val input =
                    InquiryInput(
                        category!!,
                        body = body.trim(),
                        device_info = DeviceInfo("Windows", System.getProperty("os.version").orEmpty().take(40), LAUNCHER_VERSION),
                    )
                store.task({ features.createTicket(input) }) {
                    creating = false
                    store.message = t("launcher.support.sent")
                    load()
                }
            }, enabled = category != null && SupportPolicy.valid(body)) { Text(t("launcher.support.send")) }
            TextButton(onClick = { creating = false }) { Text(t("launcher.action.cancel")) }
        }
        return
    }
    Button(onClick = { creating = true }) { Text(t("launcher.support.new")) }
    items?.let { list ->
        if (list.isEmpty()) Note(t("launcher.support.none"))
        list.forEach { item ->
            Row(
                Modifier.fillMaxWidth().clickable { store.task({ features.thread(item.number) }) { open = it } }.padding(vertical = 10.dp),
            ) {
                Lines(
                    t("launcher.support.number", item.number) + "  ·  " + t("launcher.support.category.${item.category}"),
                    t("launcher.support.status.${if (item.status in setOf("open", "answered", "closed")) item.status else "open"}") + "  ·  " + dateText(item.updated_at) +
                        if (item.unread) "  ·  " + t("launcher.support.unread") else "",
                )
            }
        }
    }
}

@Composable
private fun DeletePage(
    store: Store,
    me: Me,
    features: FeatureApi,
) {
    Text(t("launcher.delete.lead"))
    Reauth(store, me, features) {
        var sure by remember { mutableStateOf(false) }
        if (me.purge_at != null) {
            Text(t("launcher.delete.scheduled", dateText(me.purge_at)), color = MaterialTheme.colorScheme.error)
            Button(onClick = {
                store.task({ features.cancelDeletion().let { store.auth.me() } }) { store.me = it }
            }) { Text(t("launcher.delete.cancel")) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(sure, { sure = it })
                Text(t("launcher.delete.ack"))
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                store.task({
                    features.scheduleDeletion().let { store.auth.me() }
                }) { store.me = it }
            }, enabled = sure) { Text(t("launcher.delete.confirm")) }
        }
    }
}
