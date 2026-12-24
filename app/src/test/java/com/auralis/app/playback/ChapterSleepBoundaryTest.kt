package com.auralis.app.playback

import com.auralis.app.data.AudioChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterSleepBoundaryTest {
    private val chapters = listOf(
        AudioChapter(0, "Intro"),
        AudioChapter(10_000, "Second"),
        AudioChapter(20_000, "Third"),
    )

    @Test fun selectsStrictlyNextBoundary() {
        assertEquals(10_000L, ChapterSleepBoundary.next(chapters, 0, 30_000))
        assertEquals(20_000L, ChapterSleepBoundary.next(chapters, 10_000, 30_000))
        assertEquals(30_000L, ChapterSleepBoundary.next(chapters, 25_000, 30_000))
    }

    @Test fun rejectsMissingOrInvalidMetadataAndPositions() {
        assertNull(ChapterSleepBoundary.next(emptyList(), 0, 30_000))
        assertNull(ChapterSleepBoundary.next(chapters, -1, 30_000))
        assertNull(ChapterSleepBoundary.next(chapters, 30_000, 30_000))
        assertNull(ChapterSleepBoundary.next(chapters, 0, 0))
        assertNull(ChapterSleepBoundary.next(chapters, 0, 0))
        assertNull(ChapterSleepBoundary.next(listOf(AudioChapter(30_000, "Outside")), 0, 30_000))
    }
}
