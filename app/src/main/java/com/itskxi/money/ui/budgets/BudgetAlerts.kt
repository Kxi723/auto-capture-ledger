package com.itskxi.money.ui.budgets

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.itskxi.money.MainActivity
import com.itskxi.money.R
import com.itskxi.money.ui.keptIcon
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A budget that has just passed [percent] (80 or 100) of its amount. */
data class BudgetAlert(val budget: BudgetUi, val percent: Int)

/** Tells the owner once a month per budget at 80%, and once when it is used up. Off until turned on. */
class BudgetAlerts(private val prefs: SharedPreferences, private val show: (BudgetAlert) -> Unit) {
    private val on = MutableStateFlow(prefs.getBoolean(KEY_ON, false))
    val enabled: StateFlow<Boolean> = on.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        startOver()
        prefs.edit { putBoolean(KEY_ON, enabled) }
        on.value = enabled
    }

    /** What is used up already at the next [check] counts as known, without an alert. */
    fun startOver() = prefs.edit { putBoolean(KEY_QUIET, true) }

    /** Call after every change. */
    @Synchronized
    fun check(budgets: MonthBudgets) {
        if (!on.value) return
        val quiet = prefs.getBoolean(KEY_QUIET, false)
        val known = prefs.getStringSet(KEY_KNOWN, null).orEmpty()
        val reached = budgets.all.mapNotNull { budget ->
            val percent = budget.progress.percentReached() ?: return@mapNotNull null
            BudgetAlert(budget, percent)
        }
        fun key(alert: BudgetAlert, percent: Int) =
            "${budgets.month}|${alert.budget.categoryId ?: "total"}|${alert.budget.progress.limitSen}|$percent"

        val fresh = reached.filter { key(it, it.percent) !in known }
        // Being used up includes 80%, so falling back a little does not bring the earlier alert.
        val now = reached.flatMap { alert -> LEVELS.filter { it <= alert.percent }.map { key(alert, it) } }
        prefs.edit {
            putStringSet(KEY_KNOWN, known.filterTo(mutableSetOf()) { it.startsWith("${budgets.month}|") } + now)
            putBoolean(KEY_QUIET, false)
        }
        if (!quiet) fresh.forEach(show)
    }

    private fun com.itskxi.money.domain.BudgetProgress.percentReached(): Int? =
        LEVELS.lastOrNull { percent -> spentSen * 100 >= limitSen * percent }

    companion object {
        private val LEVELS = listOf(80, 100)
        private const val FILE_NAME = "budget_alerts"
        private const val KEY_ON = "on"
        private const val KEY_QUIET = "quiet"
        private const val KEY_KNOWN = "known"

        fun create(context: Context): BudgetAlerts {
            val app = context.applicationContext
            return BudgetAlerts(app.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)) { notify(app, it) }
        }

        fun canNotify(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}

private const val CHANNEL = "budgets"

/** Shows no amounts, because it can appear on the lock screen. */
private fun notify(context: Context, alert: BudgetAlert) {
    if (!BudgetAlerts.canNotify(context)) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.budgets_title), NotificationManager.IMPORTANCE_DEFAULT),
    )
    val name = alert.budget.name.ifEmpty { context.getString(R.string.budgets_total) }
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = Notification.Builder(context, CHANNEL)
        .keptIcon()
        .setContentTitle(name)
        .setContentText(context.getString(if (alert.percent >= 100) R.string.budgets_alert_used_up else R.string.budgets_alert_80))
        .setContentIntent(open)
        .setAutoCancel(true)
        .build()
    manager.notify(alert.budget.categoryId ?: "total", 1, notification)
}
