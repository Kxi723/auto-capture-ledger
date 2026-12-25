package com.itskxi.money.ui.quick

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.itskxi.money.MainActivity
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.budgets.MonthBudgets
import com.itskxi.money.ui.budgets.observeThisMonth
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.theme.ThemePalette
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
                show(context, container.observeThisMonth().first(), container.preferences.hideAmounts.value, ThemePalette.of(container.preferences.paletteName.value))
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        /** Redraws every placed widget; does nothing when there is none. */
        fun show(context: Context, month: MonthBudgets, hideAmounts: Boolean, palette: ThemePalette) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, MoneyWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            manager.updateAppWidget(widget, views(context, month, hideAmounts, palette))
        }

        internal fun views(context: Context, month: MonthBudgets, hideAmounts: Boolean, palette: ThemePalette = ThemePalette.Light): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_month)
            val colors = palette.colors
            val accent = ColorStateList.valueOf(colors.accent.toArgb())
            views.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(colors.bgSurface.toArgb()))
            views.setColorStateList(R.id.widget_bar, "setProgressBackgroundTintList", ColorStateList.valueOf(colors.bgSubtle.toArgb()))
            views.setTextColor(R.id.widget_label, colors.inkMuted.toArgb())
            views.setTextColor(R.id.widget_amount, colors.inkPrimary.toArgb())
            views.setColorStateList(R.id.widget_add, "setBackgroundTintList", accent)
            views.setColorStateList(R.id.widget_bar, "setProgressTintList", accent)
            val name = month.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            views.setTextViewText(R.id.widget_amount, formatMoney(month.spentSen, hide = hideAmounts))

            val budget = month.total?.progress
            views.setViewVisibility(R.id.widget_bar, if (budget == null) View.GONE else View.VISIBLE)
            if (budget == null) {
                views.setTextViewText(R.id.widget_label, context.getString(R.string.widget_spent, name))
            } else {
                views.setProgressBar(R.id.widget_bar, 1000, (budget.usedShare * 1000).toInt().coerceIn(0, 1000), false)
                val left = budget.leftSen
                val text = if (left >= 0) R.string.widget_left else R.string.widget_over
                views.setTextViewText(
                    R.id.widget_label, context.getString(text, name, formatMoney(kotlin.math.abs(left), hide = hideAmounts)),
                )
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
