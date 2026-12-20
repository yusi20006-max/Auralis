package com.auralis.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SharedPreferences-backed playback settings.
 * A podcast-specific speed overrides the global speed; unidentified local files
 * continue to use the global fallback.
 */
class PlaybackPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _speed = MutableStateFlow(readStoredSpeed(KEY_SPEED))
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _podcastSpeeds = MutableStateFlow(readPodcastSpeeds())
    val podcastSpeeds: StateFlow<Map<String, Float>> = _podcastSpeeds.asStateFlow()

    private val _skipSilenceEnabled = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SILENCE, true))
    val skipSilenceEnabled: StateFlow<Boolean> = _skipSilenceEnabled.asStateFlow()

    private val _voiceBoostEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_BOOST, false))
    val voiceBoostEnabled: StateFlow<Boolean> = _voiceBoostEnabled.asStateFlow()

    private val _seekBackSeconds = MutableStateFlow(readSeekInterval(KEY_SEEK_BACK_SECONDS))
    val seekBackSeconds: StateFlow<Int> = _seekBackSeconds.asStateFlow()

    private val _seekForwardSeconds = MutableStateFlow(readSeekInterval(KEY_SEEK_FORWARD_SECONDS))
    val seekForwardSeconds: StateFlow<Int> = _seekForwardSeconds.asStateFlow()

    fun setVoiceBoostEnabled(enabled: Boolean) {
        _voiceBoostEnabled.value = enabled
        prefs.edit().putBoolean(KEY_VOICE_BOOST, enabled).apply()
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        _skipSilenceEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
    }

    fun setSeekIntervals(backSeconds: Int, forwardSeconds: Int) {
        val back = normalizeSeekInterval(backSeconds)
        val forward = normalizeSeekInterval(forwardSeconds)
        _seekBackSeconds.value = back
        _seekForwardSeconds.value = forward
        prefs.edit()
            .putInt(KEY_SEEK_BACK_SECONDS, back)
            .putInt(KEY_SEEK_FORWARD_SECONDS, forward)
            .apply()
    }

    fun setSpeed(value: Float) {
        val safe = normalizeForWrite(value)
        _speed.value = safe
        prefs.edit().putFloat(KEY_SPEED, safe).apply()
    }

    fun speedForPodcast(podcastId: String?): Float =
        podcastId?.takeIf { it.isNotBlank() }?.let(_podcastSpeeds.value::get) ?: _speed.value

    fun setSpeedForPodcast(podcastId: String, value: Float) {
        val id = podcastId.takeIf { it.isNotBlank() } ?: return
        val safe = normalizeForWrite(value)
        prefs.edit().putFloat(podcastSpeedKey(id), safe).apply()
        _podcastSpeeds.value = _podcastSpeeds.value + (id to safe)
    }

    private fun readPodcastSpeeds(): Map<String, Float> =
        prefs.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(KEY_PODCAST_SPEED_PREFIX) || value !is Float) return@mapNotNull null
            val id = key.removePrefix(KEY_PODCAST_SPEED_PREFIX).takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            id to normalizeStored(value)
        }.toMap()

    private fun readStoredSpeed(key: String): Float =
        normalizeStored(prefs.getFloat(key, DEFAULT_SPEED))

    private fun readSeekInterval(key: String): Int =
        normalizeSeekInterval(prefs.getInt(key, DEFAULT_SEEK_SECONDS))

    private fun normalizeStored(value: Float): Float =
        value.takeIf { it.isFinite() && it in MIN_SPEED..MAX_SPEED } ?: DEFAULT_SPEED

    private fun normalizeForWrite(value: Float): Float =
        if (value.isFinite()) value.coerceIn(MIN_SPEED, MAX_SPEED) else DEFAULT_SPEED

    private fun podcastSpeedKey(podcastId: String) = KEY_PODCAST_SPEED_PREFIX + podcastId

    companion object {
        private const val PREFS_NAME = "auralis_playback"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_SKIP_SILENCE = "skip_silence_enabled"
        private const val KEY_VOICE_BOOST = "voice_boost_enabled"
        private const val KEY_SEEK_BACK_SECONDS = "seek_back_seconds"
        private const val KEY_SEEK_FORWARD_SECONDS = "seek_forward_seconds"
        private const val DEFAULT_SEEK_SECONDS = 15
        private val SEEK_INTERVAL_OPTIONS = setOf(5, 10, 15, 30, 60)

        fun normalizeSeekInterval(value: Int): Int =
            value.takeIf(SEEK_INTERVAL_OPTIONS::contains) ?: DEFAULT_SEEK_SECONDS
        private const val KEY_PODCAST_SPEED_PREFIX = "podcast_speed_"
        private const val DEFAULT_SPEED = 1.0f
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 2.0f
    }
}
