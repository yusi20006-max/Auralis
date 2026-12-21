package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class EpisodeTranscriptDao {
    @Transaction
    @Query("SELECT * FROM episode_transcripts WHERE episodeId = :episodeId LIMIT 1")
    abstract fun observeForEpisode(episodeId: String): Flow<EpisodeTranscriptWithLines?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTranscript(transcript: EpisodeTranscriptEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertLines(lines: List<EpisodeTranscriptLineEntity>)

    @Query("DELETE FROM episode_transcript_lines WHERE episodeId = :episodeId")
    abstract suspend fun deleteLines(episodeId: String)

    @Transaction
    open suspend fun replaceTranscript(
        transcript: EpisodeTranscriptEntity,
        lines: List<EpisodeTranscriptLineEntity>,
    ) {
        insertTranscript(transcript)
        deleteLines(transcript.episodeId)
        if (lines.isNotEmpty()) insertLines(lines)
    }

    @Query("""
        SELECT lines.episodeId AS episodeId, lines.sequence AS sequence,
               episodes.title AS episodeTitle, episodes.podcastName AS podcastName,
               lines.startMs AS startMs, lines.text AS text
        FROM episode_transcript_lines AS lines
        INNER JOIN episode_transcripts AS transcripts ON transcripts.episodeId = lines.episodeId
        INNER JOIN episodes ON episodes.id = lines.episodeId
        WHERE transcripts.isVerified = 1 AND transcripts.formatVersion = 1
          AND length(trim(lines.text)) > 0
          AND (episodes.localUri IS NOT NULL OR episodes.audioUrl IS NOT NULL)
          AND (episodes.isInLibrary = 1 OR episodes.localUri IS NOT NULL)
          AND (episodes.sourceId IS NULL OR episodes.sourceId NOT LIKE 'rss:%')
        ORDER BY episodes.title COLLATE NOCASE ASC, lines.sequence ASC
        LIMIT :limit
    """)
    abstract suspend fun getSearchableTranscriptLines(limit: Int = 20000): List<TranscriptSearchRow>

    @Query("DELETE FROM episode_transcripts WHERE episodeId = :episodeId")
    abstract suspend fun deleteTranscript(episodeId: String)
}

data class TranscriptSearchRow(
    val episodeId: String,
    val sequence: Int,
    val episodeTitle: String,
    val podcastName: String,
    val startMs: Long?,
    val text: String,
)

