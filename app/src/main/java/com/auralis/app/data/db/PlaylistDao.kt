package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtEpochMs DESC, name COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC, titleSnapshot COLLATE NOCASE ASC")
    fun observeItems(playlistId: String): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC, titleSnapshot COLLATE NOCASE ASC")
    suspend fun getItems(playlistId: String): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name, updatedAtEpochMs = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: String, name: String, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItem(item: PlaylistItemEntity): Long

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND episodeId = :episodeId")
    suspend fun removeItem(playlistId: String, episodeId: String)

    @Query("UPDATE playlist_items SET position = :position WHERE playlistId = :playlistId AND episodeId = :episodeId")
    suspend fun updatePosition(playlistId: String, episodeId: String, position: Int)

    @Query("UPDATE playlists SET updatedAtEpochMs = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: String, updatedAt: Long)

    @Transaction
    suspend fun addEpisode(playlistId: String, episode: EpisodeEntity, now: Long): Boolean {
        val inserted = insertItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                episodeId = episode.id,
                sourceId = episode.sourceId,
                remoteId = episode.remoteId,
                titleSnapshot = episode.title,
                podcastNameSnapshot = episode.podcastName,
                position = nextPosition(playlistId),
            ),
        )
        if (inserted == -1L) return false
        touchPlaylist(playlistId, now)
        return true
    }
}
