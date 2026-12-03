@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.engine.Session
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var done by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    fun finish() {
        if (done) return
        done = true
        Session.markLoggedIn()
        if (!AppStore.settings.value.scheduled && AppStore.settings.value.onboardingDone) {
            Scheduler.scheduleNextRun(context)
        }
        Toast.makeText(context, R.string.login_success, Toast.LENGTH_SHORT).show()
        onClose()
    }

    // A session that already exists finishes the screen without typing anything.
    LaunchedEffect(Unit) {
        delay(800)
        if (Session.hasSessionCookie()) finish()
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                onPause()
                destroy()
            }
            webView = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.login_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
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
                        // Without explicit MATCH_PARENT the WebView reports a wrong viewport height, so TikTok's
                        // full-height login layout renders empty (black body, sheet stuck off-screen).
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        Session.configure(this, Session.DESKTOP_USER_AGENT)
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                                val level = message?.messageLevel()
                                if (level == ConsoleMessage.MessageLevel.ERROR || level == ConsoleMessage.MessageLevel.WARNING) {
                                    AppStore.log("LOGIN", "console:$level", message.message().take(300))
                                }
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loading = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                AppStore.log("LOGIN", "-", "Loaded ${url?.take(120)}")
                                // Snapshot of what the page shows, to debug blank login pages.
                                view?.evaluateJavascript(
                                    "(function(){var b=document.body;return (b?b.innerText.length:0)+'|'+document.querySelectorAll('iframe').length+'|'+(b?b.innerText.slice(0,160):'')})()",
                                ) { AppStore.log("LOGIN", "page", it.take(220)) }
                                AppStore.flushLog()
                                if (Session.hasSessionCookie()) finish()
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    AppStore.log("LOGIN", "-", "Error ${error?.errorCode}: ${error?.description}")
                                }
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val url = request?.url?.toString() ?: return false
                                if (url.startsWith("http", ignoreCase = true)) return false
                                Session.redirectForCustomScheme(url)?.let { view?.loadUrl(it) }
                                return true
                            }
                        }
                        // Timers are process-wide in WebView; make sure page animations and scripts run.
                        resumeTimers()
                        onResume()
                        AppStore.log("LOGIN", "-", "WebView ${android.webkit.WebView.getCurrentWebViewPackage()?.versionName}")
                        loadUrl(Session.LOGIN_URL)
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
