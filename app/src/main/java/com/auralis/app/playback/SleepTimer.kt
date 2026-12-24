package com.auralis.app.playback

import android.content.Context

data class SleepTimerState(
    val mode: Mode = Mode.OFF,
    val deadlineEpochMs: Long = 0L,
    val episodeId: String? = null,
    val targetPositionMs: Long = 0L,
) {
    enum class Mode {
        OFF,
        DURATION,
        END_OF_EPISODE,
        END_OF_CHAPTER,
    }

    fun remainingMs(nowEpochMs: Long): Long? =
        if (mode == Mode.DURATION) (deadlineEpochMs - nowEpochMs).coerceAtLeast(0L) else null

    companion object {
        val OFF = SleepTimerState()
    }
}

internal interface SleepTimerScheduler {
    fun schedule(delayMs: Long, task: () -> Unit)
    fun cancel()
}

internal class SleepTimerController(
    private val scheduler: SleepTimerScheduler,
    private val nowEpochMs: () -> Long,
    private val pausePlayback: () -> Unit,
    private val onStateChanged: (SleepTimerState) -> Unit,
) {
    var state: SleepTimerState = SleepTimerState.OFF
        private set

    fun restore(restored: SleepTimerState) {
        state = restored
        onStateChanged(state)
        if (state.mode == SleepTimerState.Mode.DURATION) {
            runOrScheduleDeadline()
        }
    }

    fun startDuration(durationMs: Long): Boolean {
        if (durationMs !in 1L..MAX_DURATION_MS) return false
        state = SleepTimerState(
            mode = SleepTimerState.Mode.DURATION,
            deadlineEpochMs = nowEpochMs() + durationMs,
        )
        onStateChanged(state)
        runOrScheduleDeadline()
        return true
    }

    fun startAtChapterEnd(
        episodeId: String?,
        targetPositionMs: Long,
        currentPositionMs: Long,
        playbackSpeed: Float,
        isPlaying: Boolean,
    ): Boolean {
        if (episodeId.isNullOrBlank() || targetPositionMs <= currentPositionMs ||
            currentPositionMs < 0L || !playbackSpeed.isFinite() || playbackSpeed <= 0f
        ) return false
        scheduler.cancel()
        state = SleepTimerState(
            mode = SleepTimerState.Mode.END_OF_CHAPTER,
            episodeId = episodeId,
            targetPositionMs = targetPositionMs,
        )
        onStateChanged(state)
        updateChapterPlayback(episodeId, currentPositionMs, playbackSpeed, isPlaying)
        return true
    }

    fun updateChapterPlayback(
        episodeId: String?,
        positionMs: Long,
        playbackSpeed: Float,
        isPlaying: Boolean,
    ) {
        if (state.mode != SleepTimerState.Mode.END_OF_CHAPTER) return
        if (episodeId != state.episodeId) {
            cancel()
            return
        }
        scheduler.cancel()
        if (!isPlaying) return
        if (positionMs >= state.targetPositionMs) {
            expire()
            return
        }
        if (positionMs < 0L || !playbackSpeed.isFinite() || playbackSpeed <= 0f) return
        val delayMs = ((state.targetPositionMs - positionMs).toDouble() / playbackSpeed.toDouble())
            .toLong().coerceAtLeast(1L)
        scheduler.schedule(delayMs) {
            updateChapterPlayback(episodeId, state.targetPositionMs, playbackSpeed, isPlaying = true)
        }
    }

    fun startAtEpisodeEnd(episodeId: String?): Boolean {
        if (episodeId.isNullOrBlank()) return false
        scheduler.cancel()
        state = SleepTimerState(
            mode = SleepTimerState.Mode.END_OF_EPISODE,
            episodeId = episodeId,
        )
        onStateChanged(state)
        return true
    }

    fun extendDuration(): Boolean {
        if (state.mode != SleepTimerState.Mode.DURATION) return false
        if (state.deadlineEpochMs <= nowEpochMs()) {
            expire()
            return false
        }
        state = state.copy(
            deadlineEpochMs = (state.deadlineEpochMs + EXTENSION_MS)
                .coerceAtMost(nowEpochMs() + MAX_DURATION_MS),
        )
        onStateChanged(state)
        runOrScheduleDeadline()
        return true
    }

    fun cancel() {
        scheduler.cancel()
        setOff()
    }

    fun onPlaybackResumed() {
        if (state.mode == SleepTimerState.Mode.DURATION) runOrScheduleDeadline()
    }

    fun onPlaybackEnded(episodeId: String?) {
        if (state.episodeId != episodeId) return
        when (state.mode) {
            SleepTimerState.Mode.END_OF_CHAPTER -> expire()
            SleepTimerState.Mode.END_OF_EPISODE -> {
                scheduler.cancel()
                setOff()
            }
            else -> Unit
        }
    }

    fun onEpisodeTransition(previousEpisodeId: String?, nextEpisodeId: String?, isAutomatic: Boolean) {
        if (state.mode == SleepTimerState.Mode.END_OF_CHAPTER) {
            if (nextEpisodeId != state.episodeId) {
                if (isAutomatic && previousEpisodeId == state.episodeId) expire() else cancel()
            }
            return
        }
        if (state.mode != SleepTimerState.Mode.END_OF_EPISODE || nextEpisodeId == state.episodeId) return

        if (isAutomatic && previousEpisodeId == state.episodeId) {
            expire()
        } else {
            cancel()
        }
    }

    private fun runOrScheduleDeadline() {
        scheduler.cancel()
        val remainingMs = state.remainingMs(nowEpochMs()) ?: return
        if (remainingMs == 0L) {
            expire()
        } else {
            scheduler.schedule(remainingMs, ::runOrScheduleDeadline)
        }
    }

    private fun expire() {
        scheduler.cancel()
        setOff()
        pausePlayback()
    }

    private fun setOff() {
        state = SleepTimerState.OFF
        onStateChanged(state)
    }

    companion object {
        const val MAX_DURATION_MS = 24 * 60 * 60 * 1_000L
        const val EXTENSION_MS = 5 * 60 * 1_000L
    }
}

