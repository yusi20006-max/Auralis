package com.auralis.app.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkPlaybackRecoveryPolicyTest {

    @Test
    fun retriesHttpStreamingAfterNetworkConnectionFailure() {
        assertTrue(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                "https",
                wasPlaying = true,
            ),
        )
    }

    @Test
    fun retriesHttpStreamingAfterNetworkTimeout() {
        assertTrue(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                "http",
                wasPlaying = true,
            ),
        )
    }

    @Test
    fun doesNotRetryLocalFiles() {
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                "content",
                wasPlaying = true,
            ),
        )
    }

    @Test
    fun doesNotRetryWhenUserWasNotPlaying() {
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                "https",
                wasPlaying = false,
            ),
        )
    }

    @Test
    fun doesNotResumeWhenUserPausesBeforeNetworkReturns() {
        // A pending network retry must not override a pause made while the player is IDLE.
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldExecuteRecovery(
                playWhenReady = false,
                playbackState = Player.STATE_IDLE,
            ),
        )
    }

    @Test
    fun executesPendingRecoveryOnlyWhileStillIntendingToPlayInIdleState() {
        assertTrue(
            NetworkPlaybackRecoveryPolicy.shouldExecuteRecovery(
                playWhenReady = true,
                playbackState = Player.STATE_IDLE,
            ),
        )
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldExecuteRecovery(
                playWhenReady = true,
                playbackState = Player.STATE_READY,
            ),
        )
    }

    @Test
    fun doesNotRetryNonNetworkHttpErrors() {
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                "https",
                wasPlaying = true,
            ),
        )
    }

    @Test
    fun doesNotRetryUnknownOrMissingUriScheme() {
        assertFalse(
            NetworkPlaybackRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                null,
                wasPlaying = true,
            ),
        )
    }
}
