package dev.pambudi.streaktok.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.pambudi.streaktok.data.AppStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Scheduler.ACTION_ALARM) return
        AppStore.init(context)
        AppStore.log("ALARM", "-", "Alarm fired")
        Scheduler.runNow(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppStore.init(context)
        if (AppStore.settings.value.scheduled) Scheduler.scheduleNextRun(context)
    }
}

/**
 * ACTION_BATTERY_LOW cannot be declared in the manifest on Android 8+, so this is registered
 * at runtime from [dev.pambudi.streaktok.StreakTokApp]. It brings today's run forward once a day
 * when the battery warning fires and something is still unsent.
 */
class BatteryLowReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BATTERY_LOW) return
        val settings = AppStore.settings.value
        if (!settings.sendOnBatteryLow || !settings.scheduled) return
        if (StreakService.isRunning || AppStore.batteryAnticipationUsedToday()) return
        val enabled = AppStore.enabledChats()
        if (enabled.isEmpty()) return
        val today = LocalDate.now()
        val anyPending = enabled.any { !it.sentOn(today) }
        val lastRunToday = AppStore.engine.value.lastRunAt?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() == today
        } == true
        if (!anyPending && lastRunToday) return
        if (Scheduler.runNow(context, manual = true)) {
            AppStore.markBatteryAnticipationUsedToday()
            AppStore.log("BATTERY", "-", "Battery low — running today's streaks early")
        }
    }
}
