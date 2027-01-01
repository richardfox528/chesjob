package com.rich.chester_app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rich.chester_app.R
import com.rich.chester_app.data.isAllowedExternalScheme
import com.rich.chester_app.data.isAllowedWebScheme
import com.rich.chester_app.data.normalizeWebUrl

// Public job pages need JavaScript; file/content access, mixed content, pop-ups, and third-party
// cookies stay disabled to limit the WebView surface.
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InternalBrowserScreen(
    url: String,
    onPageTitleChanged: (String) -> Unit,
    onWebViewChanged: (WebView?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val targetUrl = remember(url) { normalizeWebUrl(url) ?: "about:blank" }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember(targetUrl) { mutableStateOf(targetUrl) }
    var progress by remember(targetUrl) { mutableIntStateOf(0) }
    var pageError by remember(targetUrl) { mutableStateOf(value = false) }
    var canGoBack by remember(targetUrl) { mutableStateOf(value = false) }
    var canGoForward by remember(targetUrl) { mutableStateOf(value = false) }

    fun syncHistoryState(view: WebView?) {
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }

    DisposableEffect(targetUrl) {
        onDispose {
            webViewRef?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
            webViewRef = null
            onWebViewChanged(null)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = currentUrl,
            modifier = Modifier.padding(horizontal = 16.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = { webViewRef?.goBack() },
                enabled = canGoBack,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.browser_back),
                )
            }
            IconButton(
                onClick = { webViewRef?.goForward() },
                enabled = canGoForward,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.browser_forward),
                )
            }
            IconButton(
                onClick = { webViewRef?.reload() },
                enabled = webViewRef != null,
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.browser_reload),
                )
            }
        }
        if ((progress in 1..99)) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                        userAgentString =
                            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    }

                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val scheme = request.url.scheme
                            if (isAllowedWebScheme(scheme)) {
                                return false
                            }
                            if (isAllowedExternalScheme(scheme)) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                                } catch (_: Exception) {
                                    pageError = true
                                }
                            }
                            return true
                        }

                        override fun onPageStarted(
                            view: WebView,
                            pageUrl: String?,
                            favicon: Bitmap?,
                        ) {
                            pageError = false
                            pageUrl?.let { currentUrl = it }
                            syncHistoryState(view)
                        }

                        override fun onPageFinished(view: WebView, pageUrl: String?) {
                            progress = 100
                            view.title?.takeIf(String::isNotBlank)?.let(onPageTitleChanged)
                            view.url?.let { currentUrl = it }
                            syncHistoryState(view)
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            url?.let { currentUrl = it }
                            syncHistoryState(view)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            if (request.isForMainFrame) {
                                pageError = true
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView,
                            handler: SslErrorHandler,
                            error: SslError,
                        ) {
                            pageError = true
                            handler.cancel()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, value: Int) {
                            progress = value
                        }
                    }
                    loadUrl(targetUrl)
                    webViewRef = this
                    onWebViewChanged(this)
                }
            },
        ) { view ->
            val activeUrl = view.url
            if (activeUrl == null || (!activeUrl.equals(targetUrl, ignoreCase = true) && activeUrl == "about:blank")) {
                view.loadUrl(targetUrl)
            }
            syncHistoryState(view)
        }
        if (pageError) {
            Text(
                stringResource(R.string.browser_load_error),
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
