package com.auralis.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.PlaybackPreferences
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.db.FeedSubscriptionEntity
import com.auralis.app.data.download.DownloadPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryBackupRepositoryTest {
    private lateinit var context: Context
    private lateinit var database: AuralisDatabase
    private lateinit var repository: LibraryBackupRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        context.getSharedPreferences("auralis_playback", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("auralis_download_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        repository = LibraryBackupRepository(
            context,
            database,
            PlaybackPreferences(context),
            DownloadPreferences(context),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun episode(
        id: String,
        title: String = "Episode $id",
        sourceId: String? = "rss:feed-1",
        remoteId: String? = "remote-$id",
        localUri: String? = null,
        position: Long = 0L,
    ) = EpisodeEntity(
        id = id,
        title = title,
        podcastName = "Podcast",
        description = "Description",
        durationMs = 120_000L,
        artworkUri = "content://artwork/$id",
        localUri = localUri,
        remoteId = remoteId,
        audioUrl = "http://example.test/$id.mp3",
        isAiGenerated = false,
        lastPositionMs = position,
        lastPlayedAt = 1_700_000_000_000L,
        sourceId = sourceId,
        isInLibrary = true,
    )

    private fun feed(
        id: String,
        url: String = "https://example.test/feed.xml",
        etag: String? = "cached-etag",
    ) = FeedSubscriptionEntity(
        id = id,
        url = url,
        title = "Feed $id",
        description = "Feed description",
        artworkUrl = "https://example.test/art.jpg",
        etag = etag,
        lastModified = "cached-date",
        lastFetchedAt = 1_700_000_000_000L,
        lastError = "stale error",
        createdAt = 1_700_000_000_000L,
    )

    private fun document(
        episodes: List<BackupEpisode>,
        feeds: List<BackupFeedSubscription> = emptyList(),
    ) = LibraryBackupDocument(
        exportedAtEpochMs = 1_800_000_000_000L,
        episodes = episodes,
        subscriptions = feeds,
        playbackSpeed = 1.5f,
        downloadPreferences = BackupDownloadPreferences(
            maxConcurrentDownloads = 2,
            wifiOnly = true,
            autoResume = false,
            minimumFreeSpaceBytes = 256L * 1024L * 1024L,
        ),
    )

    private fun portableEpisode(id: String, remoteId: String = "remote-$id") = BackupEpisode(
        id = id,
        title = "Restored $id",
        podcastName = "Restored podcast",
        description = "Restored description",
        durationMs = 120_000L,
        artworkUri = "https://example.test/art.jpg",
        remoteId = remoteId,
        audioUrl = "https://example.test/audio.mp3",
        isAiGenerated = false,
        lastPositionMs = 75_000L,
        lastPlayedAt = 1_800_000_000_000L,
        sourceId = "rss:feed-1",
        isInLibrary = true,
        chaptersJson = null,
    )

    @Test
    fun createDocumentExcludesDeviceUrisAndNonHttpsMediaReferences() = runBlocking {
        database.episodeDao().upsert(
            episode("local", localUri = "content://private/audio.m4b", position = 45_000L),
        )
        val snapshot = repository.createDocument()
        val exported = snapshot.episodes.single()

        assertEquals(45_000L, exported.lastPositionMs)
        assertNull(exported.artworkUri)
        assertNull(exported.audioUrl)
    }

    @Test
    fun previewCountsIdentityMatchesAndNewRecords() = runBlocking {
        database.episodeDao().upsert(episode("current", remoteId = "shared"))
        database.feedSubscriptionDao().insert(feed("current-feed"))

        val incoming = document(
            episodes = listOf(portableEpisode("other-id", remoteId = "shared"), portableEpisode("new")),
            feeds = listOf(
                BackupFeedSubscription("different-id", "https://example.test/feed.xml", "Feed", "", null, 1L),
                BackupFeedSubscription("new-feed", "https://example.test/new.xml", "New", "", null, 1L),
            ),
        )
        val preview = repository.preview(incoming)

        assertEquals(2, preview.incomingEpisodes)
        assertEquals(1, preview.matchingEpisodes)
        assertEquals(1, preview.newEpisodes)
        assertEquals(1, preview.matchingSubscriptions)
        assertEquals(1, preview.newSubscriptions)
    }

    @Test
    fun mergePreservesExistingLocalUriAndUsesStableSourceIdentity() = runBlocking {
        database.episodeDao().upsert(
            episode("current-id", title = "Old title", remoteId = "shared", localUri = "content://private/download.mp3", position = 2_000L),
        )
        database.feedSubscriptionDao().insert(feed("current-feed"))

        val incoming = document(
            episodes = listOf(portableEpisode("backup-id", remoteId = "shared")),
            feeds = listOf(
                BackupFeedSubscription("backup-feed", "https://example.test/feed.xml", "Updated feed", "Updated", null, 2L),
            ),
        )
        repository.restore(incoming, BackupRestoreMode.MERGE)

        val restored = database.episodeDao().getById("current-id")!!
        assertEquals("Restored backup-id", restored.title)
        assertEquals("content://private/download.mp3", restored.localUri)
        assertEquals(75_000L, restored.lastPositionMs)
        assertNull(database.episodeDao().getById("backup-id"))

        val restoredFeed = database.feedSubscriptionDao().getById("current-feed")!!
        assertEquals("Updated feed", restoredFeed.title)
        assertNull(restoredFeed.etag)
        assertNull(restoredFeed.lastModified)
        assertNull(restoredFeed.lastFetchedAt)
    }

    @Test
    fun replaceRemovesUnlistedRowsAndOnlyRetainsExactIdLocalUri() = runBlocking {
        database.episodeDao().upsert(episode("same-id", localUri = "content://private/same.mp3"))
        database.episodeDao().upsert(episode("remove-me", localUri = "content://private/remove.mp3"))
        database.feedSubscriptionDao().insert(feed("old-feed"))

        val incoming = document(
            episodes = listOf(portableEpisode("same-id"), portableEpisode("new-id")),
            feeds = listOf(
                BackupFeedSubscription("new-feed", "https://example.test/new.xml", "New feed", "", null, 2L),
            ),
        )
        repository.restore(incoming, BackupRestoreMode.REPLACE)

        assertEquals(2, database.episodeDao().getAllForBackup().size)
        assertNull(database.episodeDao().getById("remove-me"))
        assertEquals("content://private/same.mp3", database.episodeDao().getById("same-id")?.localUri)
        assertNull(database.episodeDao().getById("new-id")?.localUri)
        assertEquals(listOf("new-feed"), database.feedSubscriptionDao().getAllForBackup().map { it.id })
    }
}
