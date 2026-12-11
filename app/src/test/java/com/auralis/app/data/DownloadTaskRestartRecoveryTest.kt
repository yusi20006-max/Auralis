package com.auralis.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.download.PrivateDownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
class DownloadTaskRestartRecoveryTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun persistedQueueSurvivesDatabaseReopenAndReconciliationRestoresInterruptedWork() = runBlocking {
        val databaseName = "download-restart-${System.nanoTime()}.db"
        val now = System.currentTimeMillis()
        val downloading = task("restart-downloading", DownloadTaskStatus.DOWNLOADING, now).copy(
            bytesDownloaded = 128L,
            totalBytes = 512L,
            priority = 7,
        )
        val paused = task("restart-paused", DownloadTaskStatus.PAUSED, now).copy(
            bytesDownloaded = 64L,
            totalBytes = 256L,
            priority = 3,
        )
        val queued = task("restart-queued", DownloadTaskStatus.QUEUED, now).copy(
            priority = 1,
        )

        val firstDatabase = Room.databaseBuilder(
            context,
            AuralisDatabase::class.java,
            databaseName,
        ).allowMainThreadQueries().build()

        try {
            val dao = firstDatabase.downloadTaskDao()
            dao.upsert(downloading)
            dao.upsert(paused)
            dao.upsert(queued)
        } finally {
            firstDatabase.close()
        }

        val reopenedDatabase = Room.databaseBuilder(
            context,
            AuralisDatabase::class.java,
            databaseName,
        ).allowMainThreadQueries().build()
        val scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        try {
            val dao = reopenedDatabase.downloadTaskDao()
            val restoredBeforeReconciliation = dao.getAll().associateBy { it.remoteId }

            assertEquals(3, restoredBeforeReconciliation.size)
            assertEquals(DownloadTaskStatus.DOWNLOADING, restoredBeforeReconciliation[downloading.remoteId]?.status)
            assertEquals(128L, restoredBeforeReconciliation[downloading.remoteId]?.bytesDownloaded)
            assertEquals(7, restoredBeforeReconciliation[downloading.remoteId]?.priority)
            assertEquals(DownloadTaskStatus.PAUSED, restoredBeforeReconciliation[paused.remoteId]?.status)
            assertEquals(64L, restoredBeforeReconciliation[paused.remoteId]?.bytesDownloaded)
            assertEquals(DownloadTaskStatus.QUEUED, restoredBeforeReconciliation[queued.remoteId]?.status)

            val repository = LibraryRepository(
                reopenedDatabase.episodeDao(),
                PrivateDownloadStore(context),
                scope,
                dao,
            )
            repository.reconcileDownloadTasks()

            val reconciled = dao.getAll().associateBy { it.remoteId }
            val interrupted = reconciled[downloading.remoteId]
            assertNotNull(interrupted)
            assertEquals(
                "a process-death DOWNLOADING row without a safe partial must return to QUEUED",
                DownloadTaskStatus.QUEUED,
                interrupted?.status,
            )
            assertEquals(0L, interrupted?.bytesDownloaded)
            assertEquals(7, interrupted?.priority)

            // PAUSED remains paused, but stale byte counts are cleared when no
            // verified partial file exists. The user's pause intent and priority survive.
            val restoredPaused = reconciled[paused.remoteId]
            assertEquals(DownloadTaskStatus.PAUSED, restoredPaused?.status)
            assertEquals(0L, restoredPaused?.bytesDownloaded)
            assertEquals(3, restoredPaused?.priority)
            assertEquals(DownloadTaskStatus.QUEUED, reconciled[queued.remoteId]?.status)
            assertEquals(1, reconciled[queued.remoteId]?.priority)
        } finally {
            scope.cancel()
            reopenedDatabase.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun task(
        remoteId: String,
        status: String,
        now: Long,
    ) = DownloadTaskEntity(
        sourceId = "catalog:auralis",
        remoteId = remoteId,
        title = remoteId,
        podcastName = "Restart recovery",
        description = "Persistent queue test",
        durationMs = 60_000L,
        artworkUri = null,
        audioUrl = "https://example.com/$remoteId.mp3",
        expectedSizeBytes = null,
        expectedSha256 = null,
        status = status,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
    )
}
