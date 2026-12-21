package com.auralis.app.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadTaskMigrationTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun migrationFromVersionThreeAddsTaskTableAndPreservesExistingEpisodeRows() = runBlocking {
        val name = "download-task-migration-${System.nanoTime()}.db"
        context.deleteDatabase(name)
        val path = context.getDatabasePath(name)
        path.parentFile?.mkdirs()

        val legacy = SQLiteDatabase.openOrCreateDatabase(path, null)
        try {
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS episodes (" +
                    "id TEXT NOT NULL, title TEXT NOT NULL, podcastName TEXT NOT NULL, " +
                    "description TEXT NOT NULL, durationMs INTEGER NOT NULL, artworkUri TEXT, " +
                    "localUri TEXT, remoteId TEXT, audioUrl TEXT, isAiGenerated INTEGER NOT NULL, " +
                    "lastPositionMs INTEGER NOT NULL, lastPlayedAt INTEGER, sourceId TEXT, " +
                    "isInLibrary INTEGER NOT NULL, PRIMARY KEY(id))",
            )
            legacy.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_episodes_sourceId_remoteId " +
                    "ON episodes (sourceId, remoteId)",
            )
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table " +
                    "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
            )
            legacy.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                    "VALUES(42, 'a8c3e96537a1126847913b09e4423c04')",
            )
            val values = ContentValues().apply {
                put("id", "legacy-episode")
                put("title", "Existing offline episode")
                put("podcastName", "Legacy podcast")
                put("description", "must survive migration")
                put("durationMs", 90_000L)
                putNull("artworkUri")
                put("localUri", "content://legacy/audio")
                put("remoteId", "legacy-remote")
                put("audioUrl", "https://example.com/legacy.mp3")
                put("isAiGenerated", 0)
                put("lastPositionMs", 12_000L)
                put("lastPlayedAt", 1_700_000_000_000L)
                putNull("sourceId")
                put("isInLibrary", 1)
            }
            legacy.insertOrThrow("episodes", null, values)
            val sourceAwareDownload = ContentValues().apply {
                put("id", "source-aware-episode")
                put("title", "Previously downloaded catalog episode")
                put("podcastName", "Catalog podcast")
                put("description", "source-aware download backfill")
                put("durationMs", 120_000L)
                putNull("artworkUri")
                put("localUri", "content://auralis/private/source-aware")
                put("remoteId", "remote-existing")
                put("audioUrl", "https://example.com/existing.mp3")
                put("isAiGenerated", 1)
                put("lastPositionMs", 0L)
                putNull("lastPlayedAt")
                put("sourceId", "catalog:auralis")
                put("isInLibrary", 0)
            }
            legacy.insertOrThrow("episodes", null, sourceAwareDownload)
            legacy.version = 3
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, AuralisDatabase::class.java, name)
            .addMigrations(
                AuralisDatabase.MIGRATION_3_4,
                AuralisDatabase.MIGRATION_4_5,
                AuralisDatabase.MIGRATION_5_6,
                AuralisDatabase.MIGRATION_6_7,
                AuralisDatabase.MIGRATION_7_8,
                AuralisDatabase.MIGRATION_8_9,
                AuralisDatabase.MIGRATION_9_10,
                AuralisDatabase.MIGRATION_10_11,
                AuralisDatabase.MIGRATION_11_12,
                AuralisDatabase.MIGRATION_12_13,
                AuralisDatabase.MIGRATION_13_14,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val episode = migrated.episodeDao().getById("legacy-episode")
            assertNotNull(episode)
            assertEquals("Existing offline episode", episode?.title)
            assertEquals("content://legacy/audio", episode?.localUri)
            assertEquals(true, episode?.isInLibrary)

            val backfilled = migrated.downloadTaskDao()
                .getByIdentity("catalog:auralis", "remote-existing")
            assertNotNull(backfilled)
            assertEquals(DownloadTaskStatus.COMPLETED, backfilled?.status)
            assertEquals(false, backfilled?.isAutomatic)
            assertEquals("Previously downloaded catalog episode", backfilled?.title)
            assertEquals(
                false,
                migrated.episodeDao().getById("source-aware-episode")?.isInLibrary,
            )
            assertEquals(
                null,
                migrated.downloadTaskDao().getByIdentity("catalog:auralis", "legacy-remote"),
            )

            val now = System.currentTimeMillis()
            val task = DownloadTaskEntity(
                sourceId = "catalog:auralis",
                remoteId = "new-task",
                title = "New task",
                podcastName = "New podcast",
                description = "",
                durationMs = 30_000L,
                artworkUri = null,
                audioUrl = "https://example.com/new.mp3",
                expectedSizeBytes = 256L,
                expectedSha256 = "b".repeat(64),
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            migrated.downloadTaskDao().upsert(task)
            assertEquals(task, migrated.downloadTaskDao()
                .getByIdentity("catalog:auralis", "new-task"))

            val automaticTask = task.copy(
                remoteId = "automatic-task",
                isAutomatic = true,
            )
            migrated.downloadTaskDao().upsert(automaticTask)
            assertEquals(
                true,
                migrated.downloadTaskDao().getByIdentity("catalog:auralis", "automatic-task")?.isAutomatic,
            )
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}