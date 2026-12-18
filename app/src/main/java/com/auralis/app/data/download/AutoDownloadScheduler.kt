package com.auralis.app.data.download

import android.content.Context
import androidx.work.Constraints
import com.auralis.app.data.db.AuralisDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object AutoDownloadScheduler {
    private const val UNIQUE_WORK_NAME = "auralis-automatic-feed-downloads"

    fun removePendingForFeed(context: Context, feedId: String) {
        CoroutineScope(Dispatchers.IO).launch {
            AuralisDatabase.get(context.applicationContext)
                .downloadTaskDao()
                .deletePendingAutomaticForSource("rss:$feedId")
        }
    }

    fun update(context: Context) {
        val appContext = context.applicationContext
        if (!AutoDownloadPreferences(appContext).enabled) {
            WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            CoroutineScope(Dispatchers.IO).launch {
                AuralisDatabase.get(appContext).downloadTaskDao().deletePendingAutomatic()
            }
            return
        }
        val preferences = AutoDownloadPreferences(appContext)
        val request = PeriodicWorkRequestBuilder<AutoDownloadWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (preferences.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresCharging(preferences.chargingOnly)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
