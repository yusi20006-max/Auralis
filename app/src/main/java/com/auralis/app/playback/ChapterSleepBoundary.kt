package com.auralis.app.playback

import com.auralis.app.data.AudioChapter
import com.auralis.app.data.AudioChapterValidation

/** The first chapter start strictly after the current position, or the media end. */
internal object ChapterSleepBoundary {
    fun next(chapters: List<AudioChapter>, positionMs: Long, durationMs: Long): Long? {
        if (positionMs < 0L || durationMs <= 0L || positionMs >= durationMs) return null
        val valid = AudioChapterValidation.normalize(chapters, durationMs)
        if (valid.isEmpty()) return null
        return valid.firstOrNull { it.startMs > positionMs }?.startMs ?: durationMs
    }
}
