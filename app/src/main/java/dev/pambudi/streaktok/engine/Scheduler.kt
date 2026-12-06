package dev.pambudi.streaktok.engine

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import dev.pambudi.streaktok.data.AppStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Alarm scheduling, ported from the original StreakScheduler. */
object Scheduler {
    const val ACTION_ALARM = "dev.pambudi.streaktok.action.STREAK_ALARM"
    const val EXTRA_TARGET_IDS = "target_ids"
    const val EXTRA_MANUAL = "manual"
    private const val ALARM_REQUEST = 1001

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private fun millis(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()
    private fun at(day: LocalDate, minutes: Int) = day.atTime(minutes / 60, minutes % 60)

    /** First of [times] (minutes after midnight) that is after now, today or tomorrow. */
    private fun nextOf(times: List<Int>, now: LocalDateTime): LocalDateTime {
        val sorted = AppStore.normalizeTimes(times)
        val today = now.toLocalDate()
        return sorted.map { at(today, it) }.firstOrNull { it.isAfter(now) } ?: at(today.plusDays(1), sorted.first())
    }

    /** When the app-wide schedule is next due: the next set time, or last global run + interval. */
    private fun computeGlobalNext(): Long {
        val s = AppStore.settings.value
        val now = LocalDateTime.now()
        if (s.useFixedTime) return millis(nextOf(s.fixedTimes, now))
        val last = AppStore.lastGlobalRunAt ?: AppStore.engine.value.lastRunAt
            ?: return millis(now.plusHours(s.intervalHours.toLong()))
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(last), zone).plusHours(s.intervalHours.toLong())
        return millis(if (t.isBefore(now)) now.plusMinutes(1) else t)
    }

    /** Earliest own time of any enabled chat that has its own schedule. */
    private fun nextOwnAt(): Long? {
        val times = AppStore.enabledChats().mapNotNull { it.times }.flatten().distinct()
        if (times.isEmpty()) return null
        return millis(nextOf(times, LocalDateTime.now()))
    }

    private fun anyFollowsGlobal() = AppStore.enabledChats().any { it.times == null }

    /** Sets the alarm to whichever comes first: the app-wide slot or a chat's own time. */
    private fun arm(context: Context) {
        val global = AppStore.nextGlobalAt.takeIf { anyFollowsGlobal() || AppStore.enabledChats().isEmpty() }
        val next = listOfNotNull(global, nextOwnAt()).minOrNull() ?: computeGlobalNext()
        scheduleAt(context, next)
        AppStore.setScheduled(true)
    }

    /** Recomputes the app-wide slot and re-arms. */
    fun scheduleNextRun(context: Context) {
        AppStore.nextGlobalAt = computeGlobalNext()
        arm(context)
    }

    /** Re-arms after chats or their times changed, keeping the app-wide slot unless it has passed. */
    fun rearm(context: Context) {
        if (!AppStore.settings.value.scheduled) return
        val g = AppStore.nextGlobalAt
        if (g == null || g < System.currentTimeMillis() - DUE_SLACK_MS) AppStore.nextGlobalAt = computeGlobalNext()
        arm(context)
    }

    /** Retry in one hour: a retry re-runs everything still due, so it also counts as an app-wide slot. */
    private fun scheduleRetryInOneHour(context: Context) {
        AppStore.nextGlobalAt = System.currentTimeMillis() + 60 * 60 * 1000L
        arm(context)
    }

    /** True when the app-wide slot has come (within a small slack for alarm delays). */
    fun isGlobalDue(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val g = AppStore.nextGlobalAt ?: return true
        return nowMillis >= g - DUE_SLACK_MS
    }

    /**
     * Whether a scheduled run should message this chat now. Own times: one of them has passed today.
     * App-wide set times: one of those has passed today. App-wide interval: the slot has come.
     * (Chats already messaged today are skipped separately.)
     */
    fun isDue(chat: dev.pambudi.streaktok.data.ChatTarget, now: LocalDateTime, globalDue: Boolean): Boolean {
        val limit = now.plusMinutes(2)
        val today = now.toLocalDate()
        chat.times?.let { own -> return own.any { at(today, it).isBefore(limit) } }
        val s = AppStore.settings.value
        return if (s.useFixedTime) s.fixedTimes.any { at(today, it).isBefore(limit) } else globalDue
    }

    private const val DUE_SLACK_MS = 2 * 60 * 1000L

    /**
     * Schedules an hourly retry while today's budget lasts. Returns the 1-based attempt,
     * or 0 when the budget is spent and the normal slot was scheduled instead.
     */
    fun tryScheduleRetryOrGiveUp(context: Context, reason: String): Int {
        val attempt = AppStore.incrementTodayRetryCount()
        if (attempt <= AppStore.MAX_RETRIES_PER_DAY) {
            scheduleRetryInOneHour(context)
            AppStore.setLastRunFailed(true, reason)
            return attempt
        }
        AppStore.setLastRunFailed(false, null)
        scheduleNextRun(context)
        return 0
    }

    @SuppressLint("MissingPermission")
    fun scheduleAt(context: Context, triggerAtMillis: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: SecurityException) {
            // Some OEM builds throw even when exact alarms are reported as allowed.
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
                .onFailure { am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
        }
        AppStore.setNextRunAt(triggerAtMillis)
        AppStore.log("SCHEDULE", "-", "Next run at ${java.time.Instant.ofEpochMilli(triggerAtMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()}")
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
        AppStore.setScheduled(false)
        AppStore.setNextRunAt(null)
    }

    private fun alarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(ACTION_ALARM)
        return PendingIntent.getBroadcast(
            context, ALARM_REQUEST, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Starts a run now. [manual] (Send now, low battery) messages everyone not yet messaged today;
     * otherwise only chats whose schedule is due. Returns false when a run is already in progress.
     */
    fun runNow(context: Context, manual: Boolean = false): Boolean {
        if (StreakService.isRunning) return false
        return startService(context, Intent(context, StreakService::class.java).putExtra(EXTRA_MANUAL, manual))
    }

    /** Runs only the given chats; the normal schedule is left as it is. */
    fun runTargets(context: Context, ids: Collection<String>): Boolean {
        if (StreakService.isRunning || ids.isEmpty()) return false
        val intent = Intent(context, StreakService::class.java).putExtra(EXTRA_TARGET_IDS, ids.joinToString(","))
        return startService(context, intent)
    }

    fun stop(context: Context) {
        if (!StreakService.isRunning) return
        startService(context, Intent(context, StreakService::class.java).setAction(StreakService.ACTION_STOP))
    }

    private fun startService(context: Context, intent: Intent): Boolean = try {
        context.startForegroundService(intent)
        true
    } catch (e: Exception) {
        // Android 12+ refuses background starts unless the app is exempt (battery optimisation off).
        AppStore.log("SYSTEM", "-", "Could not start service: ${e.javaClass.simpleName}: ${e.message}")
        false
    }

    // ── Permission helpers ─────────────────────────────────────────────────

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    @SuppressLint("BatteryLife")
    fun requestBatteryExemption(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { openAppSettings(context) }
    }

    fun requestExactAlarm(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Samsung's "Never sleeping apps" list lives under the phone's Battery settings, not App info. */
    fun openPhoneSettings(context: Context) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
