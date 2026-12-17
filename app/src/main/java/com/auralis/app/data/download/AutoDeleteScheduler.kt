package com.auralis.app.data.download

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object AutoDeleteScheduler {
    private const val UNIQUE_WORK_NAME = "auralis-auto-delete-heard-downloads"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoDeleteWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
