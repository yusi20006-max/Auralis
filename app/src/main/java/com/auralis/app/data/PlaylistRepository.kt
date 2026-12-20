package com.auralis.app.data

import android.content.Context
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistItemEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class PlaylistRepository internal constructor(
    private val playlistDao: com.auralis.app.data.db.PlaylistDao,
    private val episodeDao: com.auralis.app.data.db.EpisodeDao,
) {
    constructor(context: Context) : this(
        AuralisDatabase.get(context).playlistDao(),
        AuralisDatabase.get(context).episodeDao(),
    )

    val playlists: Flow<List<PlaylistEntity>> = playlistDao.observePlaylists()

    fun observeItems(playlistId: String): Flow<List<PlaylistItemEntity>> =
        playlistDao.observeItems(playlistId)

    suspend fun createPlaylist(name: String): String {
        val normalized = name.trim()
        require(normalized.isNotEmpty()) { "Playlist name cannot be blank." }
        require(normalized.length <= 80) { "Playlist name is too long." }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        playlistDao.insertPlaylist(PlaylistEntity(id, normalized, now, now))
        return id
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun renamePlaylist(playlistId: String, name: String) {
        val normalized = name.trim()
        require(normalized.isNotEmpty()) { "Playlist name cannot be blank." }
        require(normalized.length <= 80) { "Playlist name is too long." }
        playlistDao.renamePlaylist(playlistId, normalized, System.currentTimeMillis())
    }

    suspend fun addEpisode(playlistId: String, episodeId: String): Boolean {
        val episode = episodeDao.getById(episodeId) ?: return false
        return playlistDao.addEpisode(playlistId, episode, System.currentTimeMillis())
    }

    suspend fun removeEpisode(playlistId: String, episodeId: String) {
        playlistDao.removeItem(playlistId, episodeId)
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun moveEpisode(playlistId: String, episodeId: String, offset: Int) {
        if (offset == 0) return
        val items = playlistDao.getItems(playlistId).toMutableList()
        val from = items.indexOfFirst { it.episodeId == episodeId }
        if (from < 0 || items.isEmpty()) return
        val to = (from + offset).coerceIn(0, items.lastIndex)
        if (to == from) return
        val moved = items.removeAt(from)
        items.add(to, moved)
        items.forEachIndexed { index, item ->
            playlistDao.updatePosition(playlistId, item.episodeId, index)
        }
        playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun setFavorite(episodeId: String, favorite: Boolean) {
        episodeDao.setFavorite(episodeId, favorite)
    }
}
