package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeBookmarkDao {
    @Query(
        "SELECT * FROM episode_bookmarks WHERE episodeId = :episodeId " +
            "ORDER BY positionMs ASC, createdAtEpochMs ASC",
    )
    fun observeForEpisode(episodeId: String): Flow<List<EpisodeBookmarkEntity>>

    @Query("SELECT * FROM episode_bookmarks ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<EpisodeBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bookmark: EpisodeBookmarkEntity)

    @Query("UPDATE episode_bookmarks SET title = :title WHERE id = :bookmarkId")
    suspend fun updateTitle(bookmarkId: String, title: String?)

    @Query("DELETE FROM episode_bookmarks WHERE id = :bookmarkId")
    suspend fun delete(bookmarkId: String)

    @Query("DELETE FROM episode_bookmarks WHERE episodeId = :episodeId")
    suspend fun deleteForEpisode(episodeId: String)

    @Query("SELECT * FROM episode_bookmarks WHERE id = :bookmarkId LIMIT 1")
    suspend fun getById(bookmarkId: String): EpisodeBookmarkEntity?
}
