package com.auralis.app.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.BatteryManager
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.auralis.app.data.LibraryRepository
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object DownloadQueueScheduler {
    private const val UNIQUE_WORK_NAME = "auralis-persistent-download-queue"

    internal fun requiredNetworkType(wifiOnly: Boolean): NetworkType =
        if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED

    fun enqueue(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

    /** Add auto-discovered work without cancelling an in-flight manual download. */
    fun enqueueAutomatic(context: Context) = enqueue(context, ExistingWorkPolicy.KEEP)

    private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
        val wifiOnly = DownloadPreferences.get(context).current.wifiOnly
        val request = OneTimeWorkRequestBuilder<DownloadQueueWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(requiredNetworkType(wifiOnly))
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            policy,
            request,
        )
    }
}

class DownloadQueueWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val preferences = DownloadPreferences.get(context)
        val repository = LibraryRepository.get(context)
        val taskDao = AuralisDatabase.get(context).downloadTaskDao()
        val activeIdentities = ConcurrentHashMap.newKeySet<DownloadIdentity>()
        val activeAutomaticIdentities = ConcurrentHashMap.newKeySet<DownloadIdentity>()
        val autoDownloadMonitor = CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                val autoPreferences = AutoDownloadPreferences(context)
                val mustPauseAutomatic = !autoPreferences.enabled ||
                    (autoPreferences.wifiOnly && !isWifiConnected(context)) ||
                    (autoPreferences.chargingOnly && !isDeviceCharging(context))
                activeAutomaticIdentities.forEach { identity ->
                    val feedId = identity.sourceId?.removePrefix("rss:")
                    if (mustPauseAutomatic || feedId == null || feedId !in autoPreferences.selectedFeedIds) {
                        repository.interruptDownload(identity)
                    }
                }
                delay(1_000L)
            }
        }
        val foregroundGate = DownloadForegroundGate {
            setForeground(foregroundInfo(context, "در حال دریافت فایل‌ها"))
        }
        createNotificationChannel(context)

        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: android.net.Network,
                capabilities: NetworkCapabilities,
            ) {
                if (preferences.current.wifiOnly &&
                    !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                ) {
                    activeIdentities.forEach(repository::interruptDownload)
                }
            }

            override fun onLost(network: android.net.Network) {
                if (preferences.current.wifiOnly && !isWifiConnected(context)) {
                    activeIdentities.forEach(repository::interruptDownload)
                }
            }
        }
        val networkMonitorReady = try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            true
        } catch (_: Exception) {
            false
        }

        try {
            repository.reconcileDownloadTasks()
            val engine = DownloadQueueEngine(
                settings = preferences.settings,
                loadPending = { settings ->
                    taskDao.getAll().filter { task ->
                        (!task.isAutomatic || (AutoDownloadPreferences(context).enabled && task.sourceId.removePrefix("rss:") in AutoDownloadPreferences(context).selectedFeedIds)) &&
                            (task.status == DownloadTaskStatus.QUEUED ||
                                (settings.autoResume && task.status == DownloadTaskStatus.INTERRUPTED))
                    }
                },
                canStart = { task, _ ->
                    val latestTask = taskDao.getByIdentity(task.sourceId, task.remoteId)
                    val currentSettings = preferences.current
                    if (latestTask == null ||
                        latestTask.status !in setOf(DownloadTaskStatus.QUEUED, DownloadTaskStatus.INTERRUPTED) ||
                        (latestTask.status == DownloadTaskStatus.INTERRUPTED && !currentSettings.autoResume)
                    ) {
                        false
                    } else if (task.isAutomatic &&
                        (!AutoDownloadPreferences(context).enabled ||
                            task.sourceId.removePrefix("rss:") !in AutoDownloadPreferences(context).selectedFeedIds ||
                            (AutoDownloadPreferences(context).wifiOnly && !isWifiConnected(context)) ||
                            (AutoDownloadPreferences(context).chargingOnly && !isDeviceCharging(context)))
                    ) {
                        taskDao.updateState(
                            task.sourceId,
                            task.remoteId,
                            DownloadTaskStatus.QUEUED,
                            latestTask.bytesDownloaded,
                            latestTask.totalBytes ?: latestTask.expectedSizeBytes,
                            "دانلود خودکار منتظر شرایط شبکه و شارژ انتخاب‌شده است.",
                            null,
                            System.currentTimeMillis(),
                        )
                        false
                    } else if (currentSettings.wifiOnly &&
                        (!networkMonitorReady || !isWifiConnected(context))
                    ) {
                        taskDao.updateState(
                            task.sourceId,
                            task.remoteId,
                            DownloadTaskStatus.QUEUED,
                            latestTask.bytesDownloaded,
                            latestTask.totalBytes ?: latestTask.expectedSizeBytes,
                            "منتظر Wi-Fi؛ به شبکهٔ Wi-Fi وصل شوید یا گزینهٔ «فقط Wi-Fi» را در تنظیمات خاموش کنید.",
                            null,
                            System.currentTimeMillis(),
                        )
                        false
                    } else {
                        val freeBytes = runCatching {
                            StatFs(context.filesDir.absolutePath).availableBytes
                        }.getOrDefault(0L)
                        if (!DownloadStoragePolicy.hasEnoughFreeSpace(
                                availableBytes = freeBytes,
                                minimumFreeSpaceBytes = currentSettings.minimumFreeSpaceBytes,
                                expectedSizeBytes = latestTask.expectedSizeBytes,
                                bytesAlreadyDownloaded = latestTask.bytesDownloaded,
                            )
                        ) {
                            taskDao.updateState(
                                task.sourceId,
                                task.remoteId,
                                DownloadTaskStatus.FAILED,
                                latestTask.bytesDownloaded,
                                latestTask.expectedSizeBytes,
                                "فضای آزاد کمتر از حداقل تعیین‌شده است؛ پس از آزادسازی فضا دوباره تلاش کنید.",
                                null,
                                System.currentTimeMillis(),
                            )
                            false
                        } else {
                            true
                        }
                    }
                },
                execute = { task ->
                    val identity = task.identity()
                    activeIdentities.add(identity)
                    if (task.isAutomatic) activeAutomaticIdentities.add(identity)
                    try {
                        foregroundGate.ensureStarted()
                        if (preferences.current.wifiOnly && !isWifiConnected(context)) {
                            repository.interruptDownload(identity)
                        }
                        val episode = try {
                            repository.downloadPersistedTask(task)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        val current = taskDao.getByIdentity(task.sourceId, task.remoteId)
                        if (episode != null && current?.status == DownloadTaskStatus.COMPLETED) {
                            notifyCompleted(context, task)
                        } else if (current?.status == DownloadTaskStatus.DOWNLOADING) {
                            taskDao.updateState(
                                task.sourceId,
                                task.remoteId,
                                DownloadTaskStatus.INTERRUPTED,
                                current.bytesDownloaded,
                                current.totalBytes ?: current.expectedSizeBytes,
                                "دانلود با خطای غیرمنتظره متوقف شد؛ امکان تلاش دوباره وجود دارد.",
                                null,
                                System.currentTimeMillis(),
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        repository.interruptDownload(identity)
                        throw cancelled
                    } finally {
                        activeIdentities.remove(identity)
                        activeAutomaticIdentities.remove(identity)
                    }
                },
                hasRetryablePending = { settings ->
                    taskDao.getAll().any { task ->
                        (!task.isAutomatic || (AutoDownloadPreferences(context).enabled && task.sourceId.removePrefix("rss:") in AutoDownloadPreferences(context).selectedFeedIds)) &&
                            (task.status == DownloadTaskStatus.QUEUED ||
                                (settings.autoResume && task.status == DownloadTaskStatus.INTERRUPTED))
                    }
                },
                onSettingsChanged = { settings, active ->
                    if (settings.wifiOnly && (!networkMonitorReady || !isWifiConnected(context))) {
                        active.forEach(repository::interruptDownload)
                    }
                },
            )

            val hasRetryablePending = try {
                engine.run()
            } catch (_: DownloadForegroundStartException) {
                // A failed foreground promotion cancels the engine's child transfers.
                // Reconcile their durable rows before asking WorkManager to retry.
                repository.reconcileDownloadTasks()
                return Result.retry()
            }
            if (!hasRetryablePending) return Result.success()
            val retryTasks = taskDao.getAll().filter { it.status == DownloadTaskStatus.INTERRUPTED }
            val retryAt = if (retryTasks.any { it.retryAfterEpochMillis == null }) {
                null
            } else {
                retryTasks.mapNotNull { it.retryAfterEpochMillis }.minOrNull()
            }
            val retryDelay = ((retryAt ?: 0L) - System.currentTimeMillis()).coerceIn(0L, 5 * 60_000L)
            if (retryDelay > 0L) delay(retryDelay)
            return Result.retry()
        } finally {
            autoDownloadMonitor.cancel()
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        }
    }

    private fun isDeviceCharging(context: Context): Boolean {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return batteryManager.isCharging
    }

    private fun isWifiConnected(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "دانلودهای Auralis",
                NotificationManager.IMPORTANCE_LOW,
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun foregroundInfo(context: Context, text: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Auralis")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    private fun notifyCompleted(context: Context, task: DownloadTaskEntity) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("دانلود کامل شد")
            .setContentText(task.title)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(
                task.identity().hashCode(),
                notification,
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "auralis_downloads"
        private const val FOREGROUND_NOTIFICATION_ID = 7_001
    }
}
