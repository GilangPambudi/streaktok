package dev.pambudi.streaktok.engine

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.ServiceCompat
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.data.ChatPriority
import dev.pambudi.streaktok.data.ChatResult
import dev.pambudi.streaktok.data.ChatTarget
import dev.pambudi.streaktok.data.LiveRun
import dev.pambudi.streaktok.data.RunRecord
import dev.pambudi.streaktok.data.StreakMessages

/**
 * Foreground service that opens tiktok.com/messages in a hidden WebView and sends one message per chat
 * by injecting tiktok_automation.js. Ported from the original StreakService (Jon2G/TiktokStreakSaver).
 */
class StreakService : Service() {

    companion object {
        const val ACTION_STOP = "dev.pambudi.streaktok.action.STOP"
        private const val MAX_ATTEMPTS_PER_CHAT = 4
        private const val USER_NOT_FOUND = "User not found in chat list"
        private const val STEP_DELAY_MS = 3000L
        private const val ATTEMPT_TIMEOUT_MS = 4 * 60 * 1000L
        private const val RUN_TIMEOUT_MS = 20 * 60 * 1000L
        private const val RELOAD_WAIT_MS = 10_000L

        @Volatile
        var isRunning = false
            private set
        private val runLock = Any()
    }

    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var baseScript = ""

    private var queue: List<String> = emptyList() // chat ids, in send order
    private var index = 0
    private var attempts = 0
    private var targetIds: Set<String>? = null
    private var manualRun = false
    private var globalRun = false
    private var notDueCount = 0
    private var results = mutableListOf<ChatResult>()
    private var disabled = mutableListOf<String>()
    private var skippedAlreadySent = 0
    private var startedAt = 0L
    private var automationStarted = false
    private var cancelRequested = false
    private var completed = false
    /** Set after a timeout: the old script may still be clicking, so the page is reloaded before the next chat. */
    private var reloadBeforeNext = false

    private var shuffled: MutableList<String>? = null
    private var shuffledIndex = 0

    // The script may still be working when this fires, so it is not retried (a retry could send twice).
    private val attemptTimeout = Runnable {
        if (completed || cancelRequested) return@Runnable
        val chat = currentChat() ?: return@Runnable
        AppStore.log("TIMEOUT", chat.handleLabel, "No answer from the page")
        reloadBeforeNext = true
        recordFailure(chat, "No answer from the page")
    }
    private val runTimeout = Runnable { complete(false, "Run timed out") }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppStore.init(this)
        Notifier.createChannels(this)
        acquireWakeLock()
        goForeground(getString(R.string.notif_preparing))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground(getString(R.string.notif_preparing))

        if (intent?.action == ACTION_STOP) {
            cancelRequested = true
            AppStore.log("SYSTEM", "-", "Stop requested by user")
            // End the running script right away instead of when the service is torn down.
            main.post { runCatching { webView?.stopLoading(); webView?.loadUrl("about:blank") } }
            complete(false, "Run stopped by user")
            return START_NOT_STICKY
        }

        synchronized(runLock) {
            if (isRunning) {
                AppStore.log("SYSTEM", "-", "Start ignored — a run is already active")
                return START_NOT_STICKY
            }
            isRunning = true
        }

