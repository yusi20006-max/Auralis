package com.auralis.app.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import com.auralis.app.data.LibraryRepository
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object DownloadQueueScheduler {
    private const val UNIQUE_WORK_NAME = "auralis-persistent-download-queue"

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<DownloadQueueWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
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
        val foregroundStarted = AtomicBoolean(false)
        var wifiPolicyWaitResult: Boolean? = null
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
                        task.status == DownloadTaskStatus.QUEUED ||
                            (settings.autoResume && task.status == DownloadTaskStatus.INTERRUPTED)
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
                    } else {
                        val networkAllowed = if (currentSettings.wifiOnly) {
                            if (!networkMonitorReady) {
                                false
                            } else {
                                if (wifiPolicyWaitResult == null) {
                                    val waitResult = withTimeoutOrNull(8 * 60_000L) {
                                        awaitAllowedNetwork(context, preferences, latestTask)
                                    } ?: false
                                    wifiPolicyWaitResult = when {
                                        waitResult -> true
                                        latestTask.status == DownloadTaskStatus.INTERRUPTED &&
                                            !preferences.current.autoResume -> null
                                        else -> false
                                    }
                                    if (latestTask.status == DownloadTaskStatus.INTERRUPTED &&
                                        !preferences.current.autoResume
                                    ) {
                                        false
                                    } else {
                                        wifiPolicyWaitResult == true || !preferences.current.wifiOnly
                                    }
                                } else {
                                    wifiPolicyWaitResult == true || !preferences.current.wifiOnly
                                }
                            }
                        } else {
                            wifiPolicyWaitResult = null
                            true
                        }
                        val latestSettings = preferences.current
                        if (latestSettings.wifiOnly &&
                            (!networkAllowed || !isWifiConnected(context))
                        ) {
                            false
                        } else {
                            val freeBytes = runCatching {
                                StatFs(context.filesDir.absolutePath).availableBytes
                            }.getOrDefault(0L)
                            if (!DownloadStoragePolicy.hasEnoughFreeSpace(
                                    freeBytes,
                                    latestSettings.minimumFreeSpaceBytes,
                                )
                            ) {
                                taskDao.updateState(
                                    task.sourceId,
                                    task.remoteId,
                                    DownloadTaskStatus.FAILED,
                                    task.bytesDownloaded,
                                    task.expectedSizeBytes,
                                    "فضای آزاد کمتر از حداقل تعیین‌شده است؛ پس از آزادسازی فضا دوباره تلاش کنید.",
                                    null,
                                    System.currentTimeMillis(),
                                )
                                false
                            } else {
                                true
                            }
                        }
                    }
                },
                execute = { task ->
                    if (foregroundStarted.compareAndSet(false, true)) {
                        setForeground(foregroundInfo(context, "در حال دریافت فایل‌ها"))
                    }
                    val identity = task.identity()
                    activeIdentities.add(identity)
                    try {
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
                                0L,
                                task.expectedSizeBytes,
                                "دانلود متوقف شد؛ امکان تلاش دوباره وجود دارد.",
                                null,
                                System.currentTimeMillis(),
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        repository.interruptDownload(identity)
                        throw cancelled
                    } finally {
                        activeIdentities.remove(identity)
                    }
                },
                hasRetryablePending = { settings ->
                    taskDao.getAll().any { task ->
                        task.status == DownloadTaskStatus.QUEUED ||
                            (settings.autoResume && task.status == DownloadTaskStatus.INTERRUPTED)
                    }
                },
                onSettingsChanged = { settings, active ->
                    if (settings.wifiOnly && (!networkMonitorReady || !isWifiConnected(context))) {
                        active.forEach(repository::interruptDownload)
                    }
                },
            )

            if (!engine.run()) return Result.success()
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
            runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        }
    }

    private suspend fun awaitAllowedNetwork(
        context: Context,
        preferences: DownloadPreferences,
        task: DownloadTaskEntity,
    ): Boolean = coroutineScope {
        while (preferences.current.wifiOnly && !isWifiConnected(context)) {
            val wifiAvailable = async { awaitWifi(context) }
            val policyChanged = async {
                preferences.settings.first {
                    !it.wifiOnly ||
                        (task.status == DownloadTaskStatus.INTERRUPTED && !it.autoResume)
                }
            }
            val canProceed = select<Boolean> {
                wifiAvailable.onAwait { it }
                policyChanged.onAwait {
                    !preferences.current.wifiOnly &&
                        !(task.status == DownloadTaskStatus.INTERRUPTED && !preferences.current.autoResume)
                }
            }
            wifiAvailable.cancel()
            policyChanged.cancel()
            if (!canProceed) return@coroutineScope false
        }
        true
    }

    private suspend fun awaitWifi(context: Context): Boolean {
        if (isWifiConnected(context)) return true
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return suspendCancellableCoroutine { continuation ->
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: android.net.Network,
                    capabilities: NetworkCapabilities,
                ) {
                    if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                        continuation.isActive
                    ) {
                        runCatching { manager.unregisterNetworkCallback(this) }
                        continuation.resume(true)
                    }
                }
            }
            try {
                manager.registerDefaultNetworkCallback(callback)
                continuation.invokeOnCancellation {
                    runCatching { manager.unregisterNetworkCallback(callback) }
                }
                if (isWifiConnected(context) && continuation.isActive) {
                    runCatching { manager.unregisterNetworkCallback(callback) }
                    continuation.resume(true)
                }
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(false)
            }
        }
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
