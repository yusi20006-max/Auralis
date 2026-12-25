package com.auralis.app.playback

import android.media.audiofx.LoudnessEnhancer
import java.io.Closeable

/**
 * Voice Boost evaluation wrapper for a Media3 audio session.
 *
 * The app exposes this effect only in debug builds for controlled owner evaluation. The caller
 * may pass ExoPlayer.audioSessionId and must release the effect with the player/session.
 */
data class VoiceBoostConfig(
    val targetGainMb: Int = DEFAULT_TARGET_GAIN_MB,
) {
    init {
        require(targetGainMb in MIN_TARGET_GAIN_MB..MAX_TARGET_GAIN_MB) {
            "targetGainMb must be between $MIN_TARGET_GAIN_MB and $MAX_TARGET_GAIN_MB millibels"
        }
    }

    companion object {
        const val MIN_TARGET_GAIN_MB = 0
        const val MAX_TARGET_GAIN_MB = 1_000
        const val DEFAULT_TARGET_GAIN_MB = 400
    }
}

/**
 * Owns one platform LoudnessEnhancer instance. Always call [close] when the associated
 * Media3 player/session is released or replaced.
 */
class VoiceBoostEffect private constructor(
    private val effect: LoudnessEnhancer,
) : Closeable {

    fun enable(): Boolean = runCatching {
        effect.enabled = true
        effect.enabled
    }.getOrDefault(false)

    fun disable(): Boolean = runCatching {
        effect.enabled = false
        !effect.enabled
    }.getOrDefault(false)

    override fun close() {
        runCatching { effect.enabled = false }
        runCatching { effect.release() }
    }

    companion object {
        /**
         * Creates an effect for an existing Android audio session.
         * Returns null when the session is invalid, the platform effect cannot be created,
         * or this process does not own effect control.
         */
        fun create(
            audioSessionId: Int,
            config: VoiceBoostConfig = VoiceBoostConfig(),
        ): VoiceBoostEffect? {
            if (audioSessionId <= 0) return null
            val instance = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull() ?: return null
            return try {
                if (!instance.hasControl()) {
                    instance.release()
                    null
                } else {
                    instance.setTargetGain(config.targetGainMb)
                    VoiceBoostEffect(instance)
                }
            } catch (_: RuntimeException) {
                runCatching { instance.release() }
                null
            }
        }
    }
}