        targetIds = intent?.getStringExtra(Scheduler.EXTRA_TARGET_IDS)
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
            ?.takeIf { it.isNotEmpty() }
        manualRun = intent?.getBooleanExtra(Scheduler.EXTRA_MANUAL, false) ?: false
        cancelRequested = false
        completed = false
        main.post { startAutomation() }
        // Sticky: if Android kills the service mid-run, it is recreated and the run starts again.
        return START_STICKY
    }

    override fun onDestroy() {
        synchronized(runLock) { isRunning = false }
        main.removeCallbacks(attemptTimeout)
        main.removeCallbacks(runTimeout)
        AppStore.setLive(LiveRun())
        releaseWakeLock()
        destroyWebView()
        super.onDestroy()
    }

    // ── Setup ──────────────────────────────────────────────────────────────

    private fun goForeground(text: String) {
        runCatching {
            ServiceCompat.startForeground(
                this, Notifier.ID_PROGRESS, Notifier.progress(this, text),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        }.onFailure { AppStore.log("SYSTEM", "-", "startForeground failed: ${it.message}") }
    }

    private fun acquireWakeLock() {
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "StreakTok::Run")
            ?.apply { acquire(30L * 60 * 1000) }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun startAutomation() {
        try {
            AppStore.startNewLog()
            startedAt = System.currentTimeMillis()
            index = 0
            attempts = 0
            results = mutableListOf()
            disabled = mutableListOf()
            skippedAlreadySent = 0
            automationStarted = false

            val targeted = targetIds
            var candidates = AppStore.enabledChats()
            if (targeted != null) {
                candidates = candidates.filter { it.id in targeted }
                AppStore.log("SYSTEM", "-", "Targeted retry: ${targeted.size} ids, ${candidates.size} matched")
            }

            // A run serves the app-wide schedule when its slot has come, or when started by hand.
            globalRun = targeted == null && (manualRun || Scheduler.isGlobalDue())
            notDueCount = 0
            val now = java.time.LocalDateTime.now()
            val toSend = mutableListOf<ChatTarget>()
            for (chat in candidates) {
                if (targeted == null && chat.sentToday()) {
                    skippedAlreadySent++
                    AppStore.log("SKIP", chat.handleLabel, "Already sent today")
                } else if (targeted == null && !manualRun && !Scheduler.isDue(chat, now, globalRun)) {
                    notDueCount++
                    AppStore.log("SKIP", chat.handleLabel, "Not its time yet")
                } else {
                    toSend += chat
                }
            }
            queue = applyPriority(toSend).map { it.id }

            val settings = AppStore.settings.value
            shuffled = if (settings.randomizeMessages) StreakMessages.builtIn.shuffled().toMutableList() else null
            shuffledIndex = 0

            AppStore.log("SYSTEM", "-", "Starting: ${queue.size} to send, $skippedAlreadySent already sent today")
            publishLive(null, getString(R.string.notif_preparing))

            if (queue.isEmpty()) {
                val msg = when {
                    notDueCount > 0 && skippedAlreadySent == 0 -> "Nothing due yet"
                    skippedAlreadySent > 0 -> "All due chats already sent today"
                    targeted != null -> "No matching enabled chats to retry"
                    else -> "No chats configured"
                }
                complete(skippedAlreadySent > 0 || notDueCount > 0, msg, quiet = true)
                return
            }

            if (!NetworkCheck.hasInternet(this)) {
                completeNoNetwork()
                return
            }

            baseScript = assets.open("tiktok_automation.js").bufferedReader().use { reader ->
                reader.readLines()
                    .filterNot { it.trimStart().startsWith("//") }
                    .joinToString("\n")
                    // Collapse spaces but keep line breaks: a comment at the end of a line must not swallow the code after it.
                    .replace(Regex("[ \\t]+"), " ")
                    .trim()
            }

            main.postDelayed(runTimeout, RUN_TIMEOUT_MS)
            createWebView()
        } catch (e: Exception) {
            complete(false, "Error starting: ${e.message}")
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun createWebView() {
        try {
            val wv = WebView(this)
            webView = wv
            wv.resumeTimers()
            Session.configure(wv, Session.userAgent())
            wv.settings.apply {
                setSupportZoom(false)
                builtInZoomControls = false
                useWideViewPort = false
                loadWithOverviewMode = false
            }
            wv.setInitialScale(100)
            // layout() takes physical pixels: scale a 1920×1080 CSS viewport by density so
            // TikTok's virtualised inbox renders at full desktop size.
            val density = resources.displayMetrics.density
            wv.layout(0, 0, (1920 * density).toInt(), (1080 * density).toInt())
            wv.webViewClient = Client()
            wv.addJavascriptInterface(Bridge(), "StreakApp")
            Notifier.updateProgress(this, getString(R.string.notif_connecting))
            wv.loadUrl(Session.MESSAGES_URL)

            main.postDelayed({
                if (completed) return@postDelayed
                if (!(webView?.url ?: "").contains("tiktok.com/messages")) {
                    webView?.loadUrl(Session.MESSAGES_URL)
                    main.postDelayed({
                        if (!completed && !(webView?.url ?: "").contains("tiktok.com/messages")) {
                            complete(false, "Could not open tiktok.com/messages")
                        }
                    }, 5000)
                }
            }, 5000)
        } catch (e: Exception) {
            complete(false, "Error creating WebView: ${e.message}")
        }
    }

    private fun destroyWebView() {
        val wv = webView ?: return
        webView = null
        main.post {
            runCatching {
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    private fun applyPriority(list: List<ChatTarget>): List<ChatTarget> {
        val p = AppStore.settings.value.chatPriority
        if (p == ChatPriority.MIXED) return list
        val groupsFirst = p == ChatPriority.GROUPS_FIRST
        AppStore.log("SYSTEM", "-", "Chat priority: $p")
        return list.sortedBy { if (it.isGroup == groupsFirst) 0 else 1 } // stable sort keeps order within each kind
    }

    // ── Page and send loop ────────────────────────────────────────────────

    private fun onPageLoaded(url: String) {
        if (completed) return
        when {
            url.contains("tiktok.com/messages") -> {
                if (automationStarted) return
                automationStarted = true
                AppStore.log("NAVIGATION", "-", "Messages page ready")
                main.postDelayed({ processNext() }, STEP_DELAY_MS)
            }
            url.contains("login") -> {
                AppStore.log("NAVIGATION", "-", "TikTok login required")
                AppStore.setSessionValid(false)
                Notifier.loginNeeded(this)
                complete(false, "TikTok login required. Log in again from the app.")
            }
        }
    }

    private fun currentChat(): ChatTarget? {
        val id = queue.getOrNull(index) ?: return null
        return AppStore.chats.value.firstOrNull { it.id == id }
    }

    private fun currentLabel(): String = currentChat()?.handleLabel ?: "-"

    private fun processNext() {
        if (cancelRequested || completed) return

        if (!AppStore.settings.value.skipUnreachable) {
            results.firstOrNull { !it.success }?.let {
                complete(false, "Run stopped: ${it.error}")
                return
            }
        }

        if (index >= queue.size) {
            val allOk = results.all { it.success }
            val sent = results.count { it.success }
            complete(allOk, if (allOk) "All messages sent" else "$sent of ${results.size} sent")
            return
        }

        val chat = currentChat()
        if (chat == null) {
            index++
            main.postDelayed({ processNext() }, 500)
            return
        }
        AppStore.log("PROCESS", chat.handleLabel, "Sending")
        sendCurrent()
    }

    private fun nextMessage(): String {
        val pool = shuffled
        if (pool.isNullOrEmpty()) return AppStore.settings.value.message.ifBlank { "\uD83D\uDD25" }
        val msg = pool[shuffledIndex % pool.size]
        shuffledIndex++
        if (shuffledIndex >= pool.size) {
            pool.shuffle()
            shuffledIndex = 0
        }
        return msg
    }

    private fun sendCurrent() {
        if (cancelRequested || completed) return
        val chat = currentChat() ?: return processNext()
        val target = chat.target
        publishLive(chat.handleLabel, getString(R.string.notif_processing, index + 1, queue.size, chat.handleLabel))
        Notifier.updateProgress(this, getString(R.string.notif_processing, index + 1, queue.size, chat.handleLabel), index, queue.size)

        if (target.isBlank()) {
            recordFailure(chat, if (chat.isGroup) "Group name is empty" else "Username is empty")
            return
        }

        if (reloadBeforeNext) {
            // Loading the inbox again ends the timed-out script, so two scripts never click at once.
            reloadBeforeNext = false
            AppStore.log("NAVIGATION", "-", "Reloading the inbox to stop the previous script")
            webView?.stopLoading()
            webView?.loadUrl(Session.MESSAGES_URL)
            main.postDelayed({ sendCurrent() }, RELOAD_WAIT_MS)
            return
        }

        val js = baseScript
            .replace("[UserName]", escapeJs(target))
            .replace("[Message]", escapeJs(nextMessage()).replace("\n", "\\n"))
            .replace("[IsGroup]", if (chat.isGroup) "true" else "false")
        main.removeCallbacks(attemptTimeout)
        main.postDelayed(attemptTimeout, ATTEMPT_TIMEOUT_MS)
        webView?.evaluateJavascript(js, null)
    }

    private fun escapeJs(s: String) = s.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")

    /** Called from JS (through [Bridge]) on the main thread. */
    private fun onMessageResult(reported: String, success: Boolean, error: String) {
        if (cancelRequested || completed) return
        main.removeCallbacks(attemptTimeout)
        val chat = currentChat() ?: return processNext()

        if (!reported.equals(chat.target, ignoreCase = true) && reported.isNotEmpty()) {
            // The script reports the target it was given, so a different one is a late answer for an earlier
            // chat (after a timeout). Ignoring it avoids starting a second script for the current chat.
            AppStore.log("WARN", "@$reported", "Late answer ignored; still waiting for ${chat.handleLabel}")
            main.postDelayed(attemptTimeout, ATTEMPT_TIMEOUT_MS)
            return
        }

        if (!success) {
            attempts++
            if (attempts < MAX_ATTEMPTS_PER_CHAT) {
                AppStore.log("RETRY", chat.handleLabel, "Attempt $attempts/$MAX_ATTEMPTS_PER_CHAT: $error")
                main.postDelayed({ sendCurrent() }, STEP_DELAY_MS)
                return
            }
            recordFailure(chat, error.ifBlank { "Unknown error" })
            return
        }

        AppStore.updateChat(chat.id) {
            it.copy(successCount = it.successCount + 1, consecutiveFailures = 0, lastSentAt = System.currentTimeMillis())
        }
        results += ChatResult(chat.id, chat.handleLabel, true)
        AppStore.log("SUCCESS", chat.handleLabel, "Message sent")
        advance(getString(R.string.notif_sent, index + 1, queue.size, chat.handleLabel))
    }

    private fun recordFailure(chat: ChatTarget, error: String) {
        AppStore.log("FAIL", chat.handleLabel, error)
        val skip = AppStore.settings.value.skipUnreachable
        AppStore.updateChat(chat.id) {
            val failed = it.copy(failureCount = it.failureCount + 1, consecutiveFailures = it.consecutiveFailures + 1)
            if (skip && error == USER_NOT_FOUND && failed.consecutiveFailures >= 3) {
                disabled += chat.handleLabel
                AppStore.log("DISABLED", chat.handleLabel, "Not found in the chat list after 3 runs — disabled")
                failed.copy(enabled = false)
            } else {
                failed
            }
        }
        results += ChatResult(chat.id, chat.handleLabel, false, error)
        advance(getString(R.string.notif_failed, index + 1, queue.size, chat.handleLabel))
    }

    private fun advance(progressText: String) {
        index++
        attempts = 0
        Notifier.updateProgress(this, progressText, index, queue.size)
        main.postDelayed({ processNext() }, if (index < queue.size) STEP_DELAY_MS else 1000L)
    }

    private fun publishLive(label: String?, status: String) {
        AppStore.setLive(LiveRun(running = true, index = index, total = queue.size, currentLabel = label, status = status))
    }

    // ── Completion ─────────────────────────────────────────────────────────

    private fun completeNoNetwork() {
        if (completed) return
        completed = true
        try {
            AppStore.addRun(record(false, "Skipped: no Wi-Fi or mobile data"))
            val max = AppStore.MAX_RETRIES_PER_DAY
            val attempt = Scheduler.tryScheduleRetryOrGiveUp(this, AppStore.REASON_NO_NETWORK)
            if (attempt > 0) {
                Notifier.status(this, getString(R.string.notif_offline_title), getString(R.string.notif_offline_retry, attempt, max))
            } else {
                Notifier.status(this, getString(R.string.notif_offline_giveup_title), getString(R.string.notif_offline_giveup, max))
                Notifier.manualSendNeeded(this, pendingTodayLabels())
            }
            AppStore.log("SYSTEM", "-", "No network — run skipped (retry $attempt/$max)")
        } finally {
            shutdown()
        }
    }

    private fun complete(success: Boolean, message: String, quiet: Boolean = false) {
        if (completed) {
            shutdown()
            return
        }
        completed = true
        try {
            main.removeCallbacks(attemptTimeout)
            main.removeCallbacks(runTimeout)
            // A run with nothing to send leaves no history entry and no notification.
            if (!quiet) AppStore.addRun(record(success, if (success) null else message))
            AppStore.setLastRunAt(System.currentTimeMillis())
            if (globalRun) AppStore.lastGlobalRunAt = System.currentTimeMillis()

            val ok = results.count { it.success }
            val failed = results.filter { !it.success }
            val parts = mutableListOf<String>()
            if (results.isNotEmpty()) parts += getString(R.string.summary_sent, ok, results.size)
            if (failed.isNotEmpty()) {
                val names = failed.map { it.label }.distinct()
                val shown = names.take(5).joinToString(", ") +
                    if (names.size > 5) ", " + getString(R.string.summary_more, names.size - 5) else ""
                parts += getString(R.string.summary_failed, failed.size) + " ($shown)"
            }
            if (disabled.isNotEmpty()) parts += getString(R.string.summary_disabled, disabled.size)
            if (skippedAlreadySent > 0) parts += getString(R.string.summary_already, skippedAlreadySent)
            val text = if (parts.isNotEmpty()) getString(R.string.summary_done, parts.joinToString(", "))
            else getString(R.string.summary_stopped, message)
            if (!quiet) Notifier.status(this, getString(R.string.app_name), text)

            if (AppStore.settings.value.scheduled && cancelRequested) {
                // A stop by the user is not a failure: no retry is spent, the schedule just carries on.
                AppStore.setLastRunFailed(false, null)
                Scheduler.rearm(this)
            } else if (AppStore.settings.value.scheduled) {
                val allOk = success && results.all { it.success }
                if (allOk) {
                    AppStore.resetTodayRetryCount()
                    AppStore.setLastRunFailed(false, null)
                    // Only a run that served the app-wide slot moves it on; own-time runs keep it.
                    if (globalRun) Scheduler.scheduleNextRun(this) else Scheduler.rearm(this)
                } else {
                    val attempt = Scheduler.tryScheduleRetryOrGiveUp(this, AppStore.REASON_SEND_ERROR)
                    if (attempt > 0) {
                        AppStore.log("SYSTEM", "-", "Errors — hourly retry $attempt/${AppStore.MAX_RETRIES_PER_DAY} scheduled")
                    } else {
                        AppStore.log("SYSTEM", "-", "Errors — retries used up for today")
                        Notifier.manualSendNeeded(this, pendingTodayLabels())
                    }
                }
            }
            AppStore.log("SYSTEM", "-", "Run complete: ${if (success) "success" else message}")
        } finally {
            shutdown()
        }
    }

    /** Enabled chats that still have no message today: what F15 asks to send by hand. */
    private fun pendingTodayLabels(): List<String> =
        AppStore.enabledChats().filterNot { it.sentToday() }.map { it.handleLabel }

    private fun record(success: Boolean, error: String?) = RunRecord(
        startedAt = startedAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
        durationMs = if (startedAt > 0) System.currentTimeMillis() - startedAt else 0,
        success = success,
        targetedRetry = targetIds != null,
        error = error,
        skippedAlreadySent = skippedAlreadySent,
        results = results.toList(),
    )

    private fun shutdown() {
        synchronized(runLock) { isRunning = false }
        AppStore.setLive(LiveRun())
        AppStore.flushLog()
        destroyWebView()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ── WebView plumbing ───────────────────────────────────────────────────

    private inner class Client : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (!url.isNullOrEmpty()) onPageLoaded(url)
        }

        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val uri = request?.url ?: return false
            if ((uri.encodedSchemeSpecificPart ?: "").startsWith("//aweme")) return true
            // Custom app schemes (snssdk://, intent://) break the WebView: block them.
            return uri.scheme?.startsWith("http") != true
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onMessageSent(username: String?, success: Boolean, error: String?) {
            main.post { onMessageResult(username.orEmpty(), success, error.orEmpty()) }
        }

        @JavascriptInterface
        fun log(message: String?) {
            AppStore.logRaw("[JS] ${message.orEmpty()}")
        }
    }
}
