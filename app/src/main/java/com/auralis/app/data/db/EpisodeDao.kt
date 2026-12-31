package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes ORDER BY lastPlayedAt DESC, title ASC")
    fun observeAll(): Flow<List<EpisodeEntity>>

    /** Unfinished playback history, independent of Library membership and Downloads. */
    @Query(
        """
        SELECT * FROM episodes
        WHERE lastPlayedAt IS NOT NULL
          AND lastPositionMs > 0
          AND lastCompletedAt IS NULL
          AND (localUri IS NOT NULL OR audioUrl IS NOT NULL)
        ORDER BY lastPlayedAt DESC, title COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    fun observeContinueListening(limit: Int = 20): Flow<List<EpisodeEntity>>

    @Query(
        "SELECT * FROM episodes WHERE isInLibrary = 1 " +
            "AND (localUri IS NOT NULL OR audioUrl IS NOT NULL) " +
            "ORDER BY lastPlayedAt DESC, title ASC",
    )
    suspend fun getLibraryEpisodes(): List<EpisodeEntity>

    @Query(
        "SELECT * FROM episodes WHERE localUri IS NOT NULL " +
            "ORDER BY lastPlayedAt DESC, title ASC",
    )
    suspend fun getDownloadedEpisodes(): List<EpisodeEntity>

    @Query(
        "SELECT * FROM episodes " +
            "WHERE lastPlayedAt IS NOT NULL " +
            "AND (localUri IS NOT NULL OR audioUrl IS NOT NULL) " +
            "AND (isInLibrary = 1 OR localUri IS NOT NULL) " +
            "ORDER BY lastPlayedAt DESC LIMIT :limit",
    )
    suspend fun getRecentlyPlayed(limit: Int = 50): List<EpisodeEntity>

    @Query(
        """
        SELECT * FROM episodes
        WHERE lastPlayedAt IS NOT NULL
          AND (localUri IS NOT NULL OR audioUrl IS NOT NULL)
          AND (isInLibrary = 1 OR localUri IS NOT NULL)
        ORDER BY lastPlayedAt DESC
        LIMIT 1
        """,
    )
    suspend fun getMostRecentlyPlayedPlayable(): EpisodeEntity?

    @Query(
        """
        SELECT * FROM episodes
        WHERE isInLibrary = 1
          AND (localUri IS NOT NULL OR audioUrl IS NOT NULL)
        ORDER BY lastPlayedAt DESC, title ASC
        LIMIT 1
        """,
    )
    suspend fun getFirstPlayableLibraryEpisode(): EpisodeEntity?

    /**
     * Finds playable Library members or downloaded copies for Android Auto / assistant voice
     * search. A removed Library member remains searchable only while its downloaded file exists.
     * Exact and prefix title matches are preferred, followed by recently played matches.
     * Callers pass a query normalized and LIKE-escaped by LibrarySearchQuery; stored text is
     * folded the same way (ZWNJ, Arabic/Persian yeh/kaf, heh variants) inside the query.
     */
    @Query(
        """
        SELECT * FROM episodes
        WHERE (
            replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' ESCAPE '\' COLLATE NOCASE
            OR replace(replace(replace(replace(podcastName, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' ESCAPE '\' COLLATE NOCASE
            OR replace(replace(replace(replace(description, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' ESCAPE '\' COLLATE NOCASE
        )
        AND (localUri IS NOT NULL OR audioUrl IS NOT NULL)
        AND (isInLibrary = 1 OR localUri IS NOT NULL)
        ORDER BY
            CASE
                WHEN replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') = :query COLLATE NOCASE THEN 0
                WHEN replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE :query || '%' ESCAPE '\' COLLATE NOCASE THEN 1
                ELSE 2
            END,
            COALESCE(lastPlayedAt, 0) DESC,
            title COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    suspend fun searchForPlayback(query: String, limit: Int = 50): List<EpisodeEntity>

    /** Global in-app search excludes RSS until the dedicated RSS search release. */
    @Query(
        """
        SELECT * FROM episodes
        WHERE (
            replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' COLLATE NOCASE
            OR replace(replace(replace(replace(podcastName, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' COLLATE NOCASE
            OR replace(replace(replace(replace(description, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE '%' || :query || '%' COLLATE NOCASE
        )
        AND (localUri IS NOT NULL OR audioUrl IS NOT NULL)
        AND (isInLibrary = 1 OR localUri IS NOT NULL)
        AND (sourceId IS NULL OR sourceId NOT LIKE 'rss:%')
        ORDER BY
            CASE
                WHEN replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') = :query COLLATE NOCASE THEN 0
                WHEN replace(replace(replace(replace(title, char(8204), ' '), 'ي', 'ی'), 'ك', 'ک'), 'ۀ', 'ه') LIKE :query || '%' COLLATE NOCASE THEN 1
                ELSE 2
            END,
            COALESCE(lastPlayedAt, 0) DESC,
            title COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    suspend fun searchForGlobalSearch(query: String, limit: Int = 100): List<EpisodeEntity>

    @Query("SELECT * FROM episodes ORDER BY id ASC")
    suspend fun getAllForBackup(): List<EpisodeEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(episodes: List<EpisodeEntity>)

    @Query("DELETE FROM episodes")
    suspend fun deleteAll()

    @Query("SELECT * FROM episodes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE sourceId = :sourceId AND remoteId = :remoteId LIMIT 1")
    suspend fun getBySourceAndRemoteId(sourceId: String, remoteId: String): EpisodeEntity?

    @Query("SELECT * FROM episodes WHERE sourceId = :sourceId ORDER BY id ASC")
    suspend fun getBySourceId(sourceId: String): List<EpisodeEntity>

    @Query("SELECT * FROM episodes WHERE localUri = :localUri LIMIT 1")
    suspend fun getByLocalUri(localUri: String): EpisodeEntity?

    /**
     * Updates only by the stable primary key. A new row is inserted with ABORT
     * semantics, so a collision on the secondary (sourceId, remoteId) identity
     * cannot REPLACE and delete an existing episode with its playback/download state.
     */
    @Transaction
    suspend fun upsert(episode: EpisodeEntity) {
        if (getById(episode.id) == null) {
            insert(episode)
        } else {
            update(episode)
        }
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(episode: EpisodeEntity)

    @Update
    suspend fun update(episode: EpisodeEntity): Int

    /**
     * Serializes the lookup and insert in one Room transaction so concurrent
     * repository calls cannot both insert a row for the same local URI.
     * Re-import may fill artwork/duration that a previous pass missed.
     */
    @Transaction
    suspend fun getOrInsertLocalEpisode(episode: EpisodeEntity): EpisodeEntity {
        val localUri = requireNotNull(episode.localUri) {
            "A local episode must have a URI"
        }
        val existing = getByLocalUri(localUri)
        if (existing != null) {
            val merged = existing.copy(
                isInLibrary = true,
                artworkUri = episode.artworkUri ?: existing.artworkUri,
                chaptersJson = episode.chaptersJson ?: existing.chaptersJson,
                durationMs = if (existing.durationMs > 0L) existing.durationMs else episode.durationMs,
                title = if (existing.title.isNotBlank() && existing.title != "اپیزود بدون عنوان") {
                    existing.title
                } else {
                    episode.title
                },
            )
            if (merged != existing) update(merged)
            return merged
        }
        upsert(episode)
        return episode
    }

    @Query(
        "UPDATE episodes SET lastPositionMs = :positionMs, lastPlayedAt = :playedAt, " +
            "lastCompletedAt = CASE WHEN manualPlayedOverride IS NULL AND durationMs > 0 " +
            "AND :positionMs >= durationMs * 0.9 THEN COALESCE(lastCompletedAt, :playedAt) " +
            "ELSE lastCompletedAt END WHERE id = :id",
    )
    suspend fun updatePosition(id: String, positionMs: Long, playedAt: Long)

    @Query("UPDATE episodes SET localUri = :localUri WHERE id = :id")
    suspend fun updateLocalUri(id: String, localUri: String?)

    @Query("UPDATE episodes SET lastCompletedAt = :completedAt WHERE id = :id AND manualPlayedOverride IS NULL")
    suspend fun updateLastCompletedAt(id: String, completedAt: Long?)

    @Query("UPDATE episodes SET manualPlayedOverride = :played WHERE id = :id")
    suspend fun setManualPlayedOverride(id: String, played: Boolean)

    @Query("UPDATE episodes SET autoDeleteExcluded = :excluded WHERE id = :id")
    suspend fun updateAutoDeleteExcluded(id: String, excluded: Boolean)

    @Query("UPDATE episodes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM episodes WHERE id = :id")
    suspend fun delete(id: String)
}