object SleepTimerStateStore {
    const val PREFERENCES_NAME = "auralis_sleep_timer"
    private const val KEY_MODE = "mode"
    private const val KEY_DEADLINE = "deadline_epoch_ms"
    private const val KEY_EPISODE_ID = "episode_id"
    private const val KEY_TARGET_POSITION = "target_position_ms"

    fun read(context: Context): SleepTimerState {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        return when (preferences.getString(KEY_MODE, null)) {
            SleepTimerState.Mode.DURATION.name -> {
                val deadline = preferences.getLong(KEY_DEADLINE, 0L)
                if (deadline > 0L) {
                    SleepTimerState(SleepTimerState.Mode.DURATION, deadlineEpochMs = deadline)
                } else {
                    SleepTimerState.OFF
                }
            }
            SleepTimerState.Mode.END_OF_EPISODE.name -> {
                val episodeId = preferences.getString(KEY_EPISODE_ID, null)
                if (!episodeId.isNullOrBlank()) {
                    SleepTimerState(SleepTimerState.Mode.END_OF_EPISODE, episodeId = episodeId)
                } else {
                    SleepTimerState.OFF
                }
            }
            SleepTimerState.Mode.END_OF_CHAPTER.name -> {
                val episodeId = preferences.getString(KEY_EPISODE_ID, null)
                val target = preferences.getLong(KEY_TARGET_POSITION, 0L)
                if (!episodeId.isNullOrBlank() && target > 0L) {
                    SleepTimerState(
                        mode = SleepTimerState.Mode.END_OF_CHAPTER,
                        episodeId = episodeId,
                        targetPositionMs = target,
                    )
                } else SleepTimerState.OFF
            }
            else -> SleepTimerState.OFF
        }
    }

    fun write(context: Context, state: SleepTimerState) {
        val editor = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
        when (state.mode) {
            SleepTimerState.Mode.OFF -> editor
                .remove(KEY_MODE)
                .remove(KEY_DEADLINE)
                .remove(KEY_EPISODE_ID)
                .remove(KEY_TARGET_POSITION)
            SleepTimerState.Mode.DURATION -> editor
                .putString(KEY_MODE, state.mode.name)
                .putLong(KEY_DEADLINE, state.deadlineEpochMs)
                .remove(KEY_EPISODE_ID)
                .remove(KEY_TARGET_POSITION)
            SleepTimerState.Mode.END_OF_EPISODE -> editor
                .putString(KEY_MODE, state.mode.name)
                .putString(KEY_EPISODE_ID, state.episodeId)
                .remove(KEY_DEADLINE)
                .remove(KEY_TARGET_POSITION)
            SleepTimerState.Mode.END_OF_CHAPTER -> editor
                .putString(KEY_MODE, state.mode.name)
                .putString(KEY_EPISODE_ID, state.episodeId)
                .putLong(KEY_TARGET_POSITION, state.targetPositionMs)
                .remove(KEY_DEADLINE)
        }.apply()
    }
}
