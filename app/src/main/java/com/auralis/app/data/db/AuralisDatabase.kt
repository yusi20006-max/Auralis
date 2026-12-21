package com.auralis.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [EpisodeEntity::class, DownloadTaskEntity::class, FeedSubscriptionEntity::class, PlaylistEntity::class, PlaylistItemEntity::class, EpisodeBookmarkEntity::class, EpisodeTranscriptEntity::class, EpisodeTranscriptLineEntity::class],
    version = 14,
    exportSchema = true,
)
abstract class AuralisDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun feedSubscriptionDao(): FeedSubscriptionDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun episodeBookmarkDao(): EpisodeBookmarkDao
    abstract fun episodeTranscriptDao(): EpisodeTranscriptDao

    companion object {
        @Volatile
        private var instance: AuralisDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN sourceId TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "index_episodes_sourceId_remoteId " +
                        "ON episodes (sourceId, remoteId)"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing rows were visible in Library before membership became explicit.
                // Preserve that behavior while future download-only rows opt out.
                db.execSQL("ALTER TABLE episodes ADD COLUMN isInLibrary INTEGER NOT NULL DEFAULT 1")
            }
        }


        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS download_tasks (
                        sourceId TEXT NOT NULL,
                        remoteId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        podcastName TEXT NOT NULL,
                        description TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        artworkUri TEXT,
                        audioUrl TEXT NOT NULL,
                        expectedSizeBytes INTEGER,
                        expectedSha256 TEXT,
                        status TEXT NOT NULL,
                        bytesDownloaded INTEGER NOT NULL,
                        totalBytes INTEGER,
                        errorMessage TEXT,
                        retryAfterEpochMillis INTEGER,
                        priority INTEGER NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        PRIMARY KEY(sourceId, remoteId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_tasks_status_priority_createdAtEpochMs " +
                        "ON download_tasks (status, priority, createdAtEpochMs)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_tasks_updatedAtEpochMs " +
                        "ON download_tasks (updatedAtEpochMs)",
                )
                // Backfill only source-aware remote downloads. Local and ambiguous
                // legacy rows are intentionally not guessed into a remote identity.
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO download_tasks (
                        sourceId, remoteId, title, podcastName, description, durationMs,
                        artworkUri, audioUrl, expectedSizeBytes, expectedSha256, status,
                        bytesDownloaded, totalBytes, errorMessage, retryAfterEpochMillis,
                        priority, createdAtEpochMs, updatedAtEpochMs
                    )
                    SELECT
                        sourceId, remoteId, title, podcastName, description, durationMs,
                        artworkUri, audioUrl, NULL, NULL, 'completed',
                        0, NULL, NULL, NULL, 0,
                        COALESCE(lastPlayedAt, 0), COALESCE(lastPlayedAt, 0)
                    FROM episodes
                    WHERE sourceId IS NOT NULL
                      AND remoteId IS NOT NULL
                      AND localUri IS NOT NULL
                      AND audioUrl IS NOT NULL
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN chaptersJson TEXT")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS feed_subscriptions (
                        id TEXT NOT NULL,
                        url TEXT NOT NULL,
                        title TEXT NOT NULL,
                        description TEXT NOT NULL,
                        artworkUrl TEXT,
                        etag TEXT,
                        lastModified TEXT,
                        lastFetchedAt INTEGER,
                        lastError TEXT,
                        createdAt INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_feed_subscriptions_url " +
                        "ON feed_subscriptions (url)",
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN lastCompletedAt INTEGER")
                db.execSQL("ALTER TABLE episodes ADD COLUMN autoDeleteExcluded INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN isAutomatic INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // NULL means automatic completion is authoritative; 0/1 is an explicit user choice.
                db.execSQL("ALTER TABLE episodes ADD COLUMN manualPlayedOverride INTEGER")
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN podcastId TEXT")
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN podcastId TEXT")
            }
        }

        val MIGRATION_11_12: Migration = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_items (
                        playlistId TEXT NOT NULL,
                        episodeId TEXT NOT NULL,
                        sourceId TEXT,
                        remoteId TEXT,
                        titleSnapshot TEXT NOT NULL,
                        podcastNameSnapshot TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        PRIMARY KEY(playlistId, episodeId),
                        FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_items_playlistId_position ON playlist_items (playlistId, position)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_items_sourceId_remoteId ON playlist_items (sourceId, remoteId)")
            }
        }

        val MIGRATION_12_13: Migration = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS episode_bookmarks (
                        id TEXT NOT NULL,
                        episodeId TEXT NOT NULL,
                        positionMs INTEGER NOT NULL,
                        title TEXT,
                        episodeTitleSnapshot TEXT NOT NULL,
                        podcastNameSnapshot TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_episode_bookmarks_episodeId_positionMs " +
                        "ON episode_bookmarks (episodeId, positionMs)",
                )
            }
        }

        val MIGRATION_13_14: Migration = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS episode_transcripts (
                        episodeId TEXT NOT NULL,
                        formatVersion INTEGER NOT NULL,
                        source TEXT NOT NULL,
                        language TEXT NOT NULL,
                        isVerified INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        PRIMARY KEY(episodeId)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS episode_transcript_lines (
                        episodeId TEXT NOT NULL,
                        sequence INTEGER NOT NULL,
                        startMs INTEGER,
                        endMs INTEGER,
                        text TEXT NOT NULL,
                        PRIMARY KEY(episodeId, sequence),
                        FOREIGN KEY(episodeId) REFERENCES episode_transcripts(episodeId)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_episode_transcript_lines_episodeId ON episode_transcript_lines (episodeId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_episode_transcript_lines_episodeId_startMs ON episode_transcript_lines (episodeId, startMs)")
            }
        }

        fun get(context: Context): AuralisDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuralisDatabase::class.java,
                    "auralis.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
