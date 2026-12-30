package com.itskxi.money.data.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.itskxi.money.MoneyApplication
import java.util.concurrent.TimeUnit

/** Runs [HealthCheck] twice a day, also when the app is never opened. It needs no network. */
class HealthWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        (applicationContext as MoneyApplication).container.health.check(tell = true)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "health-check"

        /** Safe to call on every app start. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<HealthWorker>(12, TimeUnit.HOURS).setInitialDelay(1, TimeUnit.HOURS).build())
        }
    }
}
