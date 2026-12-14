package com.auralis.app.data

/**
 * An explicit chapter marker embedded in an audio container.
 *
 * The next chapter's start (or the media duration for the final chapter) defines
 * the visible chapter range. A chapter never owns or changes the episode duration.
 */
data class AudioChapter(
    val startMs: Long,
    val title: String,
) {
    init {
        require(startMs >= 0L) { "Chapter start must not be negative" }
        require(title.isNotBlank()) { "Chapter title must not be blank" }
    }
}

/** Keeps only strictly ordered, in-duration chapter markers. */
internal object AudioChapterValidation {
    fun normalize(chapters: List<AudioChapter>, durationMs: Long): List<AudioChapter> {
        if (chapters.isEmpty()) return emptyList()
        if (durationMs <= 0L) return emptyList()

        val ordered = chapters.sortedBy { it.startMs }
        val result = mutableListOf<AudioChapter>()
        var previousStart = -1L
        for (chapter in ordered) {
            if (chapter.startMs >= durationMs || chapter.startMs <= previousStart) continue
            val title = chapter.title.trim()
            if (title.isEmpty()) continue
            result += chapter.copy(title = title)
            previousStart = chapter.startMs
        }
        return result
    }
}
