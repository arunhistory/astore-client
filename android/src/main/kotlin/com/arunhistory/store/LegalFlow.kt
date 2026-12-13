package com.arunhistory.store

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 画面遷移と通信結果の世代を管理し、別の規約・アカウントへ結果を流さない。
class LegalFlow(
    private val activity: MainActivity,
    private val store: LegalStore,
    private val api: StoreApi,
) {
    private val state get() = activity.state
    private var legalGeneration = 0
    private var consentGeneration = 0
    private val history = mutableListOf<String>()
    private var consentToken: String? = null

    fun openLegal(kind: String) {
        if (kind !in LegalKinds.names) return
        if (state.screen == Screen.LEGAL) {
            if (state.legalKind == kind) return
            history.add(state.legalKind)
        } else {
            state.legalBack = state.screen
            history.clear()
        }
        showLegal(kind)
    }

    private fun showLegal(kind: String) {
        state.legalKind = kind
        state.legalView = store.local(kind)
        state.legalOffline = false
        if (state.legalBack == Screen.CONSENT) {
            state.consent = state.consent.update(kind, null)
        }
        state.screen = Screen.LEGAL
        retryLegal()
    }

    fun retryLegal() {
        val kind = state.legalKind
        val generation = ++legalGeneration
        activity.lifecycleScope.launch {
            val view = withContext(Dispatchers.IO) { store.refresh(kind) }
            if (generation != legalGeneration || state.screen != Screen.LEGAL) return@launch
            if (state.legalView?.doc?.document_id != view?.doc?.document_id) {
                state.legalView = view
            }
            state.legalOffline = view != null && view.source != LegalSource.LATEST
            if (state.legalBack == Screen.CONSENT && state.me != null) {
                state.consent = state.consent.update(kind, view)
            }
            if (state.legalBack == Screen.SIGNUP) {
                activity.authFlow.updateLegal(kind, view)
            }
        }
    }

    fun back() {
        when (state.screen) {
            Screen.LEGAL -> {
                legalGeneration++
                if (history.isNotEmpty()) {
                    showLegal(history.removeAt(history.lastIndex))
                } else {
                    state.screen = state.legalBack
                    if (state.screen == Screen.CONSENT && !state.consent.online) {
                        val id = state.me?.id ?: return
                        loadConsent(id, required())
                    }
                }
            }
            Screen.CONSENT -> {
                if (state.consentBusy) return
                consentGeneration++
                state.screen = state.consentBack
            }
            else -> state.screen = Screen.HOME
        }
    }

    private fun required() =
        state.me?.consent_required.orEmpty()
            .filter { it in LegalKinds.names }.distinct()

    fun openConsent() {
        val me = state.me ?: return
        val kinds = required()
        if (kinds.isEmpty()) return
        if (state.screen == Screen.CONSENT) return
        state.consentBack = if (state.screen == Screen.LEGAL) state.legalBack else state.screen
        state.screen = Screen.CONSENT
        state.legalMessage = ""
        loadConsent(me.id, kinds)
    }

    private fun loadConsent(
        id: String,
        kinds: List<String>,
    ) {
        val generation = ++consentGeneration
        state.consent = ConsentModel(kinds)
        consentToken = null
        state.consentBusy = true
        activity.lifecycleScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching { api.session.identity() to ConsentModel(kinds).refresh(store) }
                }
            if (generation != consentGeneration || state.me?.id != id) return@launch
            state.consentBusy = false
            val (token, model) = result.getOrNull() ?: return@launch
            consentToken = token
            state.consent = model
        }
    }

    fun accountChanged() {
        if (state.me == null) {
            clearConsent()
        } else if (state.screen == Screen.CONSENT && required() != state.consent.kinds) {
            if (required().isEmpty()) {
                clearConsent()
            } else {
                loadConsent(requireNotNull(state.me).id, required())
            }
        }
    }

    fun clearConsent() {
        consentGeneration++
        state.consent = ConsentModel()
        consentToken = null
        state.consentBusy = false
        if (state.screen == Screen.CONSENT) state.screen = Screen.HOME
        if (state.legalBack == Screen.CONSENT) state.legalBack = Screen.HOME
    }

    fun retryConsent() {
        val id = state.me?.id ?: return
        if (!state.consentBusy && state.screen == Screen.CONSENT) loadConsent(id, required())
    }

    fun check(
        kind: String,
        value: Boolean,
    ) {
        if (!state.consentBusy) state.consent = state.consent.check(kind, value)
    }

    fun submit() {
        val id = state.me?.id ?: return
        val model = state.consent
        if (state.consentBusy || !model.canSubmit || model.kinds != required()) return
        val token = consentToken ?: return
        val generation = ++consentGeneration
        state.consentBusy = true
        activity.lifecycleScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        kotlin.check(api.session.identity() == token)
                        val boundSession =
                            object : Session {
                                override fun snapshot(): SessionSnapshot =
                                    api.session.snapshot().takeIf { it.identity == token } ?: SessionSnapshot(null, null)

                                override fun token() = snapshot().token

                                override fun identity() = snapshot().identity

                                override fun afterRotation() = api.session.afterRotation().takeIf { api.session.identity() == token }

                                override fun invalidate(expected: String?) = api.session.invalidate(expected)
                            }
                        val boundApi =
                            StoreApi(
                                boundSession,
                                api.origin,
                                api.client,
                                api.sleep,
                                api.random,
                            )
                        model.submit(boundApi, store)
                    }
                }
            if (generation != consentGeneration || state.me?.id != id) return@launch
            state.consentBusy = false
            val failure = result.exceptionOrNull()
            if (failure != null) {
                if (failure is ApiException && failure.status == 401 && failure.code != "token_rotated") {
                    state.me = null
                    state.library = emptyList()
                    clearConsent()
                } else {
                    state.consent = model.copy(checked = emptySet())
                    state.legalMessage = "通信に失敗しました"
                }
                return@launch
            }
            val value = result.getOrThrow()
            val me = value.me
            if (me != null && me.id == id) {
                state.me = me
                if (me.consent_required.isEmpty()) {
                    state.screen = state.consentBack
                    state.consent = ConsentModel()
                    consentToken = null
                    state.legalMessage = "同意しました"
                    delay(2500)
                    if (state.legalMessage == "同意しました") state.legalMessage = ""
                } else {
                    loadConsent(id, required())
                }
            } else if (value.changed) {
                state.consent = value.model
                state.legalMessage = "規約が更新されました。読み直してください"
            } else {
                state.consent = value.model
                state.legalMessage = "通信に失敗しました。もう一度押してください"
            }
        }
    }
}
