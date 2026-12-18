package com.auralis.app.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.auralis.app.data.LibraryRepository
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.rss.FeedSubscriptionRepository
import kotlinx.coroutines.CancellationException

/** Discovers new RSS/Atom episodes; actual transfers stay in the existing durable download queue. */
class AutoDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val preferences = AutoDownloadPreferences(applicationContext)
        if (!preferences.enabled) return Result.success()
        val selectedFeeds = preferences.selectedFeedIds
        if (selectedFeeds.isEmpty()) return Result.success()

        val database = AuralisDatabase.get(applicationContext)
        val feedDao = database.feedSubscriptionDao()
        val episodeDao = database.episodeDao()
        val taskDao = database.downloadTaskDao()
        val feedRepository = FeedSubscriptionRepository(applicationContext)
        val libraryRepository = LibraryRepository.get(applicationContext)
        var discoveredCount = 0
        val existingTasks = taskDao.getAll()
        var reservedBytes = existingTasks
            .filter { it.sourceId.startsWith("rss:") && it.isAutomatic && it.status in setOf(
                DownloadTaskStatus.QUEUED, DownloadTaskStatus.DOWNLOADING, DownloadTaskStatus.COMPLETED,
            ) }
            .sumOf { task ->
                (task.totalBytes ?: task.expectedSizeBytes ?: estimatedBytes(task.durationMs))
                    .coerceAtLeast(task.bytesDownloaded)
            }
        var queuedCount = existingTasks.count {
            it.sourceId.startsWith("rss:") && it.isAutomatic &&
                it.status in setOf(DownloadTaskStatus.QUEUED, DownloadTaskStatus.DOWNLOADING)
        }

        for (feedId in selectedFeeds) {
            if (isStopped || !preferences.enabled) break
            if (feedDao.getById(feedId) == null) continue
            val sourceId = "rss:$feedId"
            val beforeIds = episodeDao.getBySourceId(sourceId).map { it.remoteId }.toSet()
            try {
                feedRepository.refresh(feedId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                continue
            }
            val newEpisodes = episodeDao.getBySourceId(sourceId)
                .filter { it.remoteId != null && it.remoteId !in beforeIds }
                .asReversed()

            for (entity in newEpisodes) {
                if (isStopped || !preferences.enabled) break
                if (discoveredCount >= preferences.maxEpisodesPerRun ||
                    queuedCount >= preferences.maxQueuedEpisodes
                ) break
                val estimate = estimatedBytes(entity.durationMs)
                if (reservedBytes + estimate > preferences.maxStorageBytes) break
                val episode = entity.toEpisode()
                val task = libraryRepository.enqueueFeedDownload(episode, automatic = true) ?: continue
                if (task.isAutomatic && task.status == DownloadTaskStatus.QUEUED) {
                    discoveredCount++
                    queuedCount++
                    reservedBytes += estimate
                }
            }
        }
        if (discoveredCount > 0 && preferences.enabled) {
            DownloadQueueScheduler.enqueue(applicationContext)
        }
        return Result.success()
    }

    private fun estimatedBytes(durationMs: Long): Long {
        // Conservative reservation at 192 kbit/s for feeds that do not publish file size.
        return ((durationMs.coerceAtLeast(0L) / 1_000L) * 24_000L).coerceAtLeast(16L * 1024L * 1024L)
    }
}
