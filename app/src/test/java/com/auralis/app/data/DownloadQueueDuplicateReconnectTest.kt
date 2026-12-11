package com.auralis.app.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.data.download.DownloadQueueEngine
import com.auralis.app.data.download.DownloadSettings
import com.auralis.app.data.download.DownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadQueueDuplicateReconnectTest {
    private lateinit var context: Context
    private lateinit var database: AuralisDatabase
    private lateinit var scope: kotlinx.coroutines.CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun concurrentEnqueueForSameEpisodePersistsExactlyOneTask() = runBlocking {
        val store = NoNetworkDownloadStore()
        val repository = LibraryRepository(
            database.episodeDao(),
            store,
            scope,
            database.downloadTaskDao(),
        )
        val episode = CatalogEpisode(
            id = "duplicate-enqueue",
            podcastId = "test-podcast",
            title = "Duplicate enqueue regression",
            description = "",
            audioUrl = "https://example.com/episode.mp3",
            durationMs = 60_000L,
        )
        val podcast = CatalogPodcast(
            id = "test-podcast",
            title = "Test podcast",
            description = "",
        )
        val ready = CountDownLatch(12)
        val start = CountDownLatch(1)

        val results = (1..12).map {
            async(Dispatchers.IO) {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                repository.enqueueDownload(episode, podcast)
            }
        }
        assertTrue("all enqueue callers should reach the start gate", ready.await(5, TimeUnit.SECONDS))
        start.countDown()
        val tasks = results.map { it.await() }

        assertTrue(tasks.all { it != null })
        assertEquals(1, database.downloadTaskDao().getAll().size)
        assertEquals(
            1,
            tasks.map { DownloadIdentity(it!!.sourceId, it.remoteId) }.toSet().size,
        )
        assertEquals(0, store.networkCalls.get())
    }

    @Test
    fun duplicateIdentityInOneQueueSnapshotExecutesOnlyOnce() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings())
        val duplicate = queueTask("same-episode")
        val executed = AtomicInteger()
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { listOf(duplicate, duplicate.copy(updatedAtEpochMs = 2L)) },
            canStart = { _, _ -> true },
            execute = { executed.incrementAndGet() },
            hasRetryablePending = { false },
        )

        assertFalse(engine.run())
        assertEquals("one identity must never occupy two transfer slots", 1, executed.get())
    }

    @Test
    fun queuedTaskCanStartOnNextRunAfterNetworkPolicyAllowsIt() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(wifiOnly = true))
        val queued = queueTask("reconnect-episode")
        val executed = AtomicInteger()
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { listOf(queued) },
            canStart = { _, current -> !current.wifiOnly },
            execute = { executed.incrementAndGet() },
            hasRetryablePending = { executed.get() == 0 },
        )

        assertTrue("Wi-Fi-only policy blocks the first attempt", engine.run())
        assertEquals(0, executed.get())

        settings.value = settings.value.copy(wifiOnly = false)
        assertFalse("the next scheduler run should drain the now-eligible task", engine.run())
        assertEquals(1, executed.get())
    }

    private fun queueTask(remoteId: String) = com.auralis.app.data.db.DownloadTaskEntity(
        sourceId = CatalogConfig.SOURCE_ID,
        remoteId = remoteId,
        title = remoteId,
        podcastName = "Test",
        description = "",
        durationMs = 1_000L,
        artworkUri = null,
        audioUrl = "https://example.com/$remoteId.mp3",
        expectedSizeBytes = null,
        expectedSha256 = null,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    private class NoNetworkDownloadStore : DownloadStore {
        val networkCalls = AtomicInteger()

        override fun hasLocalCopy(identity: DownloadIdentity) = false
        override fun uriForIdentity(identity: DownloadIdentity): Uri? = null
        override fun cancel(identity: DownloadIdentity) = Unit
        override fun download(
            identity: DownloadIdentity,
            url: String,
            expectedSizeBytes: Long?,
            expectedSha256: String?,
            onProgress: ((Float) -> Unit)?,
        ): Uri {
            networkCalls.incrementAndGet()
            error("enqueue must not start network I/O")
        }
        override fun deleteExact(identity: DownloadIdentity) = true
    }
}
