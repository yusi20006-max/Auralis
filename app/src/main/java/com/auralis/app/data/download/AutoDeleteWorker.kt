package com.auralis.app.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.auralis.app.data.db.AuralisDatabase

/**
 * Removes only completed, source-aware private downloads whose retention period elapsed.
 * Library membership and playback history are intentionally left untouched.
 */
class AutoDeleteWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val preferences = DownloadPreferences.get(applicationContext)
        val settings = preferences.current
        if (!settings.autoDeleteEnabled) return Result.success()

        val database = AuralisDatabase.get(applicationContext)
        val episodeDao = database.episodeDao()
        val taskDao = database.downloadTaskDao()
        val tasks = taskDao.getAll().associateBy { it.sourceId to it.remoteId }

        val queuePreferences = applicationContext.getSharedPreferences(
            PLAYBACK_QUEUE_PREFS,
            Context.MODE_PRIVATE,
        )
        val protectedIds = buildSet {
            if (queuePreferences.getBoolean(KEY_IS_PLAYING, false)) {
                queuePreferences.getString(KEY_CURRENT_EPISODE_ID, null)
                    ?.takeIf(String::isNotBlank)
                    ?.let(::add)
            }
            queuePreferences.getString(KEY_UPCOMING_EPISODE_IDS, "")
                .orEmpty()
                .split('\n')
                .filter(String::isNotBlank)
                .forEach { add(it) }
        }

        val store = PrivateDownloadStore(applicationContext)
        val now = System.currentTimeMillis()
        for (episode in episodeDao.getAllForBackup()) {
            val sourceId = episode.sourceId ?: continue
            val remoteId = episode.remoteId ?: continue
            val task = tasks[sourceId to remoteId] ?: continue
            if (!AutoDeletePolicy.isEligible(
                    episode = episode,
                    task = task,
                    enabled = settings.autoDeleteEnabled,
                    retentionDays = settings.autoDeleteRetentionDays,
                    nowEpochMs = now,
                    protectedEpisodeIds = protectedIds,
                )
            ) continue

            val identity = DownloadIdentity(sourceId, remoteId)
            if (!store.hasLocalCopy(identity)) continue
            if (store.deleteExact(identity)) {
                episodeDao.updateLocalUri(episode.id, null)
                taskDao.delete(sourceId, remoteId)
            }
        }
        return Result.success()
    }

    companion object {
        private const val PLAYBACK_QUEUE_PREFS = "auralis_playback_queue"
        private const val KEY_CURRENT_EPISODE_ID = "current_episode_id"
        private const val KEY_UPCOMING_EPISODE_IDS = "upcoming_episode_ids"
        private const val KEY_IS_PLAYING = "is_playing"
    }
}
