package com.itskxi.money

import android.app.Application
import com.itskxi.money.data.backup.DailyBackupWorker
import com.itskxi.money.data.health.HealthWorker
import com.itskxi.money.ui.ai.ReceiptPhoto
import com.itskxi.money.ui.budgets.observeThisMonth
import com.itskxi.money.ui.capture.PaymentPrompts
import com.itskxi.money.ui.quick.MoneyWidget
import com.itskxi.money.ui.quick.QuickAdd
import com.itskxi.money.ui.theme.ThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** Creates the [AppContainer] and seeds the built-in categories on first launch. Open for tests only. */
open class MoneyApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer.create(this)
        container.applicationScope.launch {
            container.categoryRepository.seedDefaultsIfEmpty()
        }
        // Decides once whether this phone is new, before an update can make it look like an old one.
        container.applicationScope.launch(Dispatchers.IO) { container.captureApps }
        container.applicationScope.launch { container.evidenceStore.clean() }
        container.applicationScope.launch(Dispatchers.IO) { ReceiptPhoto.deleteOld(this@MoneyApplication) }
        // Budget alerts and the widget follow every change, also those made while the app is not open.
        container.applicationScope.launch {
            container.observeThisMonth().conflate().collect { month ->
                container.budgetAlerts.check(month)
                with(container.preferences) { MoneyWidget.show(this@MoneyApplication, month, hideAmounts.value, ThemePalette.of(paletteName.value)) }
            }
        }
        container.applicationScope.launch {
            container.transactionRepository.observePendingCount().combine(container.preferences.hideAmounts) { _, _ -> }.conflate().collect { PaymentPrompts.tidy(this@MoneyApplication, container) }
        }
        QuickAdd.publishShortcuts(this)
        DailyBackupWorker.schedule(this)
        HealthWorker.schedule(this)
    }
}
