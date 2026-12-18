package com.auralis.app.playback

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackAccessPolicyTest {

    private val appPackage = "com.auralis.app"

    @Test
    fun allowsTheAppsOwnController() {
        assertTrue(
            PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = appPackage,
                appPackageName = appPackage,
                isTrustedController = false,
                isMediaNotificationController = false,
            ),
        )
    }

    @Test
    fun onlyTheAppsOwnControllerCanChangeSkipSilence() {
        assertTrue(PlaybackAccessPolicy.canSetSkipSilence(appPackage, appPackage))
        assertFalse(PlaybackAccessPolicy.canSetSkipSilence("com.android.systemui", appPackage))
        assertFalse(PlaybackAccessPolicy.canSetSkipSilence("com.example.other", appPackage))
    }

    @Test
    fun allowsTrustedSystemAndNotificationControllers() {
        assertTrue(
            PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = "com.android.systemui",
                appPackageName = appPackage,
                isTrustedController = true,
                isMediaNotificationController = false,
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = appPackage,
                appPackageName = appPackage,
                isTrustedController = false,
                isMediaNotificationController = true,
            ),
        )
    }

    @Test
    fun rejectsUnknownUntrustedController() {
        assertFalse(
            PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = "com.example.malicious",
                appPackageName = appPackage,
                isTrustedController = false,
                isMediaNotificationController = false,
            ),
        )
    }

    @Test
    fun rejectsBlankControllerPackage() {
        assertFalse(
            PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = "",
                appPackageName = appPackage,
                isTrustedController = false,
                isMediaNotificationController = false,
            ),
        )
    }

    @Test
    fun canonicalEpisodeMediaIdRoundTrips() {
        val mediaId = PlaybackAccessPolicy.encodeEpisodeMediaId("episode-uuid-1")
        assertEquals("episode:episode-uuid-1", mediaId)
        assertEquals("episode-uuid-1", PlaybackAccessPolicy.decodeEpisodeId(mediaId))
    }

    @Test
    fun rejectsRawEmptyAndUnknownMediaIds() {
        assertNull(PlaybackAccessPolicy.decodeEpisodeId(null))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId(""))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId("episode-uuid-1"))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId("episode:"))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId("episode:   "))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId("episode: padded "))
        assertNull(PlaybackAccessPolicy.decodeEpisodeId("other:episode-uuid-1"))
    }

    @Test
    fun browseEligibilityRequiresVisibleMembershipAndPlayableUri() {
        assertTrue(
            PlaybackAccessPolicy.isEpisodeBrowsable(
                isInLibrary = true,
                localUri = null,
                audioUrl = Uri.parse("https://cdn.example.test/episode.mp3"),
            ),
        )
        assertTrue(
            PlaybackAccessPolicy.isEpisodeBrowsable(
                isInLibrary = false,
                localUri = Uri.parse("content://com.auralis.app.fileprovider/downloads/episode.mp3"),
                audioUrl = null,
            ),
        )
        assertFalse(
            PlaybackAccessPolicy.isEpisodeBrowsable(
                isInLibrary = false,
                localUri = null,
                audioUrl = Uri.parse("https://cdn.example.test/removed.mp3"),
            ),
        )
        assertFalse(
            PlaybackAccessPolicy.isEpisodeBrowsable(
                isInLibrary = true,
                localUri = null,
                audioUrl = null,
            ),
        )
        assertFalse(
            PlaybackAccessPolicy.isEpisodeBrowsable(
                isInLibrary = true,
                localUri = null,
                audioUrl = Uri.parse("javascript:alert(1)"),
            ),
        )
    }
}
