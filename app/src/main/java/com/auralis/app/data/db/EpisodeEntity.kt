package com.auralis.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.auralis.app.data.Episode
import com.auralis.app.data.AudioChapterJson
import android.net.Uri

@Entity(
    tableName = "episodes",
    indices = [Index(value = ["sourceId", "remoteId"], unique = true)],
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val podcastName: String = "Auralis",
    val description: String = "",
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val localUri: String? = null,
    val remoteId: String? = null,
    val audioUrl: String? = null,
    val isAiGenerated: Boolean = true,
    val lastPositionMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    val sourceId: String? = null,
    val podcastId: String? = null,
    val isInLibrary: Boolean = true,
    val chaptersJson: String? = null,
    val lastCompletedAt: Long? = null,
    val manualPlayedOverride: Boolean? = null,
    val autoDeleteExcluded: Boolean = false,
    val isFavorite: Boolean = false,
) {
    fun toEpisode(): Episode = Episode(
        id = id,
        title = title,
        podcastName = podcastName,
        description = description,
        durationMs = durationMs,
        artworkUri = artworkUri?.let { Uri.parse(it) },
        localUri = localUri?.let { Uri.parse(it) },
        remoteId = remoteId,
        audioUrl = audioUrl,
        isAiGenerated = isAiGenerated,
        lastPositionMs = lastPositionMs,
        lastPlayedAt = lastPlayedAt,
        sourceId = sourceId,
        podcastId = podcastId,
        isInLibrary = isInLibrary,
        chapters = AudioChapterJson.decode(chaptersJson),
        lastCompletedAt = lastCompletedAt,
        manualPlayedOverride = manualPlayedOverride,
        autoDeleteExcluded = autoDeleteExcluded,
        isFavorite = isFavorite,
    )

    companion object {
        fun from(episode: Episode): EpisodeEntity = EpisodeEntity(
            id = episode.id,
            title = episode.title,
            podcastName = episode.podcastName,
            description = episode.description,
            durationMs = episode.durationMs,
            artworkUri = episode.artworkUri?.toString(),
            localUri = episode.localUri?.toString(),
            remoteId = episode.remoteId,
            audioUrl = episode.audioUrl,
            isAiGenerated = episode.isAiGenerated,
            lastPositionMs = episode.lastPositionMs,
            lastPlayedAt = episode.lastPlayedAt,
            sourceId = episode.sourceId,
            podcastId = episode.podcastId,
            isInLibrary = episode.isInLibrary,
            chaptersJson = AudioChapterJson.encode(episode.chapters),
            lastCompletedAt = episode.lastCompletedAt,
            manualPlayedOverride = episode.manualPlayedOverride,
            autoDeleteExcluded = episode.autoDeleteExcluded,
            isFavorite = episode.isFavorite,
        )
    }
}
