package com.auralis.app.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.download.DownloadCancelledException
import com.auralis.app.data.download.DownloadPausedException
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.data.download.DownloadStore
import com.auralis.app.data.download.DownloadTransferProgress
import com.auralis.app.data.download.PrivateDownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: AuralisDatabase
    private lateinit var repositoryScope: kotlinx.coroutines.CoroutineScope
    private lateinit var repository: LibraryRepository

    private val samplePodcast = CatalogPodcast(
        id = "ai-philosophy",
        title = "Philosophy",
        description = "test",
    )

    private val sampleEpisode = CatalogEpisode(
        id = "ep-philo-1",
        podcastId = "ai-philosophy",
        title = "Can machines understand?",
        description = "desc",
        audioUrl = "https://example.com/a.mp3",
        durationMs = 60_000L,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repositoryScope = kotlinx.coroutines.CoroutineScope(
            SupervisorJob() + Dispatchers.Unconfined,
        )
        repository = LibraryRepository(
            database.episodeDao(),
            PrivateDownloadStore(context),
            repositoryScope,
        )
    }

    private fun repositoryDownloadStoreFile(sourceId: String, remoteId: String) =
        PrivateDownloadStore(context).fileForIdentity(sourceId, remoteId)

    @Test
    fun catalogPlaybackEpisodeIsPersistedWithoutAddingLibraryMembership() = runBlocking {
        val first = repository.addOrGetStreamEpisode(sampleEpisode, samplePodcast)
        val stored = database.episodeDao().getById(first.id)

        assertNotNull(stored)
        assertEquals(CatalogConfig.SOURCE_ID, stored?.sourceId)
        assertEquals(sampleEpisode.id, stored?.remoteId)
        assertFalse(stored?.isInLibrary ?: true)

        val existingLocalUri = "content://downloads/existing"
        database.episodeDao().upsert(
            EpisodeEntity.from(first).copy(
                localUri = existingLocalUri,
                lastPositionMs = 12_345L,
                lastPlayedAt = 123_456L,
                isInLibrary = false,
            ),
        )

        val second = repository.addOrGetStreamEpisode(
            sampleEpisode.copy(
                title = "Updated title",
                description = "Updated description",
                audioUrl = "https://example.com/updated.mp3",
                durationMs = 90_000L,
                isAiGenerated = false,
            ),
            samplePodcast.copy(title = "Updated podcast"),
        )
        val updated = database.episodeDao().getById(first.id)

        assertEquals(first.id, second.id)
        assertEquals("Updated title", updated?.title)
        assertEquals("Updated podcast", updated?.podcastName)
        assertEquals("Updated description", updated?.description)
        assertEquals(90_000L, updated?.durationMs)
        assertEquals("https://example.com/updated.mp3", updated?.audioUrl)
        assertFalse(updated?.isAiGenerated ?: true)
        assertEquals(existingLocalUri, updated?.localUri)
        assertEquals(12_345L, updated?.lastPositionMs)
        assertEquals(123_456L, updated?.lastPlayedAt)
        assertFalse(updated?.isInLibrary ?: true)
    }

    @After
    fun tearDown() {
        repositoryScope.cancel()
        database.close()
    }

    @Test
    fun addLocalEpisodeReturnsExistingDatabaseRowBeforeFlowEmits() = runBlocking {
        val uri = Uri.parse("content://media/audio/existing")
        val existing = EpisodeEntity(
            id = "persisted-id",
            title = "Already saved",
            localUri = uri.toString(),
        )
        database.episodeDao().upsert(existing)

        val returned = repository.addLocalEpisode(uri, "New title")

        assertEquals("persisted-id", returned.id)
        assertEquals("Already saved", returned.title)
        assertEquals(1, database.episodeDao().observeAll().first().size)
    }

    @Test
    fun addLocalEpisodePersistsDifferentUrisAsSeparateRows() = runBlocking {
        val first = repository.addLocalEpisode(
            Uri.parse("content://media/audio/one"),
            "One",
        )
        val second = repository.addLocalEpisode(
            Uri.parse("content://media/audio/two"),
            "Two",
        )

        assertNotEquals(first.id, second.id)
        val rows = database.episodeDao().observeAll().first()
        assertEquals(2, rows.size)
    }

    @Test
    fun concurrentAddsForSameUriReturnOnePersistedEpisode() = runBlocking {
        val uri = Uri.parse("content://media/audio/concurrent")
        val results = (1..12).map { index ->
            async(Dispatchers.IO) {
                repository.addLocalEpisode(uri, "Title $index")
            }
        }.map { it.await() }

        assertEquals(1, results.map { it.id }.toSet().size)
        val rows = database.episodeDao().observeAll().first()
        assertEquals(1, rows.size)
        assertTrue(results.all { it.localUri == uri })
        assertEquals(rows.single().id, results.first().id)
    }

    @Test
    fun removingLibraryMembershipPreservesDownloadedFile() = runBlocking {
        val remoteId = "preserve-download-${System.nanoTime()}"
        val sourceId = CatalogConfig.SOURCE_ID
        val file = repositoryDownloadStoreFile(sourceId, remoteId)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(128) { 5 })
        val episodeId = "downloaded-row-${System.nanoTime()}"
        database.episodeDao().upsert(
            EpisodeEntity(
                id = episodeId,
                title = "Downloaded episode",
                remoteId = remoteId,
                sourceId = sourceId,
                localUri = Uri.parse("content://test/downloaded").toString(),
            ),
        )

        repository.deleteEpisode(episodeId)
        val retainedRows = database.episodeDao().observeAll().first { rows ->
            rows.any { it.id == episodeId && !it.isInLibrary }
        }
        assertEquals(1, retainedRows.size)
        assertTrue(repository.libraryEpisodes.first { rows -> rows.none { it.id == episodeId } }.isEmpty())

        assertTrue("removing Library membership must preserve the offline file", file.isFile)
        assertTrue(file.length() > 64L)
        file.delete()
        Unit
    }

    @Test
    fun explicitDeleteDownloadRemovesExactFileButKeepsLibraryMembership() = runBlocking {
        val remoteId = "explicit-delete-${System.nanoTime()}"
        val sourceId = CatalogConfig.SOURCE_ID
        val file = repositoryDownloadStoreFile(sourceId, remoteId)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(128) { 6 })
        val episodeId = "explicit-download-row-${System.nanoTime()}"
        database.episodeDao().upsert(
            EpisodeEntity(
                id = episodeId,
                title = "Keep library row",
                remoteId = remoteId,
                sourceId = sourceId,
                localUri = Uri.parse("content://test/private-download").toString(),
            ),
        )

        repository.deleteDownload(episodeId)
        val updated = database.episodeDao().observeAll().first { rows ->
            rows.any { it.id == episodeId && it.localUri == null }
        }

        assertEquals(1, updated.size)
        assertTrue("explicit delete should remove the exact private file", !file.exists())
        assertNotNull(database.episodeDao().getById(episodeId))
    }

    @Test
    fun explicitDeleteDownloadPreservesAmbiguousLegacyFileAndUri() = runBlocking {
        val remoteId = "legacy-explicit-delete-${System.nanoTime()}"
        val legacyFile = PrivateDownloadStore(context).fileForRemoteId(remoteId)
        legacyFile.parentFile?.mkdirs()
        legacyFile.writeBytes(ByteArray(128) { 8 })
        val episodeId = "legacy-download-row-${System.nanoTime()}"
        val legacyUri = Uri.fromFile(legacyFile).toString()
        database.episodeDao().upsert(
            EpisodeEntity(
                id = episodeId,
                title = "Ambiguous legacy download",
                remoteId = remoteId,
                sourceId = null,
                localUri = legacyUri,
            ),
        )

        repository.deleteDownload(episodeId)
        val row = database.episodeDao().getById(episodeId)

        assertTrue("ambiguous legacy file must be preserved", legacyFile.isFile)
        assertEquals("legacy URI must remain available", legacyUri, row?.localUri)
        assertNotNull(row)
        legacyFile.delete()
        Unit
    }

    @Test
    fun removeFromLibraryPreservesExactPrivateDownloadAndDownloadedStatus() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val file = repositoryDownloadStoreFile(identity.sourceId!!, identity.remoteId)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(256) { 11 })
        val added = repository.addToLibrary(sampleEpisode, samplePodcast)
        assertNotNull(added.localUri)

        assertTrue(repository.removeFromLibrary(identity))

        val removed = database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId)
        assertNotNull(removed)
        assertEquals(false, removed?.isInLibrary)
        assertTrue(repository.libraryEpisodes.first { rows -> rows.none { it.remoteId == identity.remoteId } }.isEmpty())
        assertTrue("removing Library membership must not delete the private file", file.isFile)
        assertTrue(repository.isDownloaded(identity))

        val reAdded = repository.addToLibrary(sampleEpisode, samplePodcast)
        assertNotNull(reAdded.localUri)
        assertEquals(added.id, reAdded.id)
        assertEquals(true, database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId)?.isInLibrary)
        assertTrue("re-adding membership must reuse the existing private file", file.isFile)
        file.delete()
        Unit
    }

    @Test
    fun removedLibraryMembershipKeepsDownloadRowHistoryAndOfflineFile() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val file = repositoryDownloadStoreFile(identity.sourceId!!, identity.remoteId)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(256) { 13 })
        val added = repository.addToLibrary(sampleEpisode, samplePodcast)
        database.episodeDao().updatePosition(added.id, 9_000L, 1_700_000_000_000L)

        assertTrue(repository.removeFromLibrary(identity))

        val row = database.episodeDao().getById(added.id)
        assertNotNull(row)
        assertFalse(row!!.isInLibrary)
        assertNotNull(row.localUri)
        assertTrue(database.episodeDao().getDownloadedEpisodes().any { it.id == added.id })
        assertTrue(database.episodeDao().getRecentlyPlayed().any { it.id == added.id })
        assertTrue(repository.libraryEpisodes.first().none { it.id == added.id })

        val episode = repository.episodes.first { rows -> rows.any { it.id == added.id } }
            .first { it.id == added.id }
        assertNotNull(repository.privateDownloadUri(episode))
        assertTrue("removing Library membership must not delete the offline file", file.isFile)
        file.delete()
        Unit
    }

    @Test
    fun concurrentAddToLibraryRequestsCreateExactlyOneDurableMembership() = runBlocking {
        val results = (1..12).map {
            async(Dispatchers.IO) { repository.addToLibrary(sampleEpisode, samplePodcast) }
        }.map { it.await() }

        assertEquals(1, results.map { it.id }.toSet().size)
        val rows = database.episodeDao().observeAll().first()
        assertEquals(1, rows.count {
            it.sourceId == CatalogConfig.SOURCE_ID && it.remoteId == sampleEpisode.id
        })
    }

    @Test
    fun downloadCreatesNonMemberRecordWithoutPriorAddAction() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val store = RecordingDownloadStore()
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)

        val downloaded = testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast)

        assertNotNull(downloaded)
        assertTrue(store.completed.contains(identity))
        val row = database.episodeDao().getBySourceAndRemoteId(identity.sourceId!!, identity.remoteId)
        assertNotNull(row)
        assertNotNull(row?.localUri)
        assertEquals(false, row?.isInLibrary)
        assertTrue(testRepository.libraryEpisodes.first().isEmpty())
        assertEquals(1, database.episodeDao().observeAll().first().size)
    }

    @Test
    fun enqueueDownloadPersistsQueuedTaskWithoutStartingNetworkOrAddingLibraryMembership() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)

        assertNotNull(queued)
        assertEquals(DownloadTaskStatus.QUEUED, queued?.status)
        assertEquals(0, store.totalCalls.get())
        assertNull(database.episodeDao().getBySourceAndRemoteId(CatalogConfig.SOURCE_ID, sampleEpisode.id))
        assertTrue(taskDao.getByIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id) != null)
        assertTrue(testRepository.libraryEpisodes.first().isEmpty())
    }

    @Test
    fun enqueueDownloadCarriesCatalogIntegrityMetadataIntoTheDurableTask() = runBlocking {
        val sha = "c".repeat(64)
        val episode = sampleEpisode.copy(
            mimeType = "audio/mpeg",
            sizeBytes = 4_096L,
            sha256 = sha,
        )
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            RecordingDownloadStore(),
            repositoryScope,
            taskDao,
        )

        val queued = testRepository.enqueueDownload(episode, samplePodcast)

        assertNotNull(queued)
        assertEquals(4_096L, queued?.expectedSizeBytes)
        assertEquals(sha, queued?.expectedSha256)
        assertEquals(4_096L, queued?.totalBytes)
    }

    @Test
    fun cancellingQueuedTaskDeletesItsPersistentRecordWithoutStartingNetwork() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)!!
        val identity = queued.identity()

        testRepository.cancelDownload(identity)
        kotlinx.coroutines.withTimeout(5_000L) {
            taskDao.observeAll().first { tasks ->
                tasks.none { it.sourceId == identity.sourceId && it.remoteId == identity.remoteId }
            }
        }

        assertNull(taskDao.getByIdentity(identity.sourceId!!, identity.remoteId))
        assertTrue(store.cancelled.contains(identity))
        assertEquals(0, store.totalCalls.get())
    }

    @Test
    fun resumingPausedTaskReturnsItToQueueAndClearsPauseSignal() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)!!
        val identity = queued.identity()

        testRepository.pauseDownload(identity)
        kotlinx.coroutines.withTimeout(5_000L) {
            taskDao.observeAll().first { tasks ->
                tasks.any {
                    it.sourceId == identity.sourceId && it.remoteId == identity.remoteId &&
                        it.status == DownloadTaskStatus.PAUSED
                }
            }
        }
        assertEquals(
            DownloadTaskStatus.PAUSED,
            taskDao.getByIdentity(identity.sourceId!!, identity.remoteId)?.status,
        )

        assertTrue(testRepository.resumeDownloadTask(identity))
        assertEquals(
            DownloadTaskStatus.QUEUED,
            taskDao.getByIdentity(identity.sourceId!!, identity.remoteId)?.status,
        )
        assertEquals(1, store.resumeCalls.get())
    }

    @Test
    fun pausingQueuedTaskPreventsWorkerFromStartingIt() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)!!
        val identity = queued.identity()

        testRepository.pauseDownload(identity)
        kotlinx.coroutines.withTimeout(5_000L) {
            taskDao.observeAll().first { tasks ->
                tasks.any {
                    it.sourceId == identity.sourceId && it.remoteId == identity.remoteId &&
                        it.status == DownloadTaskStatus.PAUSED
                }
            }
        }
        val result = testRepository.downloadPersistedTask(queued)

        assertNull(result)
        assertEquals(0, store.totalCalls.get())
        assertEquals(
            DownloadTaskStatus.PAUSED,
            taskDao.getByIdentity(identity.sourceId!!, identity.remoteId)?.status,
        )
    }

    @Test
    fun repeatedEnqueueUsesOneDurableTaskAndDoesNotDowngradeActiveWork() = runBlocking {
        val taskDao = database.downloadTaskDao()
        val store = RecordingDownloadStore()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        val first = testRepository.enqueueDownload(sampleEpisode, samplePodcast)
        val second = testRepository.enqueueDownload(sampleEpisode, samplePodcast)
        assertEquals(first?.sourceId, second?.sourceId)
        assertEquals(first?.remoteId, second?.remoteId)
        assertEquals(1, taskDao.getAll().size)

        taskDao.updateState(
            CatalogConfig.SOURCE_ID,
            sampleEpisode.id,
            DownloadTaskStatus.DOWNLOADING,
            32L,
            null,
            null,
            null,
            System.currentTimeMillis(),
        )
        val third = testRepository.enqueueDownload(sampleEpisode, samplePodcast)
        assertEquals(DownloadTaskStatus.DOWNLOADING, third?.status)
        assertEquals(1, taskDao.getAll().size)
    }

    @Test
    fun deletingCompletedDownloadRemovesTaskButKeepsLibraryMembership() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val added = testRepository.addToLibrary(sampleEpisode, samplePodcast)
        val downloaded = testRepository.downloadEpisodeOffline(sampleEpisode, samplePodcast)
        assertNotNull(downloaded)
        assertNotNull(database.episodeDao().getById(added.id)?.localUri)

        testRepository.deleteDownload(added.id)
        kotlinx.coroutines.withTimeout(5_000L) {
            database.episodeDao().observeAll().first { rows ->
                rows.any { it.id == added.id && it.localUri == null }
            }
        }

        // The episode URI and download task live in separate DAO tables. Wait for
        // both sides of the asynchronous delete before asserting the final state.
        kotlinx.coroutines.withTimeout(5_000L) {
            while (taskDao.getByIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id) != null) {
                delay(10L)
            }
        }

        val retained = database.episodeDao().getById(added.id)
        assertNotNull(retained)
        assertTrue(retained!!.isInLibrary)
        assertNull(retained.localUri)
        assertNull(taskDao.getByIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id))
    }

    @Test
    fun persistedTaskRunnerCompletesQueuedTaskWithoutLibraryMembership() = runBlocking {
        val taskDao = database.downloadTaskDao()
        val store = RecordingDownloadStore()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)!!
        val downloaded = testRepository.downloadPersistedTask(queued)

        assertNotNull(downloaded)
        assertEquals(1, store.resumeCalls.get())
        assertFalse(testRepository.downloadSpeeds.value.containsKey(DownloadIdentity(
            CatalogConfig.SOURCE_ID,
            sampleEpisode.id,
        )))
        assertEquals(DownloadTaskStatus.COMPLETED, taskDao.getByIdentity(
            CatalogConfig.SOURCE_ID,
            sampleEpisode.id,
        )?.status)
        assertEquals(false, database.episodeDao()
            .getBySourceAndRemoteId(CatalogConfig.SOURCE_ID, sampleEpisode.id)?.isInLibrary)
        assertTrue(testRepository.libraryEpisodes.first().isEmpty())
    }

    @Test
    fun completedDownloadCanBeExplicitlyAddedToLibraryWithoutDuplicates() = runBlocking {
        val store = RecordingDownloadStore()
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        val downloaded = testRepository.downloadEpisodeOffline(sampleEpisode, samplePodcast)

        assertNotNull(downloaded)
        val task = taskDao.getByIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        assertNotNull(task)
        assertEquals(DownloadTaskStatus.COMPLETED, task?.status)
        assertEquals(sampleEpisode.title, task?.title)
        assertEquals(samplePodcast.title, task?.podcastName)
        assertEquals(sampleEpisode.audioUrl, task?.audioUrl)
        assertEquals(false, database.episodeDao()
            .getBySourceAndRemoteId(CatalogConfig.SOURCE_ID, sampleEpisode.id)?.isInLibrary)
        assertTrue(testRepository.libraryEpisodes.first().isEmpty())

        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        assertTrue(testRepository.addDownloadedTaskToLibrary(identity))
        assertEquals(true, database.episodeDao()
            .getBySourceAndRemoteId(CatalogConfig.SOURCE_ID, sampleEpisode.id)?.isInLibrary)
        assertEquals(1, testRepository.libraryEpisodes.first { it.size == 1 }.size)

        assertTrue(testRepository.addDownloadedTaskToLibrary(identity))
        assertEquals(1, testRepository.libraryEpisodes.first { it.size == 1 }.size)
    }

    @Test
    fun startupReconciliationRestoresInterruptedTaskWhenPartialIsSafelyResumable() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, "restart-interrupted")
        val taskDao = database.downloadTaskDao()
        val now = System.currentTimeMillis()
        taskDao.upsert(
            DownloadTaskEntity(
                sourceId = identity.sourceId!!,
                remoteId = identity.remoteId,
                title = "Interrupted episode",
                podcastName = samplePodcast.title,
                description = sampleEpisode.description,
                durationMs = sampleEpisode.durationMs,
                artworkUri = null,
                audioUrl = sampleEpisode.audioUrl,
                expectedSizeBytes = 256L,
                expectedSha256 = "a".repeat(64),
                status = DownloadTaskStatus.DOWNLOADING,
                bytesDownloaded = 96L,
                totalBytes = 256L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
        val store = RecordingDownloadStore(
            partialBytesValue = 128L,
            resumablePartial = true,
        )
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        testRepository.reconcileDownloadTasks()

        val restored = taskDao.getByIdentity(identity.sourceId, identity.remoteId)
        assertEquals(DownloadTaskStatus.INTERRUPTED, restored?.status)
        assertEquals(128L, restored?.bytesDownloaded)
        assertEquals(256L, restored?.totalBytes)
    }

    @Test
    fun startupReconciliationMarksMissingCompletedFileAsFailedWithoutDeletingLibraryRows() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, "restart-missing-complete")
        val taskDao = database.downloadTaskDao()
        val now = System.currentTimeMillis()
        taskDao.upsert(
            DownloadTaskEntity(
                sourceId = identity.sourceId!!,
                remoteId = identity.remoteId,
                title = "Missing completed episode",
                podcastName = samplePodcast.title,
                description = sampleEpisode.description,
                durationMs = sampleEpisode.durationMs,
                artworkUri = null,
                audioUrl = sampleEpisode.audioUrl,
                expectedSizeBytes = null,
                expectedSha256 = null,
                status = DownloadTaskStatus.COMPLETED,
                bytesDownloaded = 512L,
                totalBytes = 512L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
        val testRepository = LibraryRepository(
            database.episodeDao(),
            RecordingDownloadStore(),
            repositoryScope,
            taskDao,
        )

        testRepository.reconcileDownloadTasks()

        val restored = taskDao.getByIdentity(identity.sourceId, identity.remoteId)
        assertEquals(DownloadTaskStatus.FAILED, restored?.status)
        assertEquals(0L, restored?.bytesDownloaded)
        assertTrue(restored?.errorMessage?.contains("پیدا نشد") == true)
        assertNull(database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId))
    }

    @Test
    fun startupReconciliationRecognizesCompletedPrivateFile() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, "restart-completed")
        val taskDao = database.downloadTaskDao()
        val now = System.currentTimeMillis()
        taskDao.upsert(
            DownloadTaskEntity(
                sourceId = identity.sourceId!!,
                remoteId = identity.remoteId,
                title = "Completed episode",
                podcastName = samplePodcast.title,
                description = sampleEpisode.description,
                durationMs = sampleEpisode.durationMs,
                artworkUri = null,
                audioUrl = sampleEpisode.audioUrl,
                expectedSizeBytes = 512L,
                expectedSha256 = "b".repeat(64),
                status = DownloadTaskStatus.DOWNLOADING,
                bytesDownloaded = 256L,
                totalBytes = 512L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
        val store = RecordingDownloadStore(completedBytesValue = 512L).apply {
            completed.add(identity)
        }
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        testRepository.reconcileDownloadTasks()

        val restored = taskDao.getByIdentity(identity.sourceId, identity.remoteId)
        assertEquals(DownloadTaskStatus.COMPLETED, restored?.status)
        assertEquals(512L, restored?.bytesDownloaded)
        assertEquals(512L, restored?.totalBytes)
    }

    @Test
    fun pausePersistsPausedTaskAndRetainedPartialByteCount() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val paused = java.util.concurrent.atomic.AtomicBoolean(false)
        val store = object : DownloadStore {
            override fun hasLocalCopy(identity: DownloadIdentity): Boolean = false
            override fun uriForIdentity(identity: DownloadIdentity): Uri? = null
            override fun cancel(identity: DownloadIdentity) { paused.set(true) }
            override fun pause(identity: DownloadIdentity) { paused.set(true) }
            override fun partialBytes(identity: DownloadIdentity): Long = 128L
            override fun hasResumablePartial(
                identity: DownloadIdentity,
                url: String,
                expectedSizeBytes: Long?,
                expectedSha256: String?,
            ): Boolean = true
            override fun download(
                identity: DownloadIdentity,
                url: String,
                expectedSizeBytes: Long?,
                expectedSha256: String?,
                onProgress: ((Float) -> Unit)?,
            ): Uri {
                started.countDown()
                if (!release.await(5, TimeUnit.SECONDS)) throw IOException("pause test timed out")
                if (paused.get()) throw DownloadPausedException(identity.remoteId)
                throw IOException("test expected pause")
            }
            override fun deleteExact(identity: DownloadIdentity): Boolean = true
        }
        val taskDao = database.downloadTaskDao()
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val work = async(Dispatchers.IO) {
            testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast)
        }

        assertTrue(started.await(5, TimeUnit.SECONDS))
        testRepository.pauseDownload(identity)
        release.countDown()
        assertNull(work.await())

        val task = taskDao.getByIdentity(identity.sourceId!!, identity.remoteId)
        assertNotNull(task)
        assertEquals(DownloadTaskStatus.PAUSED, task?.status)
        assertEquals(128L, task?.bytesDownloaded)
        assertNull(database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId))
    }

    @Test
    fun downloadOnlyEpisodeCanBeAddedAndRemovedWithoutLosingItsFile() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val store = RecordingDownloadStore()
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)

        val downloaded = testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast)
        assertNotNull(downloaded)
        assertEquals(false, database.episodeDao().getBySourceAndRemoteId(identity.sourceId!!, identity.remoteId)?.isInLibrary)
        assertTrue(testRepository.libraryEpisodes.first().isEmpty())

        val added = testRepository.addToLibrary(sampleEpisode, samplePodcast)
        assertEquals(downloaded?.id, added.id)
        assertEquals(true, added.isInLibrary)
        assertEquals(1, testRepository.libraryEpisodes.first { it.any { member -> member.id == added.id } }.size)

        assertTrue(testRepository.removeFromLibrary(identity))
        val retained = database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId)
        assertNotNull(retained)
        assertEquals(false, retained?.isInLibrary)
        assertTrue(testRepository.isDownloaded(identity))
        val playable = testRepository.addOrGetStreamEpisode(sampleEpisode, samplePodcast)
        assertNotNull(playable.localUri)
        assertTrue(testRepository.libraryEpisodes.first { it.none { member -> member.id == added.id } }.isEmpty())
    }

    @Test
    fun explicitLibraryMembershipSurvivesDatabaseRestart() = runBlocking {
        val databaseName = "catalog-library-restart-" + System.nanoTime() + ".db"
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val persistentScope = kotlinx.coroutines.CoroutineScope(
            SupervisorJob() + Dispatchers.Unconfined,
        )
        val firstDatabase = Room.databaseBuilder(
            context,
            AuralisDatabase::class.java,
            databaseName,
        ).allowMainThreadQueries().build()

        try {
            val persistentRepository = LibraryRepository(
                firstDatabase.episodeDao(),
                PrivateDownloadStore(context),
                persistentScope,
            )
            val added = persistentRepository.addToLibrary(sampleEpisode, samplePodcast)
            assertNotNull(firstDatabase.episodeDao().getById(added.id))
            val now = System.currentTimeMillis()
            firstDatabase.downloadTaskDao().upsert(
                DownloadTaskEntity(
                    sourceId = identity.sourceId!!,
                    remoteId = "process-death-download",
                    title = "Persisted in-progress task",
                    podcastName = samplePodcast.title,
                    description = sampleEpisode.description,
                    durationMs = sampleEpisode.durationMs,
                    artworkUri = null,
                    audioUrl = sampleEpisode.audioUrl,
                    expectedSizeBytes = 256L,
                    expectedSha256 = "c".repeat(64),
                    status = DownloadTaskStatus.DOWNLOADING,
                    bytesDownloaded = 64L,
                    totalBytes = 256L,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )
            firstDatabase.close()

            val reopenedDatabase = Room.databaseBuilder(
                context,
                AuralisDatabase::class.java,
                databaseName,
            ).allowMainThreadQueries().build()
            try {
                val restored = reopenedDatabase.episodeDao().getBySourceAndRemoteId(
                    identity.sourceId!!,
                    identity.remoteId,
                )
                assertNotNull(restored)
                assertEquals(added.id, restored?.id)

                val persistedTask = reopenedDatabase.downloadTaskDao()
                    .getByIdentity(identity.sourceId!!, "process-death-download")
                assertNotNull(persistedTask)
                assertEquals(DownloadTaskStatus.DOWNLOADING, persistedTask?.status)
                val restartStore = RecordingDownloadStore(
                    partialBytesValue = 96L,
                    resumablePartial = true,
                )
                val reopenedRepository = LibraryRepository(
                    reopenedDatabase.episodeDao(),
                    restartStore,
                    persistentScope,
                    reopenedDatabase.downloadTaskDao(),
                )
                reopenedRepository.reconcileDownloadTasks()
                val recoveredTask = reopenedDatabase.downloadTaskDao()
                    .getByIdentity(identity.sourceId, "process-death-download")
                assertEquals(DownloadTaskStatus.INTERRUPTED, recoveredTask?.status)
                assertEquals(96L, recoveredTask?.bytesDownloaded)
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            runCatching { firstDatabase.close() }
            persistentScope.cancel()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun streamResolvePersistsPlayableRowWithoutLibraryMembership() = runBlocking {
        val resolved = repository.addOrGetStreamEpisode(sampleEpisode, samplePodcast)

        assertEquals(CatalogConfig.SOURCE_ID, resolved.sourceId)
        assertEquals(sampleEpisode.id, resolved.remoteId)
        val stored = database.episodeDao().getById(resolved.id)
        assertNotNull(stored)
        assertFalse(stored?.isInLibrary ?: true)
        assertEquals(1, database.episodeDao().observeAll().first().size)
        repository.episodes.first { rows -> rows.any { it.id == resolved.id } }
        assertTrue(repository.libraryEpisodes.first().isEmpty())
    }

    @Test
    fun addToLibraryCreatesDurableMembershipWithSourceId() = runBlocking {
        val added = repository.addToLibrary(sampleEpisode, samplePodcast)

        assertEquals(CatalogConfig.SOURCE_ID, added.sourceId)
        assertEquals(sampleEpisode.id, added.remoteId)

        val rows = database.episodeDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals(CatalogConfig.SOURCE_ID, rows.single().sourceId)
        assertEquals(sampleEpisode.id, rows.single().remoteId)
    }

    @Test
    fun addToLibraryIsIdempotentForSameCompositeIdentity() = runBlocking {
        val first = repository.addToLibrary(sampleEpisode, samplePodcast)
        val second = repository.addToLibrary(sampleEpisode, samplePodcast)

        assertEquals(first.id, second.id)
        assertEquals(1, database.episodeDao().observeAll().first().size)
    }

    @Test
    fun streamResolveReturnsExistingLibraryRowAfterAddToLibrary() = runBlocking {
        val added = repository.addToLibrary(sampleEpisode, samplePodcast)
        repository.episodes.first { list -> list.any { it.id == added.id } }

        val resolved = repository.addOrGetStreamEpisode(sampleEpisode, samplePodcast)
        assertEquals(added.id, resolved.id)
        assertEquals(CatalogConfig.SOURCE_ID, resolved.sourceId)
    }

    @Test
    fun legacyNullSourceRowIsNotClaimedByCatalogCompositeLookup() = runBlocking {
        database.episodeDao().upsert(
            EpisodeEntity(
                id = "legacy-row",
                title = "Legacy",
                remoteId = sampleEpisode.id,
                sourceId = null,
            ),
        )
        repository.episodes.first { it.any { row -> row.id == "legacy-row" } }

        val resolved = repository.addOrGetStreamEpisode(sampleEpisode, samplePodcast)
        assertNotEquals("legacy-row", resolved.id)
        assertEquals(CatalogConfig.SOURCE_ID, resolved.sourceId)

        val legacy = database.episodeDao().getById("legacy-row")
        assertNotNull(legacy)
        assertNull(legacy!!.sourceId)
    }
    @Test
    fun sameRemoteIdFromDifferentSourcesDownloadsConcurrentlyWithIndependentProgress() = runBlocking {
        val store = RecordingDownloadStore(started = CountDownLatch(2), release = CountDownLatch(1))
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)
        val first = DownloadIdentity("catalog:auralis", sampleEpisode.id)
        val second = DownloadIdentity("rss:feed-42", sampleEpisode.id)
        val firstTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(first, sampleEpisode, samplePodcast) }
        val secondTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(second, sampleEpisode, samplePodcast) }

        try {
            assertTrue(
                "both source identities should enter download concurrently",
                store.started!!.await(5, TimeUnit.SECONDS),
            )
            val active = withTimeout(5_000) {
                testRepository.downloadingIdentities.first { it.contains(first) && it.contains(second) }
            }
            assertEquals(setOf(first, second), active)
            val progress = withTimeout(5_000) {
                testRepository.downloadProgress.first {
                    it[first] == 0.25f && it[second] == 0.75f
                }
            }
            assertEquals(0.25f, progress[first]!!, 0.001f)
            assertEquals(0.75f, progress[second]!!, 0.001f)
        } finally {
            // Always release the fake transfers, including when a bounded assertion fails.
            store.release!!.countDown()
        }

        val firstEpisode = withTimeout(5_000) { firstTask.await() }
        val secondEpisode = withTimeout(5_000) { secondTask.await() }
        assertEquals(first.sourceId, firstEpisode?.sourceId)
        assertEquals(second.sourceId, secondEpisode?.sourceId)
        assertEquals(2, store.totalCalls.get())
        assertFalse(testRepository.downloadingIdentities.value.contains(first))
        assertFalse(testRepository.downloadingIdentities.value.contains(second))
        assertFalse(testRepository.downloadProgress.value.containsKey(first))
        assertFalse(testRepository.downloadProgress.value.containsKey(second))
    }

    @Test
    fun cancellingOneSourceDoesNotCancelAnotherWithSameRemoteId() = runBlocking {
        val store = RecordingDownloadStore(started = CountDownLatch(2), release = CountDownLatch(1))
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)
        val first = DownloadIdentity("catalog:auralis", sampleEpisode.id)
        val second = DownloadIdentity("rss:feed-42", sampleEpisode.id)
        val firstTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(first, sampleEpisode, samplePodcast) }
        val secondTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(second, sampleEpisode, samplePodcast) }

        assertTrue(store.started!!.await(5, TimeUnit.SECONDS))
        testRepository.cancelDownload(first)
        store.release!!.countDown()
        assertNull(firstTask.await())
        assertEquals(second.sourceId, secondTask.await()?.sourceId)
        assertEquals(setOf(first), store.cancelled.toSet())
        assertTrue(store.completed.contains(second))
        assertFalse(store.completed.contains(first))
    }

    @Test
    fun retryErrorAndProgressRemainScopedToTheirSourceIdentity() = runBlocking {
        val first = DownloadIdentity("catalog:auralis", sampleEpisode.id)
        val second = DownloadIdentity("rss:feed-42", sampleEpisode.id)
        val store = RecordingDownloadStore(failNext = setOf(first))
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)
        val firstTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(first, sampleEpisode, samplePodcast) }
        val secondTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(second, sampleEpisode, samplePodcast) }

        assertNull(firstTask.await())
        assertEquals(second.sourceId, secondTask.await()?.sourceId)
        assertTrue(testRepository.downloadErrors.value.containsKey(first))
        assertFalse(testRepository.downloadErrors.value.containsKey(second))
        val retry = testRepository.downloadEpisodeOffline(first, sampleEpisode, samplePodcast)
        assertEquals(first.sourceId, retry?.sourceId)
        assertFalse(testRepository.downloadErrors.value.containsKey(first))
        assertEquals(2, store.callsFor(first))
        assertEquals(1, store.callsFor(second))
    }

    @Test
    fun concurrentRequestsForSameIdentityShareOneDownloadAndOneLibraryRow() = runBlocking {
        val identity = DownloadIdentity("catalog:auralis", sampleEpisode.id)
        val store = RecordingDownloadStore(started = CountDownLatch(1), release = CountDownLatch(1))
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)
        val firstTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast) }
        assertTrue(store.started!!.await(5, TimeUnit.SECONDS))
        val secondTask = async(Dispatchers.IO) { testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast) }
        delay(100)
        assertEquals("the second same-identity request must wait for the first", 1, store.callsFor(identity))
        store.release!!.countDown()
        val firstEpisode = firstTask.await()
        val secondEpisode = secondTask.await()
        assertNotNull(firstEpisode)
        assertEquals(firstEpisode?.id, secondEpisode?.id)
        assertEquals(1, store.callsFor(identity))
        assertEquals(1, database.episodeDao().observeAll().first().count {
            it.sourceId == identity.sourceId && it.remoteId == identity.remoteId
        })
    }

    @Test
    fun addDownloadedTaskToLibraryCreatesMissingEpisodeRow() = runBlocking {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val store = RecordingDownloadStore(completedBytesValue = 512L).apply {
            completed.add(identity)
        }
        val taskDao = database.downloadTaskDao()
        val now = System.currentTimeMillis()
        taskDao.upsert(
            DownloadTaskEntity(
                sourceId = identity.sourceId!!,
                remoteId = identity.remoteId,
                title = sampleEpisode.title,
                podcastName = samplePodcast.title,
                description = sampleEpisode.description,
                durationMs = sampleEpisode.durationMs,
                artworkUri = null,
                audioUrl = sampleEpisode.audioUrl,
                expectedSizeBytes = 512L,
                expectedSha256 = null,
                status = DownloadTaskStatus.COMPLETED,
                bytesDownloaded = 512L,
                totalBytes = 512L,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )

        assertNull(database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId))
        assertTrue(testRepository.addDownloadedTaskToLibrary(identity))

        val row = requireNotNull(
            database.episodeDao().getBySourceAndRemoteId(identity.sourceId, identity.remoteId),
        )
        assertTrue(row.isInLibrary)
        assertEquals(identity.sourceId, row.sourceId)
        assertEquals(identity.remoteId, row.remoteId)
        val members = testRepository.libraryEpisodes.first { it.any { member -> member.id == row.id } }
        assertEquals(1, members.size)
    }

    @Test
    fun unknownLengthTransferPersistsBytesWhileDownloadIsStillActive() = runBlocking {
        val taskDao = database.downloadTaskDao()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completedUri = Uri.parse("content://test/progress-download")
        val store = object : DownloadStore {
            override fun hasLocalCopy(identity: DownloadIdentity): Boolean = false
            override fun uriForIdentity(identity: DownloadIdentity): Uri? = null
            override fun cancel(identity: DownloadIdentity) = Unit
            override fun download(
                identity: DownloadIdentity,
                url: String,
                expectedSizeBytes: Long?,
                expectedSha256: String?,
                onProgress: ((Float) -> Unit)?,
            ): Uri = error("The byte-progress API should be used")
            override fun downloadWithProgress(
                identity: DownloadIdentity,
                url: String,
                expectedSizeBytes: Long?,
                expectedSha256: String?,
                onTransferProgress: (com.auralis.app.data.download.DownloadTransferProgress) -> Unit,
            ): Uri {
                onTransferProgress(
                    com.auralis.app.data.download.DownloadTransferProgress(
                        bytesDownloaded = 256L * 1024L,
                        totalBytes = null,
                    ),
                )
                started.countDown()
                if (!release.await(5, TimeUnit.SECONDS)) throw IOException("Timed out waiting for test release")
                onTransferProgress(
                    com.auralis.app.data.download.DownloadTransferProgress(
                        bytesDownloaded = 512L * 1024L,
                        totalBytes = null,
                    ),
                )
                return completedUri
            }
            override fun completedBytes(identity: DownloadIdentity): Long = 512L * 1024L
            override fun deleteExact(identity: DownloadIdentity): Boolean = true
        }
        val testRepository = LibraryRepository(
            database.episodeDao(),
            store,
            repositoryScope,
            taskDao,
        )
        val queued = testRepository.enqueueDownload(sampleEpisode, samplePodcast)!!
        val transfer = async(Dispatchers.IO) { testRepository.downloadPersistedTask(queued) }

        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            val inFlight = kotlinx.coroutines.withTimeout(5_000L) {
                taskDao.observeAll().first { tasks ->
                    tasks.any {
                        it.sourceId == queued.sourceId &&
                            it.remoteId == queued.remoteId &&
                            it.status == DownloadTaskStatus.DOWNLOADING &&
                            it.bytesDownloaded == 256L * 1024L
                    }
                }.first { it.sourceId == queued.sourceId && it.remoteId == queued.remoteId }
            }
            assertNull(inFlight.totalBytes)
        } finally {
            release.countDown()
        }

        transfer.await()
        val completed = taskDao.getByIdentity(queued.sourceId, queued.remoteId)
        assertEquals(DownloadTaskStatus.COMPLETED, completed?.status)
        assertEquals(512L * 1024L, completed?.bytesDownloaded)
    }

    private class RecordingDownloadStore(
        val started: CountDownLatch? = null,
        val release: CountDownLatch? = null,
        failNext: Set<DownloadIdentity> = emptySet(),
        private val partialBytesValue: Long = 0L,
        private val completedBytesValue: Long = 0L,
        private val resumablePartial: Boolean = false,
    ) : DownloadStore {
        val resumeCalls = AtomicInteger()
        val completed = ConcurrentHashMap.newKeySet<DownloadIdentity>()
        val cancelled = ConcurrentHashMap.newKeySet<DownloadIdentity>()
        private val failures = ConcurrentHashMap.newKeySet<DownloadIdentity>().apply { addAll(failNext) }
        private val calls = ConcurrentHashMap<DownloadIdentity, AtomicInteger>()
        val totalCalls = AtomicInteger()
        fun callsFor(identity: DownloadIdentity): Int = calls[identity]?.get() ?: 0

        override fun hasLocalCopy(identity: DownloadIdentity): Boolean = completed.contains(identity)
        override fun uriForIdentity(identity: DownloadIdentity): Uri? =
            if (completed.contains(identity)) Uri.parse("content://test/" + identity.sourceId + "/" + identity.remoteId) else null
        override fun cancel(identity: DownloadIdentity) { cancelled.add(identity) }
        override fun partialBytes(identity: DownloadIdentity): Long = partialBytesValue
        override fun completedBytes(identity: DownloadIdentity): Long = completedBytesValue
        override fun resume(identity: DownloadIdentity) { resumeCalls.incrementAndGet() }
        override fun hasResumablePartial(
            identity: DownloadIdentity,
            url: String,
            expectedSizeBytes: Long?,
            expectedSha256: String?,
        ): Boolean = resumablePartial

        override fun download(
            identity: DownloadIdentity,
            url: String,
            expectedSizeBytes: Long?,
            expectedSha256: String?,
            onProgress: ((Float) -> Unit)?,
        ): Uri {
            totalCalls.incrementAndGet()
            calls.computeIfAbsent(identity) { AtomicInteger() }.incrementAndGet()
            onProgress?.invoke(if (identity.sourceId == "catalog:auralis") 0.25f else 0.75f)
            started?.countDown()
            if (release != null && !release.await(5, TimeUnit.SECONDS)) throw IOException("Timed out waiting for test release")
            if (cancelled.contains(identity)) throw DownloadCancelledException(identity.remoteId)
            if (failures.remove(identity)) throw IOException("Simulated source-scoped failure")
            completed.add(identity)
            onProgress?.invoke(1f)
            return uriForIdentity(identity)!!
        }
        override fun downloadWithProgress(
            identity: DownloadIdentity,
            url: String,
            expectedSizeBytes: Long?,
            expectedSha256: String?,
            onTransferProgress: (DownloadTransferProgress) -> Unit,
        ): Uri = download(
            identity = identity,
            url = url,
            expectedSizeBytes = expectedSizeBytes,
            expectedSha256 = expectedSha256,
        ) { fraction ->
            onTransferProgress(
                DownloadTransferProgress(
                    bytesDownloaded = (fraction * 100).toLong(),
                    totalBytes = 100L,
                ),
            )
        }

        override fun deleteExact(identity: DownloadIdentity): Boolean {
            completed.remove(identity)
            return true
        }
    }

    @Test
    fun sourceLessLegacyIdentityIsNotDownloadedOrAssignedToCatalogSource() = runBlocking {
        val legacy = DownloadIdentity(null, sampleEpisode.id)
        val store = RecordingDownloadStore()
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)

        val result = testRepository.downloadEpisodeOffline(legacy, sampleEpisode, samplePodcast)

        assertNull(result)
        assertEquals(0, store.totalCalls.get())
        assertTrue(testRepository.downloadErrors.value.containsKey(legacy))
        assertTrue(testRepository.downloadingIdentities.value.isEmpty())
    }




    @Test
    fun removingMembershipWaitsForDownloadAndPreservesItsFinalUri() = runBlocking {
        val store = RecordingDownloadStore(started = CountDownLatch(1), release = CountDownLatch(1))
        val testRepository = LibraryRepository(database.episodeDao(), store, repositoryScope)
        val added = testRepository.addToLibrary(sampleEpisode, samplePodcast)
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, sampleEpisode.id)
        val download = async(Dispatchers.IO) {
            testRepository.downloadEpisodeOffline(identity, sampleEpisode, samplePodcast)
        }

        assertTrue(store.started!!.await(5, TimeUnit.SECONDS))
        testRepository.deleteEpisode(added.id)
        store.release!!.countDown()
        assertNotNull(download.await())

        val retained = database.episodeDao().observeAll().first { rows ->
            rows.any { it.id == added.id && !it.isInLibrary && it.localUri != null }
        }.single { it.id == added.id }
        assertNotNull(retained.localUri)
        assertFalse(retained.isInLibrary)
        assertTrue(testRepository.isDownloaded(identity))
    }

    @Test
    fun reimportingRemovedLocalEpisodeRestoresMembershipWithoutDuplicate() = runBlocking {
        val uri = Uri.parse("content://media/audio/reimport-regression")
        val first = repository.addLocalEpisode(uri, "Original local episode")
        repository.deleteEpisode(first.id)

        database.episodeDao().observeAll().first { rows ->
            rows.any { it.id == first.id && !it.isInLibrary }
        }

        val reimported = repository.addLocalEpisode(uri, "Reimported local episode")
        assertEquals(first.id, reimported.id)
        assertTrue(reimported.isInLibrary)
        val rows = database.episodeDao().observeAll().first { it.any { row -> row.id == first.id && row.isInLibrary } }
        assertEquals(1, rows.count { it.localUri == uri.toString() })
        assertTrue(repository.libraryEpisodes.first { members -> members.any { it.id == first.id } }
            .any { it.id == first.id })
    }
}