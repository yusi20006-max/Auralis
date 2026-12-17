package com.auralis.app.data.download

import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.db.EpisodeEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDeletePolicyTest {
    private val now = 30L * AutoDeletePolicy.DAY_MS
    private val episode = EpisodeEntity(
        id = "episode-1",
        title = "Episode",
        localUri = "content://private/download",
        sourceId = "catalog",
        remoteId = "remote-1",
        lastCompletedAt = now - 8L * AutoDeletePolicy.DAY_MS,
    )
    private val task = DownloadTaskEntity(
        sourceId = "catalog",
        remoteId = "remote-1",
        title = "Episode",
        podcastName = "Podcast",
        description = "",
        durationMs = 60_000L,
        artworkUri = null,
        audioUrl = "https://example.com/audio.mp3",
        expectedSizeBytes = null,
        expectedSha256 = null,
        status = DownloadTaskStatus.COMPLETED,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    @Test
    fun disabledByDefaultNeverDeletes() {
        assertFalse(AutoDeletePolicy.isEligible(episode, task, false, 7, now))
    }

    @Test
    fun completedDownloadBecomesEligibleAfterRetention() {
        assertTrue(AutoDeletePolicy.isEligible(episode, task, true, 7, now))
        assertFalse(AutoDeletePolicy.isEligible(episode, task, true, 9, now))
    }

    @Test
    fun keepAndPlaybackQueueProtectEpisode() {
        assertFalse(
            AutoDeletePolicy.isEligible(episode.copy(autoDeleteExcluded = true), task, true, 7, now),
        )
        assertFalse(
            AutoDeletePolicy.isEligible(
                episode, task, true, 7, now, protectedEpisodeIds = setOf(episode.id),
            ),
        )
    }

    @Test
    fun localImportsAndIncompleteDownloadsAreNeverEligible() {
        assertFalse(
            AutoDeletePolicy.isEligible(episode.copy(sourceId = null, remoteId = null), task, true, 7, now),
        )
        assertFalse(
            AutoDeletePolicy.isEligible(
                episode, task.copy(status = DownloadTaskStatus.DOWNLOADING), true, 7, now,
            ),
        )
    }

    @Test
    fun missingCompletionTimestampIsNeverEligible() {
        assertFalse(
            AutoDeletePolicy.isEligible(episode.copy(lastCompletedAt = null), task, true, 7, now),
        )
    }
}
