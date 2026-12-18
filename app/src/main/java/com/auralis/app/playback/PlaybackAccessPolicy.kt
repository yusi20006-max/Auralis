package com.auralis.app.playback

import android.net.Uri

/**
 * Security policy for the [com.auralis.app.PlaybackService] media-session boundary.
 *
 * Threat model:
 * - A controller that can reach the session must not be able to inject arbitrary media URIs,
 *   point playback at an unknown scheme, or drive commands it was never granted.
 * - Media IDs are only meaningful as canonical `episode:<roomId>` values. Raw IDs, empty IDs and
 *   any other prefix are not resolved into playback input.
 * - Playback URIs are taken from the app's own Room row. For the app's own controller only, an
 *   explicitly supplied URI is accepted when it uses a known scheme; external controllers always
 *   get the URI resolved from the episode row.
 * - Media3 only hands the session token to trusted callers (system UI, notification, Bluetooth,
 *   Android Auto), and this policy additionally fails closed for unknown untrusted packages.
 */
internal object PlaybackAccessPolicy {

    const val EPISODE_ID_PREFIX = "episode:"

    /** The single canonical representation of an episode media ID. */
    fun encodeEpisodeMediaId(episodeId: String): String = EPISODE_ID_PREFIX + episodeId

    /**
     * Returns the Room episode ID for a canonical media ID, or null for raw/unknown IDs.
     */
    fun decodeEpisodeId(mediaId: String?): String? {
        val value = mediaId ?: return null
        if (!value.startsWith(EPISODE_ID_PREFIX)) return null
        val episodeId = value.removePrefix(EPISODE_ID_PREFIX)
        if (episodeId.isBlank() || episodeId != episodeId.trim()) return null
        return episodeId
    }

    /**
     * A controller may connect when it is this app, a system-trusted controller (System UI,
     * notification, Bluetooth, Android Auto) or the Media3 media-notification controller.
     * Unknown untrusted packages are rejected.
     */
    fun isControllerAllowed(
        controllerPackageName: String,
        appPackageName: String,
        isTrustedController: Boolean,
        isMediaNotificationController: Boolean,
    ): Boolean {
        if (controllerPackageName == appPackageName) return true
        return isTrustedController || isMediaNotificationController
    }

    /** Only the app's own UI may change app-specific playback preferences. */
    fun canSetSkipSilence(controllerPackageName: String, appPackageName: String): Boolean =
        controllerPackageName == appPackageName

    /**
     * Controller-supplied playback URIs are limited to the schemes the app can own:
     * SAF/FileProvider content URIs, app-private files and remote HTTP(S) audio.
     */
    fun isAllowedPlaybackUri(uri: Uri?): Boolean {
        val value = uri ?: return false
        return when (value.scheme?.lowercase()) {
            "content", "file" -> value.toString().isNotBlank()
            "http", "https" -> !value.host.isNullOrBlank()
            else -> false
        }
    }

    /**
     * Android Auto browse items must both belong to the visible media scope and resolve to
     * a URI the player accepts. A removed stream-only row is not browseable; a downloaded
     * copy remains browseable even after Library membership is removed.
     */
    fun isEpisodeBrowsable(isInLibrary: Boolean, localUri: Uri?, audioUrl: Uri?): Boolean {
        if (!isInLibrary && localUri == null) return false
        return isAllowedPlaybackUri(localUri ?: audioUrl)
    }
}
