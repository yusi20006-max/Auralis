package com.auralis.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadTaskDaoTest {
    private lateinit var context: Context
    private lateinit var database: AuralisDatabase
    private lateinit var dao: DownloadTaskDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.downloadTaskDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun sameRemoteIdFromDifferentSourcesRemainsIndependent() = runBlocking {
        val now = System.currentTimeMillis()
        dao.upsert(task(sourceId = "catalog:auralis", remoteId = "episode-1", createdAt = now))
        dao.upsert(task(sourceId = "rss:feed-1", remoteId = "episode-1", createdAt = now + 1))

        assertEquals(2, dao.getAll().size)
        assertNotNull(dao.getByIdentity("catalog:auralis", "episode-1"))
        assertNotNull(dao.getByIdentity("rss:feed-1", "episode-1"))
    }

    @Test
    fun upsertUpdatesOneIdentityWithoutDuplicatingIt() = runBlocking {
        val original = task()
        dao.upsert(original)
        dao.upsert(original.copy(
            status = DownloadTaskStatus.PAUSED,
            bytesDownloaded = 128L,
            updatedAtEpochMs = original.updatedAtEpochMs + 10,
        ))

        val restored = dao.getByIdentity(original.sourceId, original.remoteId)
        assertEquals(1, dao.getAll().size)
        assertEquals(DownloadTaskStatus.PAUSED, restored?.status)
        assertEquals(128L, restored?.bytesDownloaded)
        assertEquals(original.title, restored?.title)
    }

    @Test
    fun queueOrderingUsesPriorityThenCreationTime() = runBlocking {
        val now = System.currentTimeMillis()
        dao.upsert(task(remoteId = "low", priority = 0, createdAt = now))
        dao.upsert(task(remoteId = "older-high", priority = 5, createdAt = now))
        dao.upsert(task(remoteId = "newer-high", priority = 5, createdAt = now + 1))

        val ids = dao.observeAll().first().map { it.remoteId }
        assertEquals(listOf("older-high", "newer-high", "low"), ids)
    }

    @Test
    fun updatingPriorityChangesNextQueueOrderWithoutChangingTaskIdentity() = runBlocking {
        val now = System.currentTimeMillis()
        dao.upsert(task(remoteId = "normal", priority = 0, createdAt = now))
        dao.upsert(task(remoteId = "urgent", priority = 1, createdAt = now + 1))

        dao.updatePriority(
            sourceId = "catalog:auralis",
            remoteId = "normal",
            priority = 10,
            updatedAtEpochMs = now + 2,
        )

        val ordered = dao.observeAll().first()
        assertEquals(listOf("normal", "urgent"), ordered.map { it.remoteId })
        assertNotNull(dao.getByIdentity("catalog:auralis", "normal"))
        assertNotNull(dao.getByIdentity("catalog:auralis", "urgent"))
    }

    @Test
    fun updateStatePersistsPauseAndErrorMetadata() = runBlocking {
        val original = task()
        dao.upsert(original)
        dao.updateState(
            sourceId = original.sourceId,
            remoteId = original.remoteId,
            status = DownloadTaskStatus.INTERRUPTED,
            bytesDownloaded = 96L,
            totalBytes = 256L,
            errorMessage = "network unavailable",
            retryAfterEpochMillis = 1234L,
            updatedAtEpochMs = original.updatedAtEpochMs + 1,
        )

        val restored = dao.getByIdentity(original.sourceId, original.remoteId)
        assertEquals(DownloadTaskStatus.INTERRUPTED, restored?.status)
        assertEquals(96L, restored?.bytesDownloaded)
        assertEquals(256L, restored?.totalBytes)
        assertEquals("network unavailable", restored?.errorMessage)
        assertEquals(1234L, restored?.retryAfterEpochMillis)
    }

    @Test
    fun clearingAutomaticQueueNeverDeletesManualTasksOrActiveTransfers() = runBlocking {
        val now = System.currentTimeMillis()
        dao.upsert(task(remoteId = "manual"))
        dao.upsert(task(sourceId = "rss:feed", remoteId = "auto-queued").copy(isAutomatic = true))
        dao.upsert(task(sourceId = "rss:feed", remoteId = "auto-interrupted").copy(
            isAutomatic = true,
            status = DownloadTaskStatus.INTERRUPTED,
        ))
        dao.upsert(task(sourceId = "rss:feed", remoteId = "auto-active").copy(
            isAutomatic = true,
            status = DownloadTaskStatus.DOWNLOADING,
        ))

        dao.deletePendingAutomatic()

        assertNotNull(dao.getByIdentity("catalog:auralis", "manual"))
        assertEquals(null, dao.getByIdentity("rss:feed", "auto-queued"))
        assertEquals(null, dao.getByIdentity("rss:feed", "auto-interrupted"))
        assertNotNull(dao.getByIdentity("rss:feed", "auto-active"))
    }

    private fun task(
        sourceId: String = "catalog:auralis",
        remoteId: String = "episode-1",
        priority: Int = 0,
        createdAt: Long = System.currentTimeMillis(),
    ) = DownloadTaskEntity(
        sourceId = sourceId,
        remoteId = remoteId,
        title = "Test episode",
        podcastName = "Test podcast",
        description = "Description",
        durationMs = 60_000L,
        artworkUri = null,
        audioUrl = "https://example.com/audio.mp3",
        expectedSizeBytes = 256L,
        expectedSha256 = "a".repeat(64),
        priority = priority,
        createdAtEpochMs = createdAt,
        updatedAtEpochMs = createdAt,
    )
}
