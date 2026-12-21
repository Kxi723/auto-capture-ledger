package com.itskxi.money

import android.app.Application
import com.itskxi.money.data.backup.DailyBackupWorker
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
        DailyBackupWorker.schedule(this)
    }
}
