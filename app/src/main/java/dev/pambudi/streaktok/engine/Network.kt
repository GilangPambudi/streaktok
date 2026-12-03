package dev.pambudi.streaktok.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.pambudi.streaktok.data.AppStore

object NetworkCheck {
    /**
     * Wi-Fi or cellular with the INTERNET capability. VALIDATED is deliberately not required:
     * the original app found that it made runs skip while the system was still checking the network.
     */
    fun hasInternet(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }
}

/**
 * When the last run failed for lack of network and the device comes back online, start a recovery run.
 * Lives only while the app process is alive; the hourly alarm retry covers the rest.
 */
object NetworkMonitor {
    private const val THROTTLE_MS = 30 * 60 * 1000L
    private var lastAttempt = 0L
    private var registered = false

    fun register(context: Context) {
        synchronized(this) {
            if (registered) return
            val app = context.applicationContext
            val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
            try {
                cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        onNetworkAvailable(app)
                    }
                })
                registered = true
            } catch (e: Exception) {
                AppStore.log("NETWORK", "-", "Could not watch the network: ${e.message}")
            }
        }
    }

    private fun onNetworkAvailable(context: Context) {
        val settings = AppStore.settings.value
        val engine = AppStore.engine.value
        if (!settings.scheduled || StreakService.isRunning) return
        if (!engine.lastRunFailed) return
        if (AppStore.todayRetryCount() >= AppStore.MAX_RETRIES_PER_DAY) return
        if (!NetworkCheck.hasInternet(context)) return
        synchronized(this) {
            val now = System.currentTimeMillis()
            if (now - lastAttempt < THROTTLE_MS) return
            lastAttempt = now
        }
        AppStore.log("NETWORK", "-", "Network restored, starting recovery run (${engine.lastFailureReason})")
        Scheduler.runNow(context)
    }
}
