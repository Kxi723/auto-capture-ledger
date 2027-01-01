package com.itskxi.money.ui.me

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import com.itskxi.money.MainActivity
import com.itskxi.money.R
import com.itskxi.money.data.health.HealthCheck
import com.itskxi.money.data.health.HealthIssue
import com.itskxi.money.data.health.HealthIssue.Kind
import com.itskxi.money.ui.budgets.BudgetAlerts
import com.itskxi.money.ui.keptIcon

/** Shows a [HealthIssue] as a notification. A tap opens the Me tab, which says the same. */
object HealthNotices {
    private const val CHANNEL = "health"
    private const val ACTION = "com.itskxi.money.action.CHECK"

    fun isRequest(intent: Intent?): Boolean = intent?.action == ACTION

    /** @return false without the permission. */
    fun show(context: Context, issue: HealthIssue): Boolean {
        if (!BudgetAlerts.canNotify(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.health_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, MainActivity::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = issue.hint(context.resources)
        val notification = Notification.Builder(context, CHANNEL)
            .keptIcon()
            .setContentTitle(issue.title(context.resources))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(issue.key, 2, notification)
        return true
    }

    fun hide(context: Context, key: String) = context.getSystemService(NotificationManager::class.java).cancel(key, 2)
}

internal fun HealthIssue.title(resources: Resources): String = when (kind) {
    Kind.AccessOff, Kind.NotListening -> resources.getString(R.string.me_notice_capture)
    Kind.Unrecognised -> resources.getString(R.string.health_unrecognised, app)
    Kind.BackupReconnect, Kind.BackupLate -> resources.getString(R.string.health_backup)
}

internal fun HealthIssue.hint(resources: Resources): String = when (kind) {
    Kind.AccessOff -> resources.getString(R.string.me_notice_capture_hint)
    Kind.NotListening -> resources.getString(R.string.health_not_listening_hint)
    Kind.Unrecognised -> resources.getString(R.string.health_unrecognised_hint)
    Kind.BackupReconnect -> resources.getString(R.string.health_reconnect_hint)
    Kind.BackupLate -> resources.getString(R.string.health_late_hint, HealthCheck.LATE_DAYS)
}
