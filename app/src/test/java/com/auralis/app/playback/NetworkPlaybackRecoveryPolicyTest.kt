package com.auralis.app.playback

import androidx.media3.common.PlaybackException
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
