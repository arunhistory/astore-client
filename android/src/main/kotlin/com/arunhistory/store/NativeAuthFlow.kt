package com.arunhistory.store

import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CodePurpose { NEW_DEVICE, TOTP, VERIFY_EMAIL, RESET }

class NativeAuthFlow(
    private val activity: MainActivity,
    private val api: NativeAuthApi,
    private val legal: LegalStore,
) {
    companion object {
        val screens =
            setOf(
                Screen.LOGIN,
                Screen.CODE,
                Screen.SIGNUP,
                Screen.RESET,
                Screen.NEW_PASSWORD,
                Screen.INITIAL_PASSWORD,
                Screen.PROFILE,
            )

        /** 戻る先。ログインしたまま設定から「パスワードを忘れた」に来たときは、設定に戻す。 */
        fun backTarget(
            screen: Screen,
            purpose: CodePurpose,
            fromAccount: Boolean,
        ): Screen =
            when {
                fromAccount && purpose == CodePurpose.RESET -> Screen.SETTINGS
                fromAccount && screen == Screen.RESET -> Screen.SETTINGS
                screen == Screen.LOGIN || screen == Screen.PROFILE -> Screen.HOME
                screen == Screen.CODE -> if (purpose == CodePurpose.VERIFY_EMAIL) Screen.HOME else Screen.LOGIN
                else -> Screen.LOGIN
            }
    }

    private val state get() = activity.state
    private var generation = 0
    var busy by mutableStateOf(false)
        private set
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var name by mutableStateOf("")
    var profile by mutableStateOf(ProfileRequest("", "", false))
    var question by mutableStateOf("")
    var answer by mutableStateOf("")
    var promo by mutableStateOf<Boolean?>(null)
    var crash by mutableStateOf<Boolean?>(null)
    var resetFactor by mutableStateOf("")
    val recoveryReady
        get() = AuthPolicy.questionValid(question, answer) && promo != null && crash != null
    val validCode
        get() = if (purpose == CodePurpose.TOTP) AuthPolicy.factor(code) else AuthPolicy.code(code)
    var marketing by mutableStateOf(false)
    var consents by mutableStateOf(ConsentModel(listOf("terms", "privacy")))
        private set
    var purpose by mutableStateOf(CodePurpose.NEW_DEVICE)
        private set
    var code by mutableStateOf("")
    var hint by mutableStateOf("")
        private set
    var remaining by mutableStateOf<Int?>(null)
        private set
    var sentAt by mutableStateOf(0L)
        private set
    private var challenge = ""

    private val device
        get() = mapOf("model" to Build.MODEL.take(60), "os_version" to Build.VERSION.RELEASE.take(40))

    private val label get() = "${Build.MODEL} / Android ${Build.VERSION.RELEASE}".take(60)

    private fun <T> run(
        action: () -> T,
        done: (T) -> Unit,
    ) {
        if (busy) return
        val id = ++generation
        busy = true
        state.error = ""
        activity.lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                if (id == generation) done(result)
            } catch (error: ApiException) {
                if (id == generation) {
                    remaining = error.remainingAttempts
                    if (purpose == CodePurpose.TOTP) code = ""
                    if (state.screen == Screen.NEW_PASSWORD) resetFactor = ""
                    if (state.screen == Screen.NEW_PASSWORD &&
                        error.code in setOf("invalid_code", "challenge_expired")
                    ) {
                        state.screen = Screen.CODE
                        code = ""
                    }
                    if (state.screen == Screen.INITIAL_PASSWORD && InitialPassword.restart(error.code)) {
                        challenge = ""
                        state.screen = Screen.LOGIN
                    }
                    state.error = error.message ?: "通信に失敗しました"
                }
            } catch (_: Exception) {
                if (id == generation) state.error = "通信に失敗しました。もう一度お試しください"
            } finally {
                if (id == generation) busy = false
            }
        }
    }

    fun clear() {
        generation++
        busy = false
        email = ""
        password = ""
        name = ""
        profile = ProfileRequest("", "", false)
        question = ""
        answer = ""
        promo = null
        crash = null
        resetFactor = ""
        fromAccount = false
        marketing = false
        consents = ConsentModel(listOf("terms", "privacy"))
        code = ""
        challenge = ""
        hint = ""
        remaining = null
        sentAt = 0L
    }

    fun back() {
        if (busy) return
        val target = backTarget(state.screen, purpose, fromAccount)
        clear()
        state.screen = target
        state.error = ""
    }

    private fun showCode(
        kind: CodePurpose,
        reply: NativeChallenge? = null,
        sent: Boolean = true,
    ) {
        purpose = kind
        challenge = reply?.challenge_id.orEmpty()
        hint = reply?.email_hint.orEmpty()
        code = ""
        remaining = null
        sentAt = if (sent) SystemClock.elapsedRealtime() else 0L
        state.screen = Screen.CODE
    }

    fun login() {
        if (email.isBlank() || password.isEmpty()) return
        val e = email
        val p = password
        run({ api.login(e, p, label, device) }) {
            when (it) {
                is LoginOutcome.SignedIn -> {
                    clear()
                    activity.signedIn(it.me)
                }
                is LoginOutcome.Challenge -> {
                    if (AuthPolicy.loginScreen(it) == Screen.INITIAL_PASSWORD) {
                        password = ""
                        challenge = it.value.challenge_id
                        state.screen = Screen.INITIAL_PASSWORD
                    } else if (it.value.purpose == "totp" || it.value.method == "totp") {
                        password = ""
                        showCode(CodePurpose.TOTP, it.value, sent = false)
                    } else {
                        showCode(CodePurpose.NEW_DEVICE, it.value)
                    }
                }
            }
        }
    }

    /** 初回パスワードのあと、自分のパスワードを決める。ここで初めてログインになる。 */
    fun setInitialPassword(
        value: String,
        confirmation: String,
        newEmail: String,
    ) {
        if (!AuthPolicy.password(value) || value != confirmation || challenge.isEmpty()) return
        val id = challenge
        run({ api.initialPassword(id, value, newEmail) }) {
            clear()
            activity.signedIn(it)
        }
    }

    // 22 §5A：パスキーのログイン。取り消しなら何もしない。
    fun passkeyLogin() {
        if (busy) return
        val id = ++generation
        busy = true
        state.error = ""
        val client = api.passkeys(AndroidPasskeyBridge(activity))
        activity.lifecycleScope.launch {
            try {
                val raw = client.login(device + mapOf("device_key" to api.deviceKey(), "device_label" to label, "platform" to "android"))
                if (raw != null && id == generation) {
                    val me = withContext(Dispatchers.IO) { api.signedIn(raw) }
                    clear()
                    activity.signedIn(me)
                }
            } catch (error: ApiException) {
                if (id == generation) state.error = error.message ?: activity.getString(R.string.account_failed)
            } catch (_: Exception) {
                if (id == generation) state.error = activity.getString(R.string.passkey_failed)
            } finally {
                if (id == generation) busy = false
            }
        }
    }

    fun openEmail(sent: Boolean = false) {
        if (state.me == null) return
        if (state.screen == Screen.CODE && purpose == CodePurpose.VERIFY_EMAIL) return
        showCode(CodePurpose.VERIFY_EMAIL, sent = sent)
    }

    fun openSignup() {
        clear()
        state.screen = Screen.SIGNUP
        refreshLegal()
    }

    fun refreshLegal() {
        run({ ConsentModel(listOf("terms", "privacy")).refresh(legal) }) { consents = it }
    }

    fun updateLegal(
        kind: String,
        view: LegalView?,
    ) {
        consents = consents.update(kind, view)
    }

    fun checkLegal(
        kind: String,
        checked: Boolean,
    ) {
        consents = consents.check(kind, checked)
    }

    fun signup() {
        if (!AuthPolicy.profileValid(profile) || !AuthPolicy.password(password) ||
            email.isBlank() || name.isBlank() || name.codePointCount(0, name.length) > 40
        ) {
            return
        }
        val ids = AuthPolicy.signupIds(consents) ?: return
        val e = email
        val p = password
        val n = name
        val details = profile
        if (!recoveryReady) return
        val optIn = marketing
        val secretQuestion = question
        val secretAnswer = answer
        val inbox = promo ?: return
        val reports = crash ?: return
        run({
            val fresh = ConsentModel(listOf("terms", "privacy")).refresh(legal)
            if (!fresh.online || fresh.kinds.map { fresh.views[it]?.doc?.document_id } != ids) {
                fresh to null
            } else {
                fresh to
                    api.signup(
                        SignupRequest(
                            e, p, n, details.birth_date, details.gender, details.guardian_consent,
                            ids, optIn, api.deviceKey(), label,
                            secret_question = secretQuestion,
                            secret_answer = secretAnswer,
                            promo_inbox = inbox,
                            crash_reports = reports,
                            model = device["model"],
                            os_version = device["os_version"],
                        ),
                    )
            }
        }) { (fresh, me) ->
            if (me == null) {
                consents = fresh
                state.error = "最新の規約を読み直してください"
            } else {
                clear()
                activity.signedIn(me, signup = true)
            }
        }
    }

    fun openReset() {
        password = ""
        state.screen = Screen.RESET
    }

    /** ログインしたまま、パスワードを忘れたとき（設定の本人確認・パスワードの変更から）。メールは今のアカウントのもの。 */
    var fromAccount by mutableStateOf(false)
        private set

    fun openResetFor(accountEmail: String) {
        if (busy) return
        clear()
        email = accountEmail
        fromAccount = true
        state.error = ""
        state.screen = Screen.RESET
    }

    fun requestReset() {
        if (email.isBlank()) return
        val e = email
        run({ api.resetRequest(e) }) { showCode(CodePurpose.RESET, it) }
    }

    fun confirmCode() {
        if (!validCode) return
        val value = code
        when (purpose) {
            CodePurpose.TOTP ->
                run({ api.verifyFactor(challenge, value) }) {
                    clear()
                    activity.signedIn(it)
                }
            CodePurpose.NEW_DEVICE ->
                run({ api.verifyLogin(challenge, value) }) {
                    clear()
                    activity.signedIn(it)
                }
            CodePurpose.VERIFY_EMAIL ->
                run({ api.verifyEmail(value) }) {
                    clear()
                    activity.signedIn(it)
                }
            CodePurpose.RESET -> state.screen = Screen.NEW_PASSWORD
        }
    }

    fun resetPassword(
        value: String,
        confirmation: String,
    ) {
        if (!AuthPolicy.password(value) || value != confirmation || !AuthPolicy.code(code)) return
        val second = resetFactor
        if (second.isNotEmpty() && !AuthPolicy.factor(second)) return
        run({ api.resetConfirm(challenge, code, value, label, second, device) }) {
            clear()
            activity.signedIn(it)
        }
    }

    fun resend() {
        if (sentAt != 0L && !AuthPolicy.resendReady(SystemClock.elapsedRealtime(), sentAt)) return
        when (purpose) {
            CodePurpose.TOTP -> return
            CodePurpose.NEW_DEVICE -> login()
            CodePurpose.VERIFY_EMAIL ->
                run({ api.resendEmail() }) {
                    showCode(CodePurpose.VERIFY_EMAIL)
                }
            CodePurpose.RESET -> requestReset()
        }
    }

    fun openProfile() {
        if (state.me == null) return
        profile = ProfileRequest("", "", false)
        state.screen = ProfileRequired.destination
    }

    fun submitProfile() {
        if (!AuthPolicy.profileValid(profile)) return
        val value = profile
        run({ api.profile(value) }) {
            clear()
            activity.signedIn(it)
        }
    }
}
