package com.auralis.app.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "episode_transcripts")
data class EpisodeTranscriptEntity(
    @PrimaryKey val episodeId: String,
    val formatVersion: Int,
    val source: String,
    val language: String,
    val isVerified: Boolean,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "episode_transcript_lines",
    primaryKeys = ["episodeId", "sequence"],
    foreignKeys = [
        ForeignKey(
            entity = EpisodeTranscriptEntity::class,
            parentColumns = ["episodeId"],
            childColumns = ["episodeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["episodeId"]), Index(value = ["episodeId", "startMs"])],
)
data class EpisodeTranscriptLineEntity(
    val episodeId: String,
    val sequence: Int,
    val startMs: Long?,
    val endMs: Long?,
    val text: String,
)

data class EpisodeTranscriptWithLines(
    @Embedded val transcript: EpisodeTranscriptEntity,
    @Relation(
        parentColumn = "episodeId",
        entityColumn = "episodeId",
    )
    val lines: List<EpisodeTranscriptLineEntity>,
)
