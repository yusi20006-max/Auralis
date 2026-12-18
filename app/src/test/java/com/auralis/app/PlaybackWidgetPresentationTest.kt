package com.auralis.app

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackWidgetPresentationTest {
    @Test
    fun playingStateShowsPauseAction() {
        assertTrue(
            PlaybackWidgetPresentation.isPauseAction(
                isPlaying = true,
                playWhenReady = true,
                playbackState = Player.STATE_READY,
            ),
        )
    }

    @Test
    fun bufferingWithPlayRequestedShowsPauseAction() {
        assertTrue(
            PlaybackWidgetPresentation.isPauseAction(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING,
            ),
        )
    }

    @Test
    fun pausedStateShowsPlayAction() {
        assertFalse(
            PlaybackWidgetPresentation.isPauseAction(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY,
            ),
        )
    }

    @Test
    fun endedStateShowsPlayAction() {
        assertFalse(
            PlaybackWidgetPresentation.isPauseAction(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_ENDED,
            ),
        )
    }

    @Test
    fun blankMetadataTitleFallsBackToEpisodeTitle() {
        assertEquals("Episode title", PlaybackWidgetPresentation.title("  ", "Episode title"))
    }

    @Test
    fun metadataTitleTakesPrecedence() {
        assertEquals("Session title", PlaybackWidgetPresentation.title(" Session title ", "Episode title"))
    }
}
