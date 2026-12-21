package com.auralis.app.data

import android.content.Context
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeTranscriptEntity
import com.auralis.app.data.db.EpisodeTranscriptLineEntity
import com.auralis.app.data.db.EpisodeTranscriptWithLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class TranscriptRepository internal constructor(
    private val dao: com.auralis.app.data.db.EpisodeTranscriptDao,
) {
    constructor(context: Context) : this(AuralisDatabase.get(context).episodeTranscriptDao())

    fun observeForEpisode(episodeId: String): Flow<EpisodeTranscriptWithLines?> =
        dao.observeForEpisode(episodeId)

    suspend fun save(
        episodeId: String,
        rawText: String,
        source: String,
        language: String,
        isVerified: Boolean,
        durationMs: Long? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val normalizedSource = source.trim()
        val normalizedLanguage = language.trim()
        if (episodeId.isBlank() || normalizedSource.isEmpty() || !LANGUAGE_TAG.matches(normalizedLanguage)) return@withContext false
        val parsed = runCatching { TranscriptParser.parse(rawText) }.getOrElse { return@withContext false }
        if (durationMs != null && durationMs > 0L && parsed.any { it.startMs?.let { start -> start >= durationMs } == true }) return@withContext false
        val lines = parsed.mapIndexed { index, line ->
            EpisodeTranscriptLineEntity(
                episodeId = episodeId,
                sequence = index,
                startMs = line.startMs,
                endMs = parsed.getOrNull(index + 1)?.startMs,
                text = line.text,
            )
        }
        dao.replaceTranscript(
            EpisodeTranscriptEntity(
                episodeId = episodeId,
                formatVersion = FORMAT_VERSION,
                source = normalizedSource,
                language = normalizedLanguage,
                isVerified = isVerified,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
            lines,
        )
        true
    }

    suspend fun search(query: String, limit: Int = com.auralis.app.data.search.TranscriptSearchIndex.DEFAULT_RESULT_LIMIT) =
        withContext(Dispatchers.IO) {
            val normalized = com.auralis.app.data.search.GlobalSearchIndex.normalize(query)
            if (normalized.isBlank()) return@withContext emptyList()
            // Rebuild from authoritative Room rows so edits, deletions and Library changes cannot leave stale hits.
            val rows = dao.getSearchableTranscriptLines(com.auralis.app.data.search.TranscriptSearchIndex.MAX_INDEXED_LINES)
            val index = com.auralis.app.data.search.TranscriptSearchIndex.build(rows)
            com.auralis.app.data.search.TranscriptSearchIndex.search(normalized, index, limit)
        }

    suspend fun delete(episodeId: String) = withContext(Dispatchers.IO) {
        dao.deleteTranscript(episodeId)
    }

    companion object {
        const val FORMAT_VERSION = 1
        private val LANGUAGE_TAG = Regex("^[A-Za-z]{2,3}([_-][A-Za-z0-9]{2,8})*$")
    }
}
