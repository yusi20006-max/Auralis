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

    @Query("DELETE FROM episode_transcripts WHERE episodeId = :episodeId")
    abstract suspend fun deleteTranscript(episodeId: String)
}
