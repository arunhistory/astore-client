package com.arunhistory.store

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.arunhistory.penace.shared.PurchasePolicy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentWebSheet(
    url: String,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val view =
        remember(url) {
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                webViewClient =
                    object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val destination = request.url
                            when (PaymentRules.route(destination.toString())) {
                                PaymentRoute.INSIDE -> return false
                                PaymentRoute.CLOSE -> {
                                    close()
                                    return true
                                }
                                PaymentRoute.BLOCK -> return true
                                PaymentRoute.EXTERNAL -> Unit
                            }
                            if (!request.isForMainFrame) return true
                            // 外部アプリへの遷移は閲覧用Intentに限定し、受信したextrasやcomponentは渡さない。
                            val data =
                                if (destination.scheme == "intent") {
                                    runCatching { Intent.parseUri(destination.toString(), Intent.URI_INTENT_SCHEME).data }.getOrNull()
                                } else {
                                    destination
                                }
                            if (data?.scheme == "paypay") {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(data.toString()))
                                            .addCategory(Intent.CATEGORY_BROWSABLE),
                                    )
                                }
                            }
                            return true
                        }

                        override fun onPageFinished(
                            view: WebView,
                            url: String,
                        ) {
                            if (PurchasePolicy.isReturnUrl(url)) close()
                        }
                    }
            }
        }
    DisposableEffect(view) {
        var active = true
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies {
            if (active && validPaymentPage(url)) view.loadUrl(url)
        }
        onDispose {
            active = false
            view.stopLoading()
            view.clearHistory()
            view.clearCache(true)
            view.destroy()
            cookies.removeAllCookies(null)
            cookies.flush()
        }
    }
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f))
    }
}
