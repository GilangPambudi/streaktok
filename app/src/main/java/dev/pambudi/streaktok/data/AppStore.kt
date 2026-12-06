package dev.pambudi.streaktok.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Single source of truth, shared by the UI and the background engine (same process).
 * Everything is kept in SharedPreferences (JSON for lists) so receivers and the service
 * can read it synchronously, and is mirrored into StateFlows for Compose.
 */
object AppStore {
    private const val PREFS = "streaktok"
    private const val MAX_RUNS = 100
    private const val MAX_LOG_LINES = 2000
    const val MAX_RETRIES_PER_DAY = 3

    const val REASON_NO_NETWORK = "no_network"
    const val REASON_SEND_ERROR = "send_error"

    private lateinit var prefs: SharedPreferences
    private lateinit var logFile: File
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _chats = MutableStateFlow<List<ChatTarget>>(emptyList())
    val chats: StateFlow<List<ChatTarget>> = _chats.asStateFlow()

    private val _runs = MutableStateFlow<List<RunRecord>>(emptyList())
    val runs: StateFlow<List<RunRecord>> = _runs.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _engine = MutableStateFlow(EngineState())
    val engine: StateFlow<EngineState> = _engine.asStateFlow()

    private val _live = MutableStateFlow(LiveRun())
    val live: StateFlow<LiveRun> = _live.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            logFile = File(context.applicationContext.filesDir, "run_log.txt")
            _chats.value = decodeList(prefs.getString(K_CHATS, null))
            _runs.value = decodeList(prefs.getString(K_RUNS, null))
            _settings.value = readSettings()
            _engine.value = readEngine()
            _logs.value = runCatching { logFile.readLines().takeLast(MAX_LOG_LINES) }.getOrDefault(emptyList())
            initialized = true
        }
    }

    // ── Chats ──────────────────────────────────────────────────────────────

    fun enabledChats(): List<ChatTarget> = _chats.value.filter { it.enabled }

    fun upsertChat(chat: ChatTarget) = synchronized(lock) {
        val list = _chats.value.toMutableList()
        val i = list.indexOfFirst { it.id == chat.id }
        if (i >= 0) list[i] = chat else list.add(chat)
        saveChats(list)
    }

    fun deleteChat(id: String) = synchronized(lock) { saveChats(_chats.value.filterNot { it.id == id }) }

    fun replaceChats(list: List<ChatTarget>) = synchronized(lock) { saveChats(list) }

    fun updateChat(id: String, change: (ChatTarget) -> ChatTarget) = synchronized(lock) {
        saveChats(_chats.value.map { if (it.id == id) change(it) else it })
    }

    private fun saveChats(list: List<ChatTarget>) {
        _chats.value = list
        prefs.edit().putString(K_CHATS, json.encodeToString(list)).commit()
    }

    fun exportChats(): String = json.encodeToString(_chats.value.map {
        it.copy(lastSentAt = null, successCount = 0, failureCount = 0, consecutiveFailures = 0)
    })

    /** Adds chats from an export file; entries with the same target and type are skipped. */
    fun importChats(text: String): Int = synchronized(lock) {
        val incoming: List<ChatTarget> = json.decodeFromString(text)
        val existing = _chats.value
        val keys = existing.map { it.isGroup to it.target.lowercase() }.toMutableSet()
        val added = incoming
            .filter { it.target.isNotBlank() }
            .filter { keys.add(it.isGroup to it.target.lowercase()) }
            .map { it.copy(id = java.util.UUID.randomUUID().toString()) }
        saveChats(existing + added)
        added.size
    }

    // ── Runs ───────────────────────────────────────────────────────────────

    fun addRun(run: RunRecord) = synchronized(lock) {
        val list = (listOf(run) + _runs.value).take(MAX_RUNS)
        _runs.value = list
        prefs.edit().putString(K_RUNS, json.encodeToString(list)).commit()
    }

    fun clearRuns() = synchronized(lock) {
        _runs.value = emptyList()
        prefs.edit().remove(K_RUNS).commit()
    }

    // ── Settings ───────────────────────────────────────────────────────────

    fun updateSettings(change: (AppSettings) -> AppSettings) = synchronized(lock) {
        val s = change(_settings.value)
        _settings.value = s
        prefs.edit()
            .putString(K_MESSAGE, s.message)
            .putBoolean(K_RANDOMIZE, s.randomizeMessages)
            .putInt(K_INTERVAL, s.intervalHours.coerceIn(1, 23))
            .putBoolean(K_FIXED, s.useFixedTime)
            .putString(K_FIXED_TIMES, normalizeTimes(s.fixedTimes).joinToString(","))
            .putString(K_PRIORITY, s.chatPriority.name)
            .putBoolean(K_SKIP, s.skipUnreachable)
            .putBoolean(K_BATTERY, s.sendOnBatteryLow)
            .putBoolean(K_SCHEDULED, s.scheduled)
            .putBoolean(K_ONBOARDED, s.onboardingDone)
            .putString(K_THEME, s.themeColor.name)
            .putString(K_NAV_STYLE, s.navStyle.name)
            .putString(K_TAB_ORDER, s.tabOrder.joinToString(",") { it.name })
            .putBoolean(K_NAV_AUTO_HIDE, s.navAutoHide)
            .commit()
    }

    private fun readSettings() = AppSettings(
        message = prefs.getString(K_MESSAGE, null) ?: AppSettings.DEFAULT_MESSAGE,
        randomizeMessages = prefs.getBoolean(K_RANDOMIZE, false),
        intervalHours = prefs.getInt(K_INTERVAL, AppSettings.DEFAULT_INTERVAL_HOURS),
        useFixedTime = prefs.getBoolean(K_FIXED, false),
        fixedTimes = readFixedTimes(),
        chatPriority = enumOrDefault(prefs.getString(K_PRIORITY, null), ChatPriority.MIXED),
        skipUnreachable = prefs.getBoolean(K_SKIP, true),
        sendOnBatteryLow = prefs.getBoolean(K_BATTERY, true),
        scheduled = prefs.getBoolean(K_SCHEDULED, false),
        onboardingDone = prefs.getBoolean(K_ONBOARDED, false),
        themeColor = enumOrDefault(prefs.getString(K_THEME, null), ThemeColor.WALLPAPER),
        navStyle = enumOrDefault(prefs.getString(K_NAV_STYLE, null), NavStyle.PILL),
        tabOrder = readTabOrder(),
        navAutoHide = prefs.getBoolean(K_NAV_AUTO_HIDE, false),
    )

    /** Saved order first; any tab missing from it (e.g. added later) goes at the end. */
    private fun readTabOrder(): List<MainTab> {
        val saved = prefs.getString(K_TAB_ORDER, null)?.split(',')
            ?.mapNotNull { name -> MainTab.entries.firstOrNull { it.name == name } }
            .orEmpty().distinct()
        return saved + MainTab.entries.filterNot { it in saved }
    }

    /** Moves a tab by [by] places, as Rivy's long-press drag does. */
    fun moveTab(tab: MainTab, by: Int) = updateSettings { s ->
        val order = s.tabOrder.toMutableList()
        val from = order.indexOf(tab)
        val to = (from + by).coerceIn(0, order.lastIndex)
        if (from < 0 || from == to) s else s.copy(tabOrder = order.apply { add(to, removeAt(from)) })
    }

    /** Sorted, unique, within a day; falls back to 19:00 when empty. */
    fun normalizeTimes(times: List<Int>): List<Int> =
        times.filter { it in 0 until 24 * 60 }.distinct().sorted().ifEmpty { listOf(AppSettings.DEFAULT_FIXED_TIME) }

    private fun readFixedTimes(): List<Int> {
        prefs.getString(K_FIXED_TIMES, null)?.let { raw ->
            return normalizeTimes(raw.split(',').mapNotNull { it.trim().toIntOrNull() })
        }
        // Builds before multiple times kept a single hour and minute.
        val h = prefs.getInt(K_FIXED_H, 19)
        val m = prefs.getInt(K_FIXED_M, 0)
        return listOf(h * 60 + m)
    }

    // ── Engine bookkeeping ─────────────────────────────────────────────────

    private fun readEngine() = EngineState(
        sessionValid = prefs.getBoolean(K_SESSION, false),
        lastRunAt = prefs.getLong(K_LAST_RUN, 0L).takeIf { it > 0 },
        nextRunAt = prefs.getLong(K_NEXT_RUN, 0L).takeIf { it > 0 },
        lastRunFailed = prefs.getBoolean(K_LAST_FAILED, false),
        lastFailureReason = prefs.getString(K_FAIL_REASON, null),
    )

    fun setSessionValid(valid: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(K_SESSION, valid).commit()
        _engine.value = _engine.value.copy(sessionValid = valid)
    }

    var loginUserAgent: String?
        get() = prefs.getString(K_UA, null)
        set(value) { prefs.edit().putString(K_UA, value).commit() }

    fun setLastRunAt(millis: Long) = synchronized(lock) {
        prefs.edit().putLong(K_LAST_RUN, millis).commit()
        _engine.value = _engine.value.copy(lastRunAt = millis)
    }

    fun setNextRunAt(millis: Long?) = synchronized(lock) {
        prefs.edit().putLong(K_NEXT_RUN, millis ?: 0L).commit()
        _engine.value = _engine.value.copy(nextRunAt = millis)
    }

    fun setLastRunFailed(failed: Boolean, reason: String?) = synchronized(lock) {
        prefs.edit().putBoolean(K_LAST_FAILED, failed).putString(K_FAIL_REASON, reason).commit()
        _engine.value = _engine.value.copy(lastRunFailed = failed, lastFailureReason = reason)
    }

    /** When the app-wide schedule is next due (chats without own times follow it). */
    var nextGlobalAt: Long?
        get() = prefs.getLong(K_NEXT_GLOBAL, 0L).takeIf { it > 0 }
        set(value) { prefs.edit().putLong(K_NEXT_GLOBAL, value ?: 0L).commit() }

    /** Last run that served the app-wide schedule; the interval counts from here. */
    var lastGlobalRunAt: Long?
        get() = prefs.getLong(K_LAST_GLOBAL, 0L).takeIf { it > 0 }
        set(value) { prefs.edit().putLong(K_LAST_GLOBAL, value ?: 0L).commit() }

    fun setScheduled(scheduled: Boolean) = updateSettings { it.copy(scheduled = scheduled) }

    /** Today's retry count; resets automatically when the stored date is not today. */
    fun todayRetryCount(): Int {
        val day = prefs.getString(K_RETRY_DATE, null)
        return if (day == LocalDate.now().toString()) prefs.getInt(K_RETRY_COUNT, 0) else 0
    }

    fun incrementTodayRetryCount(): Int = synchronized(lock) {
        val next = todayRetryCount() + 1
        prefs.edit().putString(K_RETRY_DATE, LocalDate.now().toString()).putInt(K_RETRY_COUNT, next).commit()
        next
    }

    fun resetTodayRetryCount() = synchronized(lock) {
        prefs.edit().putString(K_RETRY_DATE, LocalDate.now().toString()).putInt(K_RETRY_COUNT, 0).commit()
    }

    fun batteryAnticipationUsedToday(): Boolean =
        prefs.getString(K_BATTERY_DATE, null) == LocalDate.now().toString()

    fun markBatteryAnticipationUsedToday() {
        prefs.edit().putString(K_BATTERY_DATE, LocalDate.now().toString()).commit()
    }

    // ── Live run + log ─────────────────────────────────────────────────────

    fun setLive(live: LiveRun) {
        _live.value = live
    }

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun log(phase: String, target: String, message: String) {
        line("[${LocalTime.now().format(timeFormat)}] [$phase] [$target] $message")
    }

    fun logRaw(message: String) {
        line("[${LocalTime.now().format(timeFormat)}] $message")
    }

    private fun line(entry: String) {
        Log.d("StreakTok", entry)
        synchronized(lock) {
            _logs.value = (_logs.value + entry).takeLast(MAX_LOG_LINES)
        }
    }

    fun startNewLog() = synchronized(lock) {
        val previous = _logs.value
        val separator = "──── ${LocalDate.now()} ${LocalTime.now().format(timeFormat)} ────"
        _logs.value = (previous + separator).takeLast(MAX_LOG_LINES)
    }

    /** Persists the log so it survives the process being killed after a run. */
    fun flushLog() = synchronized(lock) {
        runCatching { logFile.writeText(_logs.value.joinToString("\n")) }
    }

    fun clearLog() = synchronized(lock) {
        _logs.value = emptyList()
        runCatching { logFile.delete() }
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private inline fun <reified T> decodeList(raw: String?): List<T> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())

    private inline fun <reified E : Enum<E>> enumOrDefault(raw: String?, default: E): E =
        raw?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default

    private const val K_CHATS = "chats"
    private const val K_RUNS = "runs"
    private const val K_MESSAGE = "message"
    private const val K_RANDOMIZE = "randomize"
    private const val K_INTERVAL = "interval_hours"
    private const val K_FIXED = "use_fixed_time"
    private const val K_FIXED_H = "fixed_hour"
    private const val K_FIXED_M = "fixed_minute"
    private const val K_FIXED_TIMES = "fixed_times"
    private const val K_PRIORITY = "chat_priority"
    private const val K_SKIP = "skip_unreachable"
    private const val K_BATTERY = "send_on_battery_low"
    private const val K_SCHEDULED = "scheduled"
    private const val K_ONBOARDED = "onboarding_done"
    private const val K_THEME = "theme_color"
    private const val K_NAV_STYLE = "nav_style"
    private const val K_TAB_ORDER = "tab_order"
    private const val K_NAV_AUTO_HIDE = "nav_auto_hide"
    private const val K_SESSION = "session_valid"
    private const val K_UA = "login_user_agent"
    private const val K_LAST_RUN = "last_run_at"
    private const val K_NEXT_RUN = "next_run_at"
    private const val K_LAST_FAILED = "last_run_failed"
    private const val K_FAIL_REASON = "last_failure_reason"
    private const val K_RETRY_DATE = "retry_date"
    private const val K_NEXT_GLOBAL = "next_global_at"
    private const val K_LAST_GLOBAL = "last_global_run_at"
    private const val K_RETRY_COUNT = "retry_count"
    private const val K_BATTERY_DATE = "battery_anticipation_date"
}
