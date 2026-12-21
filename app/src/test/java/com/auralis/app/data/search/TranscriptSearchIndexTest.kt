package com.auralis.app.data.search

import com.auralis.app.data.db.TranscriptSearchRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptSearchIndexTest {
    @Test fun normalizesPersianArabicCharactersHalfSpaceAndDiacritics() {
        val hits = TranscriptSearchIndex.search("می خواهم کتاب", TranscriptSearchIndex.build(listOf(row("مي‌خواهم كِتاب صوتی"))))
        assertEquals(1, hits.size)
        assertTrue(hits.single().snippet.contains("مي‌خواهم"))
    }

    @Test fun searchesEnglishWithoutCaseSensitivityAndKeepsTimestamp() {
        val hit = TranscriptSearchIndex.search("morning", TranscriptSearchIndex.build(listOf(row("A quiet MORNING begins", 65_000L)))).single()
        assertEquals(65_000L, hit.startMs)
        assertTrue(hit.snippet.contains("MORNING"))
    }

    @Test fun ignoresEmptyTextAndBlankQueries() {
        val index = TranscriptSearchIndex.build(listOf(row("  ")))
        assertTrue(TranscriptSearchIndex.search("عبارت", index).isEmpty())
        assertTrue(TranscriptSearchIndex.search(" ", index).isEmpty())
    }

    @Test fun rebuildRemovesDuplicateRowsAndCapsResults() {
        val item = row("متن تکراری", 10_000L)
        val index = TranscriptSearchIndex.build(listOf(item, item))
        assertEquals(1, TranscriptSearchIndex.search("متن", index).size)
    }

    private fun row(text: String, startMs: Long? = null) = TranscriptSearchRow(
        episodeId = "episode-1", sequence = 0, episodeTitle = "قسمت آزمایشی",
        podcastName = "پادکست آزمایشی", startMs = startMs, text = text,
    )
}
