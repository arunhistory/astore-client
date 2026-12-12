package com.arunhistory.store.admin

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.ClientCertRequest
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

internal class AdminWebClient(
    private val policy: AdminPolicy,
    private val keys: DeviceKeys,
    private val unlock: ((Boolean) -> Unit) -> Unit,
    private val openExternal: (Uri) -> Unit,
    private val failure: (String) -> Unit,
    private val isCurrent: (WebView) -> Boolean,
) : WebViewClient() {
    private fun block(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            403,
            "Forbidden",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream("許可されていない接続です".toByteArray()),
        )

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean = route(view, request.url.toString(), request.isForMainFrame)

    private fun route(
        view: WebView,
        target: String,
        mainFrame: Boolean,
    ): Boolean {
        if (!isCurrent(view)) return true
        return when (policy.navigation(target, view.url, mainFrame)) {
            Navigation.ADMIN -> false
            Navigation.CUSTOM_TAB -> {
                openExternal(Uri.parse(target))
                true
            }
            Navigation.BLOCK -> true
        }
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? = if (isCurrent(view) && policy.adminResource(request.url.toString())) null else block()

    override fun onPageStarted(
        view: WebView,
        url: String,
        favicon: Bitmap?,
    ) {
        if (!policy.adminResource(url) || !isCurrent(view)) {
            view.stopLoading()
            if (isCurrent(view)) failure("許可されていないページを止めました")
            return
        }
        super.onPageStarted(view, url, favicon)
    }

    override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError,
    ) {
        // 例外許可はしない。自己署名・期限切れ・名前違いもすべて拒否する。
        handler.cancel()
        if (isCurrent(view)) failure("管理サーバーの証明書を確認できません")
    }

    override fun onReceivedClientCertRequest(
        view: WebView,
        request: ClientCertRequest,
    ) {
        if (!isCurrent(view) || request.host != policy.adminHost || request.port != 8443 ||
            request.keyTypes?.let { types ->
                types.isNotEmpty() && types.none { it == "EC" || it.startsWith("EC_") }
            } == true
        ) {
            request.cancel()
            return
        }
        unlock { ok ->
            if (!ok || !isCurrent(view)) {
                // 拒否の結果をWebViewに永続キャッシュさせず、再認証時にやり直せる。
                request.ignore()
            } else {
                try {
                    val credentials = keys.credentials()
                    request.proceed(credentials.key, arrayOf(credentials.certificate))
                } catch (_: Exception) {
                    request.ignore()
                    if (isCurrent(view)) failure("端末証明書を使用できません")
                }
            }
        }
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        response: WebResourceResponse,
    ) {
        if (isCurrent(view) && request.isForMainFrame && response.statusCode == 403) {
            failure("管理端末が許可されていません。失効・期限・登録状態を確認してください")
        }
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        if (isCurrent(view) && request.isForMainFrame) {
            failure("管理画面に接続できません。Tailscaleと証明書を確認してください")
        }
    }
}
