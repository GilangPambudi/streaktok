@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
    var phoneLayout by remember { mutableStateOf(false) }

    // Fallback if the desktop page still stays blank: TikTok's phone login page.
    fun applyLayout(wv: WebView, phone: Boolean) {
        wv.settings.userAgentString = if (phone) Session.PHONE_USER_AGENT else Session.DESKTOP_USER_AGENT
        wv.settings.useWideViewPort = !phone
        wv.settings.loadWithOverviewMode = !phone
        AppStore.log("LOGIN", "-", if (phone) "Phone layout" else "Desktop layout")
    }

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
                    IconButton(onClick = {
                        val wv = webView ?: return@IconButton
                        phoneLayout = !phoneLayout
                        applyLayout(wv, phoneLayout)
                        loading = true
                        wv.loadUrl(Session.LOGIN_URL)
                    }) {
                        Icon(
                            if (phoneLayout) Icons.Filled.Computer else Icons.Filled.PhoneAndroid,
                            stringResource(if (phoneLayout) R.string.login_desktop_layout else R.string.login_phone_layout),
                        )
                    }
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
                        Session.configure(this, Session.DESKTOP_USER_AGENT)
                        // TikTok's desktop login renders an empty body in a phone-width viewport.
                        // Lay the page out at desktop width and let the user zoom, like a desktop browser.
                        settings.apply {
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            javaScriptCanOpenWindowsAutomatically = true
                            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        }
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
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            ) {
                Text(
                    stringResource(R.string.login_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
