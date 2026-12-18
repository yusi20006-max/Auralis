package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerControllerTest {
    private class FakeScheduler : SleepTimerScheduler {
        var delayMs: Long? = null
        private var task: (() -> Unit)? = null
        val isScheduled: Boolean get() = task != null

        override fun schedule(delayMs: Long, task: () -> Unit) {
            this.delayMs = delayMs
            this.task = task
        }

        override fun cancel() {
            delayMs = null
            task = null
        }

        fun runScheduled() {
            val scheduled = task ?: error("No scheduled task")
            task = null
            delayMs = null
            scheduled()
        }
    }

    private class Fixture {
        var nowMs = 1_000L
        var pauseCalls = 0
        var isPlaying = false
        val scheduler = FakeScheduler()
        val states = mutableListOf<SleepTimerState>()
        val controller = SleepTimerController(
            scheduler = scheduler,
            nowEpochMs = { nowMs },
            pausePlayback = {
                pauseCalls++
                isPlaying = false
            },
            onStateChanged = states::add,
        )
    }

    @Test
    fun durationExpiresAtDeadlineAndPausesEvenIfAlreadyPaused() {
        val fixture = Fixture()
        fixture.isPlaying = true
        assertTrue(fixture.controller.startDuration(10_000L))
        assertEquals(10_000L, fixture.scheduler.delayMs)

        fixture.isPlaying = false
        fixture.nowMs += 10_000L
        fixture.scheduler.runScheduled()

        assertEquals(SleepTimerState.OFF, fixture.controller.state)
        assertEquals(1, fixture.pauseCalls)
        assertFalse(fixture.isPlaying)
    }

    @Test
    fun durationCanBeExtendedAndCancelled() {
        val fixture = Fixture()
        assertTrue(fixture.controller.startDuration(10_000L))
        fixture.nowMs += 2_000L

        assertTrue(fixture.controller.extendDuration())
        assertEquals(SleepTimerController.EXTENSION_MS + 8_000L, fixture.controller.state.deadlineEpochMs - fixture.nowMs)
        assertEquals(SleepTimerController.EXTENSION_MS + 8_000L, fixture.scheduler.delayMs)

        fixture.controller.cancel()
        assertEquals(SleepTimerState.OFF, fixture.controller.state)
        assertFalse(fixture.scheduler.isScheduled)
        assertEquals(0, fixture.pauseCalls)
    }

    @Test
    fun endOfEpisodeStopsOnAutomaticAdvanceAndCancelsOnManualChange() {
        val automatic = Fixture()
        assertTrue(automatic.controller.startAtEpisodeEnd("episode-a"))
        automatic.controller.onEpisodeTransition("episode-a", "episode-b", isAutomatic = true)
        assertEquals(SleepTimerState.OFF, automatic.controller.state)
        assertEquals(1, automatic.pauseCalls)

        val manual = Fixture()
        assertTrue(manual.controller.startAtEpisodeEnd("episode-a"))
        manual.controller.onEpisodeTransition("episode-a", "episode-b", isAutomatic = false)
        assertEquals(SleepTimerState.OFF, manual.controller.state)
        assertEquals(0, manual.pauseCalls)
    }

    @Test
    fun endOfEpisodeClearsWhenCurrentEpisodeNaturallyEnds() {
        val fixture = Fixture()
        assertTrue(fixture.controller.startAtEpisodeEnd("episode-a"))

        fixture.controller.onPlaybackEnded("episode-a")

        assertEquals(SleepTimerState.OFF, fixture.controller.state)
        assertEquals(0, fixture.pauseCalls)
    }

    @Test
    fun restoringAnExpiredDurationPausesAndClearsIt() {
        val fixture = Fixture()
        fixture.nowMs = 20_000L

        fixture.controller.restore(
            SleepTimerState(
                mode = SleepTimerState.Mode.DURATION,
                deadlineEpochMs = 10_000L,
            ),
        )

        assertEquals(SleepTimerState.OFF, fixture.controller.state)
        assertEquals(1, fixture.pauseCalls)
        assertFalse(fixture.controller.startDuration(SleepTimerController.MAX_DURATION_MS + 1))
    }

    @Test
    fun restoringAnActiveDurationSchedulesOnlyItsRemainingTime() {
        val fixture = Fixture()
        fixture.nowMs = 20_000L

        fixture.controller.restore(
            SleepTimerState(
                mode = SleepTimerState.Mode.DURATION,
                deadlineEpochMs = 35_000L,
            ),
        )

        assertEquals(15_000L, fixture.scheduler.delayMs)
        assertEquals(15_000L, fixture.controller.state.remainingMs(fixture.nowMs))
    }
}
