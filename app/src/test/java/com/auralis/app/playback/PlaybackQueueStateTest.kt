package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class PlaybackQueueStateTest {

    @Test
    fun enqueueAppendsAndIgnoresCurrentAndDuplicateEpisodes() {
        val initial = PlaybackQueueState(listOf("ep-2"))
        val result = initial.enqueue("ep-3", "ep-1")
            .enqueue("ep-2", "ep-1")
            .enqueue("ep-1", "ep-1")

        assertEquals(listOf("ep-2", "ep-3"), result.upcomingEpisodeIds)
    }

    @Test
    fun playNextMovesAnExistingEpisodeToTheFront() {
        val result = PlaybackQueueState(listOf("ep-2", "ep-3"))
            .playNext("ep-3", "ep-1")

        assertEquals(listOf("ep-3", "ep-2"), result.upcomingEpisodeIds)
    }

    @Test
    fun playNextDoesNotDuplicateCurrentEpisode() {
        val initial = PlaybackQueueState(listOf("ep-2"))
        assertSame(initial, initial.playNext("ep-1", "ep-1"))
    }

    @Test
    fun removeAtRemovesOnlyTheRequestedUpcomingEpisode() {
        val result = PlaybackQueueState(listOf("ep-2", "ep-3", "ep-4")).removeAt(1)

        assertEquals(listOf("ep-2", "ep-4"), result.upcomingEpisodeIds)
    }

    @Test
    fun invalidRemoveAndMoveIndexesAreNoOps() {
        val initial = PlaybackQueueState(listOf("ep-2", "ep-3"))

        assertSame(initial, initial.removeAt(-1))
        assertSame(initial, initial.removeAt(2))
        assertSame(initial, initial.move(0, 2))
    }

    @Test
    fun moveReordersUpcomingEpisodes() {
        val result = PlaybackQueueState(listOf("ep-2", "ep-3", "ep-4")).move(2, 0)

        assertEquals(listOf("ep-4", "ep-2", "ep-3"), result.upcomingEpisodeIds)
    }

    @Test
    fun advanceReturnsNullForAnEmptyQueue() {
        val (next, remaining) = PlaybackQueueState().advance()

        assertEquals(null, next)
        assertEquals(emptyList<String>(), remaining.upcomingEpisodeIds)
    }

    @Test
    fun advanceRemovesAndReturnsTheFirstEpisode() {
        val (next, remaining) = PlaybackQueueState(listOf("ep-2", "ep-3")).advance()

        assertEquals("ep-2", next)
        assertEquals(listOf("ep-3"), remaining.upcomingEpisodeIds)
    }

    @Test
    fun restoreRemovesCurrentBlankAndDuplicateIdsWithoutChangingOrder() {
        val restored = PlaybackQueueState.fromPersisted(
            listOf("ep-2", "", "ep-1", "ep-3", "ep-2"),
            currentEpisodeId = "ep-1",
        )

        assertEquals(listOf("ep-2", "ep-3"), restored.upcomingEpisodeIds)
    }

    @Test
    fun operationsReturnNewImmutableState() {
        val initial = PlaybackQueueState(listOf("ep-2"))
        val changed = initial.enqueue("ep-3", "ep-1")

        assertNotSame(initial, changed)
        assertEquals(listOf("ep-2"), initial.upcomingEpisodeIds)
        assertEquals(listOf("ep-2", "ep-3"), changed.upcomingEpisodeIds)
    }


    @Test
    fun playlistSnapshotStoresCurrentAndOnlyUniqueUpcomingEpisodesInOrder() {
        val snapshot = PlaybackQueueSnapshot.fromPlaylist(
            listOf("ep-1", "ep-2", "ep-3", "ep-3", null, ""),
            currentIndex = 1,
        )

        assertEquals("ep-2", snapshot.currentEpisodeId)
        assertEquals(listOf("ep-3"), snapshot.upcomingEpisodeIds)
    }

    @Test
    fun playlistSnapshotDoesNotRestoreUpcomingItemsWithoutAValidCurrentEpisode() {
        val blankCurrent = PlaybackQueueSnapshot.fromPlaylist(
            listOf("ep-1", "", "ep-3"),
            currentIndex = 1,
        )
        val invalidIndex = PlaybackQueueSnapshot.fromPlaylist(
            listOf("ep-1", "ep-2"),
            currentIndex = 4,
        )

        assertEquals(null, blankCurrent.currentEpisodeId)
        assertEquals(emptyList<String>(), blankCurrent.upcomingEpisodeIds)
        assertEquals(null, invalidIndex.currentEpisodeId)
        assertEquals(emptyList<String>(), invalidIndex.upcomingEpisodeIds)
    }

    @Test
    fun normalizedSnapshotExcludesCurrentAndBlankDuplicateIds() {
        val snapshot = PlaybackQueueSnapshot(
            currentEpisodeId = "ep-1",
            upcomingEpisodeIds = listOf("ep-2", "ep-1", "", "ep-2", "ep-3"),
        ).normalized()

        assertEquals("ep-1", snapshot.currentEpisodeId)
        assertEquals(listOf("ep-2", "ep-3"), snapshot.upcomingEpisodeIds)
    }



    @Test
    fun normalizedSnapshotDropsUpcomingItemsWhenCurrentEpisodeIsMissing() {
        val snapshot = PlaybackQueueSnapshot(
            currentEpisodeId = " ",
            upcomingEpisodeIds = listOf("ep-2", "ep-3"),
        ).normalized()

        assertEquals(null, snapshot.currentEpisodeId)
        assertEquals(emptyList<String>(), snapshot.upcomingEpisodeIds)
    }

}