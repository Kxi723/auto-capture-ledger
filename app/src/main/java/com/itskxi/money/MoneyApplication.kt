package com.itskxi.money

import android.app.Application
import com.itskxi.money.data.backup.DailyBackupWorker
import com.itskxi.money.ui.budgets.observeThisMonth
import com.itskxi.money.ui.quick.MoneyWidget
import com.itskxi.money.ui.quick.QuickAdd
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** Creates the [AppContainer] and seeds the built-in categories on first launch. */
class MoneyApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer.create(this)
        container.applicationScope.launch {
            container.categoryRepository.seedDefaultsIfEmpty()
        }
        // Budget alerts and the widget follow every change, also those made while the app is not open.
        container.applicationScope.launch {
            container.observeThisMonth().conflate().collect { month ->
                container.budgetAlerts.check(month)
                MoneyWidget.show(this@MoneyApplication, month, container.preferences.hideAmounts.value)
            }
        }
        QuickAdd.publishShortcuts(this)
        DailyBackupWorker.schedule(this)
    }
}
