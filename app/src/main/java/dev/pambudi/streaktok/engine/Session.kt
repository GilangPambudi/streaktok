package dev.pambudi.streaktok.engine

import android.webkit.CookieManager
import android.webkit.WebView
import dev.pambudi.streaktok.data.AppStore

/** TikTok login session kept in the WebView cookie store, shared by the login screen and the service. */
object Session {
    const val LOGIN_URL = "https://www.tiktok.com/login"
    const val MESSAGES_URL = "https://www.tiktok.com/messages?lang=en"

    /** Desktop Chrome identity: TikTok only serves the web inbox to desktop browsers. */
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val PHONE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-M236B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun userAgent(): String = AppStore.loginUserAgent ?: DESKTOP_USER_AGENT

    fun hasSessionCookie(): Boolean = runCatching {
        val cm = CookieManager.getInstance()
        val a = cm.getCookie("https://www.tiktok.com").orEmpty()
        val b = cm.getCookie("https://tiktok.com").orEmpty()
        a.contains("sessionid=") || b.contains("sessionid=")
    }.getOrDefault(false)

    fun configure(webView: WebView, userAgent: String) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            userAgentString = userAgent
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
    }

    fun flush() = runCatching { CookieManager.getInstance().flush() }

    fun markLoggedIn() {
        flush()
        AppStore.loginUserAgent = DESKTOP_USER_AGENT
        AppStore.setSessionValid(true)
    }

    fun logout() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        AppStore.setSessionValid(false)
    }

    /**
     * TikTok's login page may try to open its app through custom schemes (snssdk://, intent://).
     * Those crash the WebView, so they are blocked; an embedded http(s) target in params_url is followed instead.
     */
    fun redirectForCustomScheme(url: String): String? {
        val key = "params_url="
        val idx = url.indexOf(key)
        if (idx < 0) return null
        var rest = url.substring(idx + key.length)
        val amp = rest.indexOf('&')
        if (amp > 0) rest = rest.substring(0, amp)
        val decoded = runCatching { java.net.URLDecoder.decode(rest, "UTF-8") }.getOrNull() ?: return null
        return decoded.takeIf { it.startsWith("http", ignoreCase = true) }
    }
}
