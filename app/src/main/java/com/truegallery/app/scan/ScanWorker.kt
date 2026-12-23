package com.truegallery.app.scan

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.truegallery.app.App
import com.truegallery.app.data.Access
import java.util.concurrent.TimeUnit

/**
 * Runs the scanner outside the app's screens. Android may stop it after about ten minutes; every
 * finished photo is already saved, and WorkManager starts it again to do the rest.
 */
class ScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as App
        if (app.media.access() != Access.None) app.scanner.run()
        return Result.success()
    }

    companion object {
        fun start(context: Context) {
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork("scan", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScanWorker>().build())
            work.enqueueUniquePeriodicWork(
                "scan-daily", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ScanWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
                    .build(),
            )
        }
    }
}
