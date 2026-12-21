package com.auralis.app.data

import android.content.Context
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeBookmarkDao
import com.auralis.app.data.db.EpisodeBookmarkEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

class EpisodeBookmarkRepository internal constructor(
    private val dao: EpisodeBookmarkDao,
) {
    constructor(context: Context) : this(AuralisDatabase.get(context).episodeBookmarkDao())

    fun observeForEpisode(episodeId: String): Flow<List<EpisodeBookmarkEntity>> =
        dao.observeForEpisode(episodeId)

    fun observeAll(): Flow<List<EpisodeBookmarkEntity>> = dao.observeAll()

    /**
     * A bookmark is accepted only when playback duration is known and the position
     * is inside [0, duration). Unknown-duration media is intentionally not guessed.
     */
    suspend fun addBookmark(
        episode: Episode,
        positionMs: Long,
        durationMs: Long,
        title: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || positionMs < 0L || positionMs >= durationMs) return@withContext false
        dao.insert(
            EpisodeBookmarkEntity(
                id = UUID.randomUUID().toString(),
                episodeId = episode.id,
                positionMs = positionMs,
                title = title?.trim()?.takeIf(String::isNotEmpty),
                episodeTitleSnapshot = episode.title,
                podcastNameSnapshot = episode.podcastName,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
        true
    }

    suspend fun rename(bookmarkId: String, title: String?) = withContext(Dispatchers.IO) {
        dao.updateTitle(bookmarkId, title?.trim()?.takeIf(String::isNotEmpty))
    }

    suspend fun delete(bookmarkId: String) = withContext(Dispatchers.IO) {
        dao.delete(bookmarkId)
    }
}
