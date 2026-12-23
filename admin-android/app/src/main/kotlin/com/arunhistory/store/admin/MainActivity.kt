package com.arunhistory.store.admin

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import java.time.Instant
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val policy = AdminPolicy(BuildConfig.ADMIN_HOST, BuildConfig.STORE_HOST)
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var panel: AdminPanel
    private lateinit var keys: DeviceKeys
    private lateinit var api: DeviceApi
    private lateinit var shell: WebShell
    private lateinit var auth: DeviceAuth
    private var initialized = false
    private var active = false
    private var destroyed = false
    private var busy = false
    private var generation = 0
    private var backgroundAt: Long? = null
    private var pending: (() -> Unit)? = null
    private var resumeTarget: String? = null
    private var registrationVisible = false
    private var signoffEntry: android.widget.Button? = null

    private val expireBackground =
        Runnable {
            if (!active && DevicePolicy.needsUnlock(backgroundAt, SystemClock.elapsedRealtime())) {
                lock()
            }
        }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        root = FrameLayout(this)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        panel = AdminPanel(this)
        root.addView(panel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        root.requestApplyInsets()
        if (BuildConfig.ADMIN_HOST == "unconfigured.ts.net") {
            panel.message("管理サーバーが未設定です。運営者用設定でビルドしてください")
            return
        }
        try {
            keys = DeviceKeys(applicationContext)
            api = DeviceApi(applicationContext, policy, keys)
            auth = DeviceAuth(this, { active && !destroyed })
            shell = WebShell(this, policy, keys, auth::unlock, ::fail)
            initialized = true
            panel.message("管理サーバーを確認しています")
        } catch (_: Exception) {
            panel.message("端末の安全な鍵保存領域を開けません")
        }
    }

    override fun onResume() {
        super.onResume()
        active = true
        if (!initialized) return
        handler.removeCallbacks(expireBackground)
        if (DevicePolicy.needsUnlock(backgroundAt, SystemClock.elapsedRealtime())) {
            lock()
        }
        backgroundAt = null
        val completedAuth = auth.resume()
        val next = pending
        pending = null
        if (next != null) {
            next()
        } else if (!completedAuth && !busy && !auth.inProgress) {
            begin()
        }
    }

    override fun onPause() {
        active = false
        if (initialized) {
            backgroundAt = SystemClock.elapsedRealtime()
            shell.webView?.let {
                it.visibility = View.INVISIBLE
                it.onPause()
            }
            panel.visibility = View.VISIBLE
            signoffEntry?.visibility = View.GONE
            if (!registrationVisible) {
                panel.message("再開時に管理接続を確認します")
            }
            handler.removeCallbacks(expireBackground)
            handler.postDelayed(expireBackground, DevicePolicy.AUTH_MS)
        }
        super.onPause()
    }

    private fun lock() {
        if (!initialized) return
        generation++
        pending = null
        auth.reset()
        rememberRoute()
        shell.destroy()
        WebView.clearClientCertPreferences(null)
        registrationVisible = false
        panel.message("管理端末の本人確認が必要です")
        panel.visibility = View.VISIBLE
        signoffEntry?.visibility = View.GONE
    }

    private fun rememberRoute() {
        val current = shell.webView?.url ?: return
        if (policy.adminResource(current)) resumeTarget = current
    }

    private fun <T> work(
        message: String,
        operation: () -> T,
        complete: (Result<T>) -> Unit,
    ) {
        if (busy || destroyed) return
        busy = true
        registrationVisible = false
        panel.message(message)
        panel.visibility = View.VISIBLE
        signoffEntry?.visibility = View.GONE
        shell.webView?.visibility = View.INVISIBLE
        val started = generation
        worker.execute {
            val result = runCatching(operation)
            handler.post {
                if (destroyed) return@post
                busy = false
                if (started != generation) {
                    if (active && !auth.inProgress) begin()
                    return@post
                }
                if (active) {
                    complete(result)
                } else {
                    pending = { if (started == generation) complete(result) else begin() }
                }
            }
        }
    }

    private fun begin() {
        if (!active || destroyed || busy || auth.inProgress) return
        work("Tailscaleと管理サーバーを確認しています", {
            api.reachable()
        }) { result ->
            if (result.getOrDefault(false)) {
                inspectCertificate()
            } else {
                fail("Tailscale をオンにしてください。管理ホストへの安全な接続を確認できません")
            }
        }
    }

    private fun inspectCertificate() {
        val certificate =
            try {
                keys.certificate()
            } catch (_: Exception) {
                fail("保存した証明書と端末鍵を確認できません。運営者に確認してください")
                return
            }
        if (certificate == null) {
            registrationVisible = true
            panel.registration(::enroll)
            return
        }
        val now = Instant.now()
        if (now.isBefore(certificate.notBefore.toInstant()) ||
            !now.isBefore(certificate.notAfter.toInstant())
        ) {
            fail("端末証明書の期限が無効です。運営者による失効と再登録が必要です")
            return
        }
        // 既存の画面は5分未満の復帰ならそのまま使える。
        // 新規表示と更新の署名には、必ず有効な本人確認が必要。
        if (DevicePolicy.needsRenewal(now, certificate.notAfter.toInstant())) {
            auth.unlock { ok ->
                if (ok) renew() else fail("証明書更新の本人確認が必要です")
            }
        } else if (shell.webView != null) {
            showWeb()
        } else {
            auth.unlock { ok ->
                if (ok) openRegistered() else fail("管理端末の本人確認が必要です")
            }
        }
    }

    private fun enroll(
        code: String,
        label: String,
    ) {
        if (!active || busy || auth.inProgress) return
        if (!DevicePolicy.validCode(code) || label.isBlank() ||
            label.codePointCount(0, label.length) > 100
        ) {
            panel.message("登録コードは半角数字8桁、端末名は1〜100文字で入力してください", ::begin)
            return
        }
        // 鍵の生成後に本人確認を行う。秘密鍵はAndroid Keystoreから取り出さない。
        work("端末鍵を準備しています", { keys.keyPair() }) { result ->
            if (result.isFailure) {
                fail("画面ロックの設定と端末鍵を確認してください")
                return@work
            }
            auth.unlock { ok ->
                if (!ok) {
                    fail("端末登録には本人確認が必要です")
                    return@unlock
                }
                work("管理端末を登録しています", { api.enroll(code, label) }) { enrolled ->
                    if (enrolled.isSuccess) {
                        inspectCertificate()
                    } else {
                        val status = (enrolled.exceptionOrNull() as? ApiFailure)?.status
                        fail(
                            when (status) {
                                400 -> "登録コードが無効です。期限・入力・登録状況を確認してください"
                                429 -> "登録の試行回数が上限に達しました"
                                else -> "登録の結果を確認できません。運営者に登録状況を確認してください"
                            },
                        )
                    }
                }
            }
        }
    }

    private fun renew() {
        work("端末証明書を更新しています", { api.renew() }) { result ->
            if (result.isSuccess) {
                // TLS接続のキャッシュに旧証明書を残さない。
                rememberRoute()
                shell.destroy()
                WebView.clearClientCertPreferences {
                    if (active && !destroyed && auth.fresh()) {
                        openRegistered()
                    } else if (!destroyed) {
                        pending = { inspectCertificate() }
                    }
                }
            } else {
                // 古い証明書を削除しない。運営者に明示して再試行できる。
                val status = (result.exceptionOrNull() as? ApiFailure)?.status
                if (status == 403) {
                    fail("端末の失効・期限を確認してください。管理画面を開けません")
                } else {
                    openRegistered("証明書の更新に失敗しました。期限内の旧証明書で接続します")
                }
            }
        }
    }

    // 失効済みの証明書で静的Web画面だけが開くことを防ぐ。
    private fun openRegistered(notice: String? = null) {
        if (!active || destroyed) return
        if (!auth.fresh()) {
            auth.unlock { ok ->
                if (ok) openRegistered(notice) else fail("本人確認が必要です")
            }
            return
        }
        work("管理端末の登録状態を確認しています", { api.authorized() }) { result ->
            if (!result.getOrDefault(false)) {
                fail("管理端末の接続を確認できません。失効・期限・通信状態を確認してください")
                return@work
            }
            if (notice != null) {
                android.widget.Toast.makeText(this, notice, android.widget.Toast.LENGTH_LONG).show()
            }
            showWeb()
        }
    }

    private fun showWeb() {
        if (!active || destroyed) return
        if (shell.webView == null) {
            if (!auth.fresh()) {
                auth.unlock { ok ->
                    if (ok) openRegistered() else fail("本人確認が必要です")
                }
                return
            }
            val view = shell.create()
            root.addView(view, 0, FrameLayout.LayoutParams(-1, -1))
            val target = resumeTarget?.takeIf(policy::adminResource) ?: policy.home
            resumeTarget = null
            view.loadUrl(target)
        }
        registrationVisible = false
        panel.visibility = View.GONE
        shell.resume()
        // 15 §4.1：下の段の入口「署名」（WebView の上に SignoffActivity を重ねる）。
        if (signoffEntry == null) {
            signoffEntry =
                android.widget.Button(this).apply {
                    text = getString(R.string.signoff_entry)
                    setOnClickListener { startActivity(Intent(this@MainActivity, SignoffActivity::class.java)) }
                }
            root.addView(
                signoffEntry,
                FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM or android.view.Gravity.END),
            )
        }
        signoffEntry?.visibility = View.VISIBLE
    }

    private fun fail(message: String) {
        if (destroyed) return
        rememberRoute()
        shell.destroy()
        WebView.clearClientCertPreferences(null)
        registrationVisible = false
        panel.message(message, ::begin)
        panel.visibility = View.VISIBLE
        signoffEntry?.visibility = View.GONE
    }

    @Deprecated("Androidの文書選択結果を受け取る")
    override fun onActivityResult(
        request: Int,
        result: Int,
        data: Intent?,
    ) {
        super.onActivityResult(request, result, data)
        if (initialized && request == WebShell.FILE_REQUEST) {
            shell.fileSelected(result, data)
        }
    }

    override fun onBackPressed() {
        val view = if (initialized) shell.webView else null
        if (view != null && view.canGoBack()) {
            view.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        if (initialized) {
            auth.reset()
            shell.destroy()
            WebView.clearClientCertPreferences(null)
        }
        worker.shutdownNow()
        super.onDestroy()
    }
}
