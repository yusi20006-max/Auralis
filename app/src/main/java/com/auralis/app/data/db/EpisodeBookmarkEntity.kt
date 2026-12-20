package com.auralis.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A timestamp bookmark keeps display snapshots and deliberately has no foreign key
 * to episodes, so removing an episode never mutates its saved bookmark metadata.
 */
@Entity(
    tableName = "episode_bookmarks",
    indices = [Index(value = ["episodeId", "positionMs"])],
)
data class EpisodeBookmarkEntity(
    @PrimaryKey val id: String,
    val episodeId: String,
    val positionMs: Long,
    val title: String?,
    val episodeTitleSnapshot: String,
    val podcastNameSnapshot: String,
    val createdAtEpochMs: Long,
)
