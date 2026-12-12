package com.auralis.app.playback

import android.os.SystemClock
import kotlin.math.abs

/**
 * Throttles playback-position persistence for `PlaybackService`.
 *
 * The service is the only writer of [Position]s so closing the Activity cannot lose progress.
 * Writes are limited to a checkpoint interval, a meaningful position delta, or an explicit
 * lifecycle event (pause, stop, episode change, end of playback, service teardown).
 *
 * The clock is injectable so the policy is testable without Android or coroutines.
 */
internal class PlaybackPositionJournal(
    private val checkpointIntervalMs: Long = CHECKPOINT_INTERVAL_MS,
    private val minPositionDeltaMs: Long = MIN_POSITION_DELTA_MS,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {

    data class Position(val episodeId: String, val positionMs: Long)

    private var activeEpisodeId: String? = null
    private var latestPositionMs = 0L
    private var lastPersistedPositionMs: Long? = null
    private var lastPersistedAtMs: Long? = null

    /**
     * Records the latest observed position. Returns the previous episode's final position when
     * the active episode changed, otherwise a checkpoint position when the interval or delta
     * threshold is met.
     */
    fun observe(episodeId: String?, positionMs: Long): List<Position> {
        val now = clock()
        val position = positionMs.coerceAtLeast(0L)

        if (episodeId != activeEpisodeId) {
            val previous = activeEpisodeId?.let { Position(it, latestPositionMs) }
            activeEpisodeId = episodeId
            latestPositionMs = position
            // A fresh episode starts from its already persisted position; do not write it again.
            lastPersistedPositionMs = position
            lastPersistedAtMs = now
            return listOfNotNull(previous)
        }

        latestPositionMs = position
        val lastPosition = lastPersistedPositionMs ?: return emptyList()
        val lastAt = lastPersistedAtMs ?: return emptyList()
        val intervalElapsed = now - lastAt >= checkpointIntervalMs
        val deltaReached = abs(position - lastPosition) >= minPositionDeltaMs
        if (!intervalElapsed && !deltaReached) return emptyList()

        lastPersistedPositionMs = position
        lastPersistedAtMs = now
        return listOfNotNull(activeEpisodeId?.let { Position(it, position) })
    }

    /**
     * Forces a lifecycle write (pause, stop, teardown). Returns nothing when the position is
     * already persisted, which keeps repeated pause/stop callbacks from writing twice.
     */
    fun force(episodeId: String?, positionMs: Long): List<Position> {
        val id = episodeId ?: return emptyList()
        val position = positionMs.coerceAtLeast(0L)

        if (id != activeEpisodeId) {
            activeEpisodeId = id
            latestPositionMs = position
            lastPersistedPositionMs = null
            lastPersistedAtMs = null
        } else {
            latestPositionMs = position
        }

        if (lastPersistedPositionMs == position) return emptyList()
        lastPersistedPositionMs = position
        lastPersistedAtMs = clock()
        return listOf(Position(id, position))
    }

    /** Playback finished: persist zero so the next start begins from the beginning. */
    fun ended(episodeId: String?): List<Position> = force(episodeId, positionMs = 0L)

    companion object {
        const val CHECKPOINT_INTERVAL_MS = 15_000L
        const val MIN_POSITION_DELTA_MS = 10_000L
    }
}
