package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPositionJournalTest {

    private var nowMs = 1_000L
    private val journal = PlaybackPositionJournal(
        clock = { nowMs },
    )

    @Test
    fun firstObservationSetsBaselineWithoutWriting() {
        assertTrue(journal.observe("ep-1", 2_000L).isEmpty())
    }

    @Test
    fun checkpointWritesAfterTheInterval() {
        journal.observe("ep-1", 0L)
        nowMs += PlaybackPositionJournal.CHECKPOINT_INTERVAL_MS

        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 1_000L)),
            journal.observe("ep-1", 1_000L),
        )
    }

    @Test
    fun checkpointWritesAfterAMeaningfulDelta() {
        journal.observe("ep-1", 0L)
        nowMs += 1_000L

        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 20_000L)),
            journal.observe("ep-1", 20_000L),
        )
    }

    @Test
    fun skipsSmallChangesWithinTheInterval() {
        journal.observe("ep-1", 0L)
        nowMs += 1_000L

        assertTrue(journal.observe("ep-1", 5_000L).isEmpty())
    }

    @Test
    fun episodeTransitionFlushesThePreviousEpisode() {
        journal.observe("ep-1", 0L)
        nowMs += 3_000L
        journal.observe("ep-1", 3_000L)
        nowMs += 1_000L

        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 3_000L)),
            journal.observe("ep-2", 0L),
        )
    }

    @Test
    fun episodeTransitionDoesNotRewriteTheNewBaseline() {
        journal.observe("ep-1", 0L)
        journal.observe("ep-2", 0L)
        nowMs += 1_000L

        assertTrue(journal.observe("ep-2", 2_000L).isEmpty())
    }

    @Test
    fun forceWritesThePausePosition() {
        journal.observe("ep-1", 0L)
        nowMs += 4_000L

        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 4_000L)),
            journal.force("ep-1", 4_000L),
        )
    }

    @Test
    fun forceSkipsAnAlreadyPersistedPosition() {
        journal.force("ep-1", 4_000L)

        assertTrue(journal.force("ep-1", 4_000L).isEmpty())
    }

    @Test
    fun endedWritesZeroForACleanRestart() {
        journal.observe("ep-1", 0L)
        nowMs += PlaybackPositionJournal.CHECKPOINT_INTERVAL_MS
        journal.observe("ep-1", 30_000L)

        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 0L)),
            journal.ended("ep-1"),
        )
    }

    @Test
    fun endedForANewEpisodeWritesZero() {
        assertEquals(
            listOf(PlaybackPositionJournal.Position("ep-1", 0L)),
            journal.ended("ep-1"),
        )
    }

    @Test
    fun persistedIdentityMatchesTheCanonicalMediaId() {
        val mediaId = PlaybackAccessPolicy.encodeEpisodeMediaId("episode-uuid-7")
        journal.observe(PlaybackAccessPolicy.decodeEpisodeId(mediaId), 0L)
        nowMs += 20_000L

        val entry = journal.observe("episode-uuid-7", 20_000L).single()

        assertEquals("episode-uuid-7", entry.episodeId)
        assertEquals(
            PlaybackAccessPolicy.decodeEpisodeId(mediaId),
            entry.episodeId,
        )
    }
}
