package com.arunhistory.store.admin

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock

internal class DeviceAuth(
    private val activity: Activity,
    private val active: () -> Boolean,
) {
    private val authenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private var at: Long? = null
    private var signal: CancellationSignal? = null
    private var callbacks = mutableListOf<(Boolean) -> Unit>()
    private var pending: Boolean? = null

    val inProgress: Boolean
        get() = signal != null || pending != null

    fun fresh(): Boolean = DevicePolicy.authenticated(at, SystemClock.elapsedRealtime())

    fun unlock(callback: (Boolean) -> Unit) {
        if (!active()) {
            callback(false)
            return
        }
        if (fresh()) {
            callback(true)
            return
        }
        callbacks.add(callback)
        if (inProgress) return
        val manager = activity.getSystemService(BiometricManager::class.java)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            finish(false)
            return
        }
        val token = CancellationSignal()
        signal = token
        try {
            BiometricPrompt.Builder(activity)
                .setTitle(activity.getString(R.string.app_name) + "の本人確認")
                .setSubtitle("指紋などの強い生体認証または端末の画面ロック")
                .setAllowedAuthenticators(authenticators)
                .build()
                .authenticate(
                    token,
                    activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            if (signal === token) finish(true)
                        }

                        override fun onAuthenticationError(
                            code: Int,
                            message: CharSequence,
                        ) {
                            if (signal === token) finish(false)
                        }
                    },
                )
        } catch (_: Exception) {
            if (signal === token) finish(false)
        }
    }

    private fun finish(ok: Boolean) {
        signal = null
        at = if (ok) SystemClock.elapsedRealtime() else null
        pending = ok
        resume()
    }

    fun resume(): Boolean {
        if (!active()) return false
        val ok = pending ?: return false
        pending = null
        val items = callbacks
        callbacks = mutableListOf()
        items.forEach { it(ok && fresh()) }
        return true
    }

    fun reset() {
        at = null
        pending = null
        val old = signal
        signal = null
        old?.cancel()
        // 古いWebViewの証明書要求を確実に終わらせる。
        val items = callbacks
        callbacks = mutableListOf()
        items.forEach { it(false) }
    }
}
