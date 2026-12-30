package com.itskxi.money.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.itskxi.money.MoneyApplication
import java.util.concurrent.TimeUnit

/**
 * The daily automatic Drive backup. It runs when the phone has a network and enough battery;
 * DriveBackup.runScheduled decides whether a backup is due and never shows a screen.
 */
class DailyBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as MoneyApplication).container
        val done = container.driveBackup.runScheduled()
        container.health.check(tell = true)
        return when (done) {
            ScheduledBackupResult.RetryLater -> Result.retry()
            ScheduledBackupResult.Done, ScheduledBackupResult.Skipped, ScheduledBackupResult.NeedsReconnect -> Result.success()
        }
    }

    companion object {
        private const val WORK_NAME = "daily-drive-backup"

        /** Makes sure the daily backup is scheduled (safe to call on every app start). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
