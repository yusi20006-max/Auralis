package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterSleepTimerControllerTest {
    private class Scheduler : SleepTimerScheduler {
        var delayMs: Long? = null
        private var task: (() -> Unit)? = null

        override fun schedule(delayMs: Long, task: () -> Unit) {
            this.delayMs = delayMs
            this.task = task
        }

        override fun cancel() {
            delayMs = null
            task = null
        }

        fun fire() {
            val current = task ?: error("No task scheduled")
            task = null
            delayMs = null
            current()
        }
    }

    private class Fixture {
        val scheduler = Scheduler()
        var pauses = 0
        var stateChanges = 0
        val controller = SleepTimerController(
            scheduler = scheduler,
            nowEpochMs = { 1_000L },
            pausePlayback = { pauses++ },
            onStateChanged = { stateChanges++ },
        )
    }

    @Test
    fun schedulesPlaybackTimeUsingCurrentSpeedAndPausesAtBoundary() {
        val f = Fixture()
        assertTrue(f.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 2f, true))
        assertEquals(20_000L, f.scheduler.delayMs)
        f.scheduler.fire()
        assertEquals(1, f.pauses)
        assertEquals(SleepTimerState.OFF, f.controller.state)
    }

    @Test
    fun pausedPlaybackKeepsTargetAndResumeReschedulesRemainingTime() {
        val f = Fixture()
        assertTrue(f.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 1f, false))
        assertEquals(null, f.scheduler.delayMs)
        f.controller.updateChapterPlayback("episode-a", 30_000L, 1.5f, true)
        assertEquals(20_000L, f.scheduler.delayMs)
    }

    @Test
    fun seekingPastTargetStopsImmediatelyAndSeekingBeforeTargetRecalculates() {
        val f = Fixture()
        assertTrue(f.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 1f, true))
        f.controller.updateChapterPlayback("episode-a", 45_000L, 3f, true)
        assertEquals(5_000L, f.scheduler.delayMs)
        f.controller.updateChapterPlayback("episode-a", 61_000L, 1f, true)
        assertEquals(1, f.pauses)
        assertEquals(SleepTimerState.OFF, f.controller.state)
    }

    @Test
    fun episodeChangeCancelsTimerAndNaturalAdvanceStopsPlayback() {
        val manual = Fixture()
        assertTrue(manual.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 1f, true))
        manual.controller.onEpisodeTransition("episode-a", "episode-b", isAutomatic = false)
        assertEquals(SleepTimerState.OFF, manual.controller.state)
        assertEquals(0, manual.pauses)
        assertFalse(manual.scheduler.delayMs != null)

        val automatic = Fixture()
        assertTrue(automatic.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 1f, true))
        automatic.controller.onEpisodeTransition("episode-a", "episode-b", isAutomatic = true)
        assertEquals(SleepTimerState.OFF, automatic.controller.state)
        assertEquals(1, automatic.pauses)
    }

    @Test
    fun invalidTargetsAndSpeedsAreRejected() {
        val f = Fixture()
        assertFalse(f.controller.startAtChapterEnd(null, 60_000L, 20_000L, 1f, true))
        assertFalse(f.controller.startAtChapterEnd("episode-a", 20_000L, 20_000L, 1f, true))
        assertFalse(f.controller.startAtChapterEnd("episode-a", 60_000L, 20_000L, 0f, true))
        assertEquals(SleepTimerState.OFF, f.controller.state)
    }
}
