package com.auralis.app.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/**
 * Restricts automatic network recovery to active HTTP(S) streaming failures.
 * Local files and user-paused playback are deliberately never auto-restarted.
 */
object NetworkPlaybackRecoveryPolicy {
    fun shouldRecover(errorCode: Int, uriScheme: String?, wasPlaying: Boolean): Boolean {
        if (!wasPlaying) return false
        if (!uriScheme.equals("http", ignoreCase = true) &&
            !uriScheme.equals("https", ignoreCase = true)
        ) return false

        return errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
    }

    fun shouldExecuteRecovery(playWhenReady: Boolean, playbackState: Int): Boolean =
        playWhenReady && playbackState == Player.STATE_IDLE
}
