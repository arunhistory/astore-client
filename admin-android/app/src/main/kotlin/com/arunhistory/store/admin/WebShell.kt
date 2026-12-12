package com.arunhistory.store.admin

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

internal class WebShell(
    private val activity: Activity,
    private val policy: AdminPolicy,
    private val keys: DeviceKeys,
    private val unlock: ((Boolean) -> Unit) -> Unit,
    private val failure: (String) -> Unit,
) {
    @Volatile
    var webView: WebView? = null
        private set
    private var fileResult: ValueCallback<Array<Uri>>? = null
    private var refreshOnReturn = false

    fun create(): WebView {
        check(webView == null)
        WebView.setWebContentsDebuggingEnabled(false)
        val view = WebView(activity)
        webView = view
        view.settings.apply {
            javaScriptEnabled = true // 既存管理画面はSvelteKitのSPA。
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            safeBrowsingEnabled = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            setGeolocationEnabled(false)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.webViewClient =
            AdminWebClient(
                policy,
                keys,
                unlock,
                ::customTab,
                failure,
            ) { candidate -> webView === candidate }
        view.webChromeClient =
            object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView,
                    callback: ValueCallback<Array<Uri>>,
                    params: FileChooserParams,
                ): Boolean {
                    fileResult?.onReceiveValue(null)
                    fileResult = null
                    // 既存のリリース登録画面のファイル選択。端末の文書選択に限定。
                    if (this@WebShell.webView !== webView) {
                        callback.onReceiveValue(null)
                        return true
                    }
                    val intent =
                        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(
                                Intent.EXTRA_ALLOW_MULTIPLE,
                                params.mode == FileChooserParams.MODE_OPEN_MULTIPLE,
                            )
                        }
                    return try {
                        fileResult = callback
                        activity.startActivityForResult(intent, FILE_REQUEST)
                        true
                    } catch (_: ActivityNotFoundException) {
                        fileResult = null
                        callback.onReceiveValue(null)
                        true
                    }
                }
            }
        view.setDownloadListener { _, _, _, _, _ ->
            failure("管理画面の外部ダウンロードは許可されていません")
        }
        return view
    }

    fun fileSelected(
        result: Int,
        intent: Intent?,
    ) {
        val callback = fileResult ?: return
        fileResult = null
        val values = mutableListOf<Uri>()
        if (result == Activity.RESULT_OK && intent != null) {
            intent.data?.let { values.add(it) }
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { values.add(it) }
                }
            }
        }
        callback.onReceiveValue(
            values.distinct().takeIf {
                it.isNotEmpty() && it.all { uri -> uri.scheme == "content" }
            }?.toTypedArray(),
        )
    }

    private fun customTab(uri: Uri) {
        if (!policy.external(uri.toString())) return
        val browser = CustomTabsClient.getPackageName(activity, null)
        if (browser == null) {
            failure("Custom Tab対応ブラウザが必要です")
            return
        }
        try {
            CustomTabsIntent.Builder().build().apply {
                intent.setPackage(browser)
            }.launchUrl(activity, uri)
            refreshOnReturn = true
        } catch (_: ActivityNotFoundException) {
            failure("GitHubの画面を開けません")
        }
    }

    fun resume() {
        val view = webView ?: return
        view.visibility = android.view.View.VISIBLE
        view.onResume()
        if (refreshOnReturn) {
            refreshOnReturn = false
            val current = view.url
            if (current != null && policy.adminResource(current)) view.reload()
        }
    }

    fun destroy() {
        fileResult?.onReceiveValue(null)
        fileResult = null
        val view = webView ?: return
        webView = null
        view.stopLoading()
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        view.clearHistory()
        view.destroy()
    }

    companion object {
        const val FILE_REQUEST = 3101
    }
}
