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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Alarm scheduling, ported from the original StreakScheduler. */
object Scheduler {
    const val ACTION_ALARM = "dev.pambudi.streaktok.action.STREAK_ALARM"
    const val EXTRA_TARGET_IDS = "target_ids"
    private const val ALARM_REQUEST = 1001

    /** Next normal slot: the next of the set daily times, or last run + interval (never in the past). */
    fun scheduleNextRun(context: Context) {
        val s = AppStore.settings.value
        val now = LocalDateTime.now()
        val next: LocalDateTime = if (s.useFixedTime) {
            val times = AppStore.normalizeTimes(s.fixedTimes)
            val today = LocalDate.now()
            times.map { today.atTime(it / 60, it % 60) }.firstOrNull { it.isAfter(now) }
                ?: today.plusDays(1).atTime(times.first() / 60, times.first() % 60)
        } else {
            val last = AppStore.engine.value.lastRunAt
            if (last != null) {
                val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(last), ZoneId.systemDefault())
                    .plusHours(s.intervalHours.toLong())
                if (t.isBefore(now)) now.plusMinutes(1) else t
            } else {
                now.plusHours(s.intervalHours.toLong())
            }
        }
        scheduleAt(context, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        AppStore.setScheduled(true)
    }

    /** Retry in one hour without touching the last-run time. */
    private fun scheduleRetryInOneHour(context: Context) {
        scheduleAt(context, System.currentTimeMillis() + 60 * 60 * 1000L)
        AppStore.setScheduled(true)
    }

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

    /** Starts a full run now. Returns false when a run is already in progress. */
    fun runNow(context: Context): Boolean {
        if (StreakService.isRunning) return false
        return startService(context, Intent(context, StreakService::class.java))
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
