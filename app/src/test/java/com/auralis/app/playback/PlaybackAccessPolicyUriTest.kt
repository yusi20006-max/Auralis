package com.auralis.app.playback

import android.net.Uri
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackAccessPolicyUriTest {

    @Test
    fun acceptsContentFileAndRemotePlaybackUris() {
        assertTrue(
            PlaybackAccessPolicy.isAllowedPlaybackUri(
                Uri.parse("content://com.auralis.app.fileprovider/auralis_private/episode"),
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isAllowedPlaybackUri(
                Uri.parse("content://com.android.providers.media.documents/document/audio%3A1"),
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isAllowedPlaybackUri(
                Uri.parse("file:///data/user/0/com.auralis.app/files/auralis_private/episode"),
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isAllowedPlaybackUri(
                Uri.parse("https://cdn.example.test/audio/episode.mp3"),
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isAllowedPlaybackUri(
                Uri.parse("http://127.0.0.1:8766/audio/episode.mp3"),
            ),
        )
    }

    @Test
    fun rejectsUnknownSchemesAndMalformedUris() {
        assertFalse(PlaybackAccessPolicy.isAllowedPlaybackUri(null))
        assertFalse(PlaybackAccessPolicy.isAllowedPlaybackUri(Uri.parse("javascript:alert(1)")))
        assertFalse(
            PlaybackAccessPolicy.isAllowedPlaybackUri(Uri.parse("intent://com.example/#Intent")),
        )
        assertFalse(
            PlaybackAccessPolicy.isAllowedPlaybackUri(Uri.parse("ftp://example.test/a.mp3")),
        )
        assertFalse(PlaybackAccessPolicy.isAllowedPlaybackUri(Uri.parse("https://")))
        assertFalse(PlaybackAccessPolicy.isAllowedPlaybackUri(Uri.parse("http://")))
    }
}
