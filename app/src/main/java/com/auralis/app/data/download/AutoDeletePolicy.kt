package com.auralis.app.data.download

import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.db.EpisodeEntity

/** Pure eligibility rules shared by the cleanup worker and the settings preview. */
object AutoDeletePolicy {
    const val DAY_MS = 24L * 60L * 60L * 1_000L

    fun isEligible(
        episode: EpisodeEntity,
        task: DownloadTaskEntity?,
        enabled: Boolean,
        retentionDays: Int,
        nowEpochMs: Long,
        protectedEpisodeIds: Set<String> = emptySet(),
    ): Boolean {
        if (!enabled || episode.autoDeleteExcluded || episode.id in protectedEpisodeIds) return false
        if (episode.localUri.isNullOrBlank()) return false
        if (episode.sourceId.isNullOrBlank() || episode.remoteId.isNullOrBlank()) return false
        if (task?.status != DownloadTaskStatus.COMPLETED) return false
        val completedAt = episode.lastCompletedAt ?: return false
        val retentionMs = retentionDays.coerceIn(1, 30) * DAY_MS
        return completedAt <= nowEpochMs - retentionMs
    }
}
