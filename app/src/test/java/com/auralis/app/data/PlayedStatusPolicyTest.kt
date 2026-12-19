package com.auralis.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayedStatusPolicyTest {
    @Test
    fun knownDurationCompletesAtNinetyPercentIncludingSeekNearEnd() {
        assertFalse(PlayedStatusPolicy.shouldMarkPlayed(89_999L, 100_000L, false))
        assertTrue(PlayedStatusPolicy.shouldMarkPlayed(90_000L, 100_000L, false))
        assertTrue(PlayedStatusPolicy.shouldMarkPlayed(100_000L, 100_000L, false))
    }

    @Test
    fun actualPlaybackEndCompletesEvenWhenDurationIsUnknown() {
        assertTrue(PlayedStatusPolicy.shouldMarkPlayed(1_000L, 0L, true))
        assertFalse(PlayedStatusPolicy.shouldMarkPlayed(1_000L, 0L, false))
    }

    @Test
    fun invalidPositionsDoNotComplete() {
        assertFalse(PlayedStatusPolicy.shouldMarkPlayed(-1L, 100_000L, false))
    }
}
