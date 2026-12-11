package dev.pambudi.streaktok.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.pambudi.streaktok.data.AppStore
import org.json.JSONObject

/**
 * Read-only experiment: can the logged-in WebView turn a username into TikTok's permanent user ID,
 * and that ID back into the current username? Sends nothing; every finding goes to the log.
 * Everything runs inside the WebView, so the session cookie never leaves the device.
 */
object IdProbe {
    private const val TAG = "IDTEST"
    private const val TIMEOUT_MS = 90_000L

    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null

    val isRunning: Boolean get() = webView != null

    /** Starts the probe with the first enabled one-to-one chat. Returns false if it cannot start. */
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun start(context: Context): Boolean {
        if (isRunning || StreakService.isRunning) return false
        val chat = AppStore.enabledChats().firstOrNull { !it.isGroup }
            ?: AppStore.chats.value.firstOrNull { !it.isGroup }
        if (chat == null) {
            AppStore.log(TAG, "-", "No friend chat to test with; add one first")
            return false
        }
        val username = chat.username.removePrefix("@").trim()
        AppStore.log(TAG, "@$username", "Starting ID test (read-only, nothing is sent)")

        val wv = WebView(context.applicationContext)
        webView = wv
        Session.configure(wv, Session.userAgent())
        val density = context.resources.displayMetrics.density
        wv.layout(0, 0, (1920 * density).toInt(), (1080 * density).toInt())
        wv.addJavascriptInterface(Bridge(), "StreakProbe")
        var injected = false
        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                AppStore.log(TAG, "page", "Loading $url")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (injected || url?.contains("tiktok.com/messages") != true) return
                injected = true
                main.postDelayed({ webView?.evaluateJavascript(script(username), null) }, 3000)
            }
        }
        wv.loadUrl(Session.MESSAGES_URL)
        main.postDelayed({
            if (webView === wv) {
                AppStore.log(TAG, "-", "Gave up after ${TIMEOUT_MS / 1000}s (page never answered)")
                finish()
            }
        }, TIMEOUT_MS)
        return true
    }

    private fun finish() {
        val wv = webView ?: return
        webView = null
        runCatching {
            wv.stopLoading()
            wv.removeJavascriptInterface("StreakProbe")
            wv.destroy()
        }
        AppStore.log(TAG, "-", "ID test finished")
        AppStore.flushLog()
    }

    private class Bridge {
        @JavascriptInterface
        fun log(msg: String) = AppStore.log(TAG, "js", msg)

        @JavascriptInterface
        fun done() = main.post { finish() }.let { }
    }

    private fun script(username: String): String = """
(async function () {
  var P = window.StreakProbe;
  function log(m) { try { P.log(String(m)); } catch (e) {} }
  function short(s, n) { s = String(s); return s.length > n ? s.slice(0, n) + '…' : s; }
  var name = ${JSONObject.quote(username)};
  var id = null;

  // 1. username -> permanent ID, from the profile page's embedded data
  try {
    var r = await fetch('/@' + encodeURIComponent(name) + '?lang=en', { credentials: 'include' });
    var html = await r.text();
    log('1 profile page: HTTP ' + r.status + ', ' + html.length + ' chars, final URL ' + r.url);
    if (/captcha|verify/i.test(html.slice(0, 4000))) log('1 note: the page mentions captcha/verify');
    var m = html.match(/<script[^>]+id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>([\s\S]*?)<\/script>/);
    if (!m) { log('1 FAIL: no __UNIVERSAL_DATA_FOR_REHYDRATION__ block'); }
    else {
      var scope = (JSON.parse(m[1]) || {}).__DEFAULT_SCOPE__ || {};
      log('1 data scopes: ' + short(Object.keys(scope).join(', '), 300));
      var ud = scope['webapp.user-detail'] || {};
      var u = ((ud.userInfo || {}).user) || {};
      log('1 user-detail statusCode=' + ud.statusCode + ', uniqueId=' + u.uniqueId + ', id=' + u.id + ', secUid ' + (u.secUid ? 'present' : 'missing'));
      if (u.id && String(u.uniqueId || '').toLowerCase() === name.toLowerCase()) { id = String(u.id); log('1 OK: ID found and username matches'); }
      else log('1 FAIL: no ID, or the username does not match');
    }
  } catch (e) { log('1 ERROR: ' + e); }

  // 2. ID -> current username, through the inbox's own profile endpoint
  if (id) {
    try {
      var url = '/tiktok/v1/im/user/profile/?aid=1988&user_ids=' + encodeURIComponent(JSON.stringify([id]));
      var r2 = await fetch(url, { credentials: 'include' });
      var t2 = await r2.text();
      log('2 im/user/profile: HTTP ' + r2.status + ', ' + t2.length + ' chars');
      var j = JSON.parse(t2);
      log('2 status_code=' + j.status_code + ', top keys: ' + Object.keys(j).join(', '));
      var first = (j.users || [])[0];
      if (!first) log('2 FAIL: no users in the answer: ' + short(t2, 300));
      else {
        log('2 user keys: ' + Object.keys(first).join(', '));
        var p = first.im_user_profile || first;
        log('2 profile keys: ' + short(Object.keys(p).join(', '), 400));
        log('2 unique_id=' + p.unique_id + ', nick_name=' + p.nick_name + ', uid=' + (p.uid || p.user_id || p.id || first.uid || first.user_id || '?'));
        log(String(p.unique_id || '').toLowerCase() === name.toLowerCase() ? '2 OK: ID maps back to the same username' : '2 MISMATCH: different username came back');
      }
    } catch (e) { log('2 ERROR: ' + e); }
  } else log('2 skipped: no ID from step 1');

  // 3. Can the streak list (other domain) be reached at all? Read-only.
  try {
    var r3 = await fetch('https://api.tiktokv.com/tiktok/v1/im/streaks/get?aid=1988', { credentials: 'include' });
    var b3 = await r3.arrayBuffer();
    log('3 streaks/get: HTTP ' + r3.status + ', ' + b3.byteLength + ' bytes, type ' + r3.headers.get('content-type'));
  } catch (e) { log('3 streaks/get blocked: ' + e); }

  try { P.done(); } catch (e) {}
})();
""".trimIndent()
}
