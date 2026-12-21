package com.auralis.app.data.search

import com.auralis.app.data.db.TranscriptSearchRow

data class TranscriptSearchHit(
    val id: String,
    val episodeId: String,
    val episodeTitle: String,
    val podcastName: String,
    val startMs: Long?,
    val snippet: String,
)

data class IndexedTranscriptLine(val row: TranscriptSearchRow, val normalizedText: String)

object TranscriptSearchIndex {
    const val MAX_INDEXED_LINES = 20_000
    const val DEFAULT_RESULT_LIMIT = 100
    private const val SNIPPET_RADIUS = 44

    fun build(rows: List<TranscriptSearchRow>): List<IndexedTranscriptLine> =
        rows.asSequence()
            .filter { it.episodeId.isNotBlank() && it.episodeTitle.isNotBlank() && it.text.isNotBlank() }
            .distinctBy { listOf(it.episodeId, it.startMs?.toString().orEmpty(), GlobalSearchIndex.normalize(it.text)) }
            .take(MAX_INDEXED_LINES)
            .map { IndexedTranscriptLine(it, GlobalSearchIndex.normalize(it.text)) }
            .toList()

    fun search(query: String, index: List<IndexedTranscriptLine>, limit: Int = DEFAULT_RESULT_LIMIT): List<TranscriptSearchHit> {
        val term = GlobalSearchIndex.normalize(query)
        if (term.isBlank() || limit <= 0) return emptyList()
        return index.asSequence().filter { it.normalizedText.contains(term) }.map { indexed ->
            val row = indexed.row
            val offset = GlobalSearchIndex.normalize(row.text).indexOf(term).coerceAtLeast(0)
            val start = (offset - SNIPPET_RADIUS).coerceAtLeast(0)
            val end = (offset + term.length + SNIPPET_RADIUS).coerceAtMost(row.text.length)
            TranscriptSearchHit(
                id = "${row.episodeId}:${row.sequence}",
                episodeId = row.episodeId,
                episodeTitle = row.episodeTitle,
                podcastName = row.podcastName,
                startMs = row.startMs,
                snippet = (if (start > 0) "…" else "") + row.text.substring(start, end).trim() + (if (end < row.text.length) "…" else ""),
            )
        }.distinctBy { listOf(it.episodeId, it.startMs?.toString().orEmpty(), GlobalSearchIndex.normalize(it.snippet)) }
            .take(limit).toList()
    }
}
