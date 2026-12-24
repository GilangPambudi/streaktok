@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.engine.Session

/**
 * TikTok in a visible WebView with the app's own session, laid out at desktop width like the hidden
 * one the engine uses. Every page opened is written to the log, and "Record page" writes a snapshot
 * of the page's structure there. Nothing leaves the device.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun BrowserScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var url by remember { mutableStateOf(Session.MESSAGES_URL) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val dumpJs = remember { context.assets.open("page_dump.js").bufferedReader().use { it.readText() } }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                removeJavascriptInterface("StreakBrowser")
                loadUrl("about:blank")
                onPause()
                destroy()
            }
            webView = null
            AppStore.flushLog()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.browser_title))
                        Text(
                            url.removePrefix("https://").removePrefix("www."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = {
                        webView?.evaluateJavascript(dumpJs, null)
                        Toast.makeText(context, R.string.browser_recorded, Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.Code, stringResource(R.string.browser_record)) }
                    IconButton(onClick = { loading = true; webView?.reload() }) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        Session.configure(this, Session.DESKTOP_USER_AGENT)
                        settings.apply {
                            // Desktop-width page, zoomed out to fit; pinch to zoom in.
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                        }
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun log(message: String?) = AppStore.log("BROWSE", "dump", message.orEmpty().take(2000))
                        }, "StreakBrowser")
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, u: String?, favicon: Bitmap?) {
                                loading = true
                            }

                            override fun onPageFinished(view: WebView?, u: String?) {
                                loading = false
                                // TikTok asks for a phone-width layout; widen it to the desktop size the engine sees.
                                view?.evaluateJavascript(WIDE_VIEWPORT_JS, null)
                            }

                            // Also fires for in-page navigation (opening a chat changes the URL without a reload).
                            override fun doUpdateVisitedHistory(view: WebView?, u: String?, isReload: Boolean) {
                                if (u.isNullOrEmpty() || u == "about:blank") return
                                url = u
                                AppStore.log("BROWSE", "-", "Opened ${u.take(200)}")
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val target = request?.url?.toString() ?: return false
                                if (target.startsWith("http", ignoreCase = true)) return false
                                Session.redirectForCustomScheme(target)?.let { view?.loadUrl(it) }
                                return true
                            }
                        }
                        resumeTimers()
                        onResume()
                        AppStore.log("BROWSE", "-", "In-app browser opened")
                        loadUrl(Session.MESSAGES_URL)
                        webView = this
                    }
                },
            )
            if (loading) {
                ContainedLoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
            }
        }
    }
}

private const val WIDE_VIEWPORT_JS = """
(function(){
  var m = document.querySelector('meta[name="viewport"]');
  if (!m) { m = document.createElement('meta'); m.name = 'viewport'; document.head.appendChild(m); }
  m.setAttribute('content', 'width=1920');
})();
"""
