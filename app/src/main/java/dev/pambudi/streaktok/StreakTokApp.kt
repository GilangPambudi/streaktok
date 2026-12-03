package dev.pambudi.streaktok

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.engine.BatteryLowReceiver
import dev.pambudi.streaktok.engine.NetworkMonitor
import dev.pambudi.streaktok.engine.Notifier
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.engine.StreakService

class StreakTokApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppStore.init(this)
        Notifier.createChannels(this)
        NetworkMonitor.register(this)
        ContextCompat.registerReceiver(
            this, BatteryLowReceiver(), IntentFilter(Intent.ACTION_BATTERY_LOW),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        rearmIfAlarmLost()
    }

    /** An app update or a force-stop clears pending alarms; put the schedule back. */
    private fun rearmIfAlarmLost() {
        if (!AppStore.settings.value.scheduled || StreakService.isRunning) return
        val next = AppStore.engine.value.nextRunAt
        if (next == null || next < System.currentTimeMillis() - 5 * 60 * 1000L) {
            Scheduler.scheduleNextRun(this)
        }
    }
}
