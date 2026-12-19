package com.auralis.app.data

/**
 * Completion is automatic at 90% of a known duration or on a real Media3 ENDED state.
 * Manual Played/Unplayed choices are persisted separately and always take precedence.
 */
object PlayedStatusPolicy {
    const val COMPLETION_THRESHOLD = 0.90

    fun shouldMarkPlayed(positionMs: Long, durationMs: Long, playbackEnded: Boolean): Boolean {
        if (playbackEnded) return true
        if (durationMs <= 0L || positionMs < 0L) return false
        return positionMs.toDouble() / durationMs.toDouble() >= COMPLETION_THRESHOLD
    }
}
