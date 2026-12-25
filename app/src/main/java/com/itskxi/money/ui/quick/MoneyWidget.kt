package com.itskxi.money.ui.quick

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.itskxi.money.MainActivity
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.budgets.MonthBudgets
import com.itskxi.money.ui.budgets.observeThisMonth
import com.itskxi.money.ui.formatMoney
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

/** The home screen widget: this month's spending, what is left of the budget, and a button to add an entry. */
class MoneyWidget : AppWidgetProvider() {

    /** Placed on the home screen, and every few hours so a new month starts at zero. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val container = (context.applicationContext as MoneyApplication).container
        val pending = goAsync()
        container.applicationScope.launch {
            try {
                show(context, container.observeThisMonth().first(), container.preferences.hideAmounts.value)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /** Redraws every placed widget; does nothing when there is none. */
        fun show(context: Context, month: MonthBudgets, hideAmounts: Boolean) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, MoneyWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            manager.updateAppWidget(widget, views(context, month, hideAmounts))
        }

        internal fun views(context: Context, month: MonthBudgets, hideAmounts: Boolean): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_month)
            val name = month.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_spent, name))
            views.setTextViewText(R.id.widget_amount, formatMoney(month.spentSen, hide = hideAmounts))

            val budget = month.total?.progress
            val visible = if (budget == null) View.GONE else View.VISIBLE
            views.setViewVisibility(R.id.widget_bar, visible)
            views.setViewVisibility(R.id.widget_left, visible)
            if (budget != null) {
                views.setProgressBar(R.id.widget_bar, 1000, (budget.usedShare * 1000).toInt().coerceIn(0, 1000), false)
                val left = budget.leftSen
                val text = if (left >= 0) R.string.widget_left else R.string.widget_over
                views.setTextViewText(R.id.widget_left, context.getString(text, formatMoney(kotlin.math.abs(left), hide = hideAmounts)))
            }
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            views.setOnClickPendingIntent(R.id.widget_add, QuickAdd.pendingIntent(context, TransactionType.EXPENSE))
            return views
        }
    }
}
