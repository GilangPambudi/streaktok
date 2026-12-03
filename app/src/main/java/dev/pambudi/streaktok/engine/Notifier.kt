package dev.pambudi.streaktok.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import dev.pambudi.streaktok.MainActivity
import dev.pambudi.streaktok.R

object Notifier {
    const val CHANNEL_PROGRESS = "run_progress"
    const val CHANNEL_STATUS = "run_status"
    const val CHANNEL_ALERT = "streak_alert"

    const val ID_PROGRESS = 1001
    private const val ID_STATUS = 1002
    private const val ID_ALERT = 1003

    private val tiktokPackages = listOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.notif_channel_progress), NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, context.getString(R.string.notif_channel_status), NotificationManager.IMPORTANCE_DEFAULT),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, context.getString(R.string.notif_channel_alert), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun openApp(context: Context, request: Int = 0): PendingIntent =
        PendingIntent.getActivity(
            context, request,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun progress(context: Context, text: String, done: Int = -1, total: Int = 0): Notification =
        NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply { if (done >= 0 && total > 0) setProgress(total, done, false) else setProgress(0, 0, true) }
            .build()

    fun updateProgress(context: Context, text: String, done: Int = -1, total: Int = 0) {
        notify(context, ID_PROGRESS, progress(context, text, done, total))
    }

    fun status(context: Context, title: String, body: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp(context, 1))
            .setAutoCancel(true)
            .build()
        notify(context, ID_STATUS, n)
    }

    /** F15: every automatic attempt today has failed, so ask for a manual send before the streak ends. */
    fun manualSendNeeded(context: Context, labels: List<String>) {
        if (labels.isEmpty()) return
        val names = labels.take(5).joinToString(", ") + if (labels.size > 5) ", +${labels.size - 5}" else ""
        val body = context.getString(R.string.manual_body, names)
        val open = PendingIntent.getActivity(
            context, 2, tiktokIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setContentTitle(context.getString(R.string.manual_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.manual_action), open)
            .setAutoCancel(true)
            .build()
        notify(context, ID_ALERT, n)
    }

    fun loginNeeded(context: Context) {
        val n = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setContentTitle(context.getString(R.string.login_needed_title))
            .setContentText(context.getString(R.string.login_needed_body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.login_needed_body)))
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context, 3))
            .setAutoCancel(true)
            .build()
        notify(context, ID_ALERT, n)
    }

    /** Opens the installed TikTok app, or the web inbox when it is not installed. */
    fun tiktokIntent(context: Context): Intent {
        val pm = context.packageManager
        for (pkg in tiktokPackages) {
            pm.getLaunchIntentForPackage(pkg)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/messages")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun notify(context: Context, id: Int, n: Notification) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.notify(id, n) }
    }
}
