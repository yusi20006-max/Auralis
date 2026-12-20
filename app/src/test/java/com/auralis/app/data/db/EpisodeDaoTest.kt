package com.auralis.app.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.auralis.app.data.AudioChapter
import com.auralis.app.data.AudioChapterJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class EpisodeDaoTest {

    private lateinit var context: Context
    private lateinit var db: AuralisDatabase
    private lateinit var dao: EpisodeDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.episodeDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun entity(
        id: String,
        title: String = "title-$id",
        remoteId: String? = null,
        localUri: String? = null,
        lastPlayedAt: Long? = null,
        sourceId: String? = null,
        podcastName: String = "Auralis",
        description: String = "",
        audioUrl: String? = null,
    ) = EpisodeEntity(
        id = id,
        title = title,
        podcastName = podcastName,
        description = description,
        remoteId = remoteId,
        localUri = localUri,
        audioUrl = audioUrl,
        lastPlayedAt = lastPlayedAt,
        sourceId = sourceId,
    )

    @Test
    fun upsertThenGetByIdReturnsTheSameRow() = runBlocking {
        val e = entity("a", title = "title", localUri = "content://x/1")
        dao.upsert(e)
        assertEquals(e, dao.getById("a"))
    }

    @Test
    fun upsertWithSameIdUpdatesInsteadOfDuplicating() = runBlocking {
        dao.upsert(entity("a", title = "old"))
        dao.upsert(entity("a", title = "new"))
        val all = dao.observeAll().first()
        assertEquals(1, all.size)
        assertEquals("new", all.single().title)
    }

    @Test
    fun reimportingSameLocalUriRefreshesChaptersWithoutResettingPlaybackState() = runBlocking {
        val uri = "content://provider/book.m4b"
        val initial = entity("book", localUri = uri).copy(lastPositionMs = 42_000L)
        dao.getOrInsertLocalEpisode(initial)

        val chapters = listOf(
            AudioChapter(0L, "فصل ۱"),
            AudioChapter(180_000L, "فصل ۲"),
        )
        val reimported = dao.getOrInsertLocalEpisode(
            entity("new-id", localUri = uri).copy(
                durationMs = 360_000L,
                chaptersJson = AudioChapterJson.encode(chapters),
            ),
        )

        assertEquals("book", reimported.id)
        assertEquals(42_000L, reimported.lastPositionMs)
        assertEquals(chapters, AudioChapterJson.decode(reimported.chaptersJson))
    }

    @Test
    fun getByIdOnMissingRowIsNull() = runBlocking {
        assertNull(dao.getById("missing"))
    }

    @Test
    fun getByRemoteIdFindsCatalogEpisode() = runBlocking {
        dao.upsert(entity("a", remoteId = "remote-1"))
        dao.upsert(entity("b"))
        assertEquals("a", dao.getByRemoteId("remote-1")?.id)
        assertNull(dao.getByRemoteId("remote-404"))
    }

    @Test
    fun compositeIdentityFindsTheMatchingSourceAndRemoteId() = runBlocking {
        dao.upsert(entity("a", remoteId = "same", sourceId = "catalog:auralis"))
        dao.upsert(entity("b", remoteId = "same", sourceId = "rss:feed-1"))

        assertEquals("a", dao.getBySourceAndRemoteId("catalog:auralis", "same")?.id)
        assertEquals("b", dao.getBySourceAndRemoteId("rss:feed-1", "same")?.id)
    }

    @Test
    fun duplicateCompositeIdentityIsRejectedWithoutReplacingExistingRow() = runBlocking {
        dao.upsert(entity("original", title = "keep me", remoteId = "remote-1", sourceId = "catalog:auralis"))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                dao.upsert(entity("duplicate", title = "must not replace", remoteId = "remote-1", sourceId = "catalog:auralis"))
            }
        }

        val original = dao.getById("original")
        assertEquals("keep me", original?.title)
        assertNull(dao.getById("duplicate"))
    }

    @Test
    fun sameRemoteIdFromDifferentSourcesIsAllowed() = runBlocking {
        dao.upsert(entity("a", remoteId = "remote-1", sourceId = "catalog:auralis"))
        dao.upsert(entity("b", remoteId = "remote-1", sourceId = "rss:feed-1"))
        assertNotNull(dao.getById("a"))
        assertNotNull(dao.getById("b"))
    }

    @Test
    fun multipleLocalAndLegacyRowsWithNullIdentityRemainAllowed() = runBlocking {
        dao.upsert(entity("local-a"))
        dao.upsert(entity("local-b"))
        dao.upsert(entity("legacy-a", remoteId = "old-remote"))
        dao.upsert(entity("legacy-b", remoteId = "old-remote"))

        assertEquals(4, dao.observeAll().first().size)
    }

    @Test
    fun updatePositionStoresPositionAndTimestampOnly() = runBlocking {
        dao.upsert(entity("a", title = "keep", localUri = "content://x/1"))
        dao.updatePosition("a", positionMs = 42_000L, playedAt = 1_700_000_000_000L)

        val row = dao.getById("a")!!
        assertEquals(42_000L, row.lastPositionMs)
        assertEquals(1_700_000_000_000L, row.lastPlayedAt)
        assertEquals("keep", row.title)
        assertEquals("content://x/1", row.localUri)
    }

    @Test
    fun automaticCompletionUsesNinetyPercentAndManualChoiceWins() = runBlocking {
        dao.upsert(entity("auto", localUri = "content://local/auto").copy(durationMs = 100_000L))
        dao.updatePosition("auto", positionMs = 89_999L, playedAt = 10L)
        assertNull(dao.getById("auto")?.lastCompletedAt)
        dao.updatePosition("auto", positionMs = 90_000L, playedAt = 20L)
        assertEquals(20L, dao.getById("auto")?.lastCompletedAt)

        dao.upsert(entity("manual", localUri = "content://local/manual").copy(durationMs = 100_000L))
        dao.setManualPlayedOverride("manual", false)
        dao.updatePosition("manual", positionMs = 100_000L, playedAt = 30L)
        dao.updateLastCompletedAt("manual", 40L)
        val manual = dao.getById("manual")!!
        assertEquals(false, manual.manualPlayedOverride)
        assertNull(manual.lastCompletedAt)
        assertEquals("content://local/manual", manual.localUri)
    }

    @Test
    fun manualPlayedStateSurvivesRestartAndDoesNotChangeLibraryOrDownloadData() = runBlocking {
        val name = "played-state-restart.db"
        context.deleteDatabase(name)
        try {
            val first = Room.databaseBuilder(context, AuralisDatabase::class.java, name)
                .allowMainThreadQueries().build()
            first.episodeDao().upsert(
                entity("played", localUri = "content://local/played")
                    .copy(isInLibrary = false, lastPositionMs = 12_000L),
            )
            first.episodeDao().setManualPlayedOverride("played", true)
            first.close()

            val second = Room.databaseBuilder(context, AuralisDatabase::class.java, name)
                .allowMainThreadQueries().build()
            try {
                val restored = second.episodeDao().getById("played")!!
                assertEquals(true, restored.manualPlayedOverride)
                assertEquals(false, restored.isInLibrary)
                assertEquals("content://local/played", restored.localUri)
                assertEquals(12_000L, restored.lastPositionMs)
            } finally {
                second.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun updatePositionOnMissingRowDoesNotThrowOrCreateARow() = runBlocking {
        dao.updatePosition("ghost", positionMs = 1L, playedAt = 2L)
        assertNull(dao.getById("ghost"))
        assertEquals(0, dao.observeAll().first().size)
    }

    @Test
    fun completionTimestampAndAutoDeleteExclusionArePersistedIndependently() = runBlocking {
        dao.upsert(entity("managed", localUri = "content://private/download"))
        dao.updateLastCompletedAt("managed", 1_700_000_000_000L)
        dao.updateAutoDeleteExcluded("managed", true)

        val row = dao.getById("managed")!!
        assertEquals(1_700_000_000_000L, row.lastCompletedAt)
        assertEquals(true, row.autoDeleteExcluded)
        assertEquals("content://private/download", row.localUri)

        dao.updateLastCompletedAt("managed", null)
        assertNull(dao.getById("managed")?.lastCompletedAt)
    }

    @Test
    fun updateLocalUriSetsAndClearsTheSource() = runBlocking {
        dao.upsert(entity("a"))
        dao.updateLocalUri("a", "content://x/9")
        assertEquals("content://x/9", dao.getById("a")?.localUri)
        dao.updateLocalUri("a", null)
        val row = dao.getById("a")
        assertNotNull(row)
        assertNull(row?.localUri)
    }

    @Test
    fun deleteRemovesOnlyTheTargetRow() = runBlocking {
        dao.upsert(entity("a"))
        dao.upsert(entity("b"))
        dao.delete("a")
        assertNull(dao.getById("a"))
        assertNotNull(dao.getById("b"))
    }

    @Test
    fun deleteOnMissingRowDoesNotThrow() = runBlocking {
        dao.delete("ghost")
        assertEquals(0, dao.observeAll().first().size)
    }

    @Test
    fun observeAllOrdersRecentlyPlayedFirstThenUnplayedByTitle() = runBlocking {
        dao.upsert(entity("a", title = "x", lastPlayedAt = 100L))
        dao.upsert(entity("b", title = "x", lastPlayedAt = 300L))
        dao.upsert(entity("c", title = "B"))
        dao.upsert(entity("d", title = "A"))
        assertEquals(listOf("b", "a", "d", "c"), dao.observeAll().first().map { it.id })
    }

    @Test
    fun getLibraryEpisodesIncludesOnlyPlayableExplicitLibraryMembersInRecentOrder() = runBlocking {
        dao.upsert(
            entity("library-old", lastPlayedAt = 100L, audioUrl = "https://cdn.example.test/old.mp3")
                .copy(isInLibrary = true),
        )
        dao.upsert(
            entity("library-new", lastPlayedAt = 300L, audioUrl = "https://cdn.example.test/new.mp3")
                .copy(isInLibrary = true),
        )
        dao.upsert(entity("download-only", localUri = "content://downloads/file").copy(isInLibrary = false))
        dao.upsert(
            entity("not-played", audioUrl = "https://cdn.example.test/not-played.mp3")
                .copy(isInLibrary = true),
        )
        dao.upsert(entity("unplayable-library", lastPlayedAt = 500L).copy(isInLibrary = true))
        dao.upsert(
            entity("removed-stream", lastPlayedAt = 400L, audioUrl = "https://cdn.example.test/removed.mp3")
                .copy(isInLibrary = false),
        )

        assertEquals(
            listOf("library-new", "library-old", "not-played"),
            dao.getLibraryEpisodes().map { it.id },
        )
    }

    @Test
    fun continueListeningIncludesUnfinishedPlayableHistoryRegardlessOfLibraryMembership() = runBlocking {
        dao.upsert(entity("library", lastPlayedAt = 100L, localUri = "content://local/library").copy(lastPositionMs = 20_000L, durationMs = 100_000L))
        dao.upsert(entity("download-only", lastPlayedAt = 300L, localUri = "content://local/download").copy(isInLibrary = false, lastPositionMs = 40_000L, durationMs = 100_000L))
        dao.upsert(entity("removed-stream", lastPlayedAt = 200L, audioUrl = "https://cdn.example.test/removed.mp3").copy(isInLibrary = false, lastPositionMs = 10_000L, durationMs = 100_000L))
        dao.upsert(entity("completed", lastPlayedAt = 500L, localUri = "content://local/completed").copy(lastPositionMs = 90_000L, lastCompletedAt = 1_700_000_000_000L))
        dao.upsert(entity("never-started", lastPlayedAt = null, localUri = "content://local/new").copy(lastPositionMs = 0L))
        dao.upsert(entity("unplayable", lastPlayedAt = 400L).copy(lastPositionMs = 30_000L))

        assertEquals(listOf("download-only", "removed-stream", "library"), dao.observeContinueListening().first().map { it.id })
    }

    @Test
    fun continueListeningExcludesZeroPositionAndHonorsLimit() = runBlocking {
        dao.upsert(entity("zero", lastPlayedAt = 300L, localUri = "content://local/zero"))
        dao.upsert(entity("older", lastPlayedAt = 100L, localUri = "content://local/older").copy(lastPositionMs = 1L))
        dao.upsert(entity("newer", lastPlayedAt = 200L, localUri = "content://local/newer").copy(lastPositionMs = 1L))

        assertEquals(listOf("newer"), dao.observeContinueListening(limit = 1).first().map { it.id })
    }
    @Test
    fun getDownloadedEpisodesRequiresFinalLocalUriAndKeepsDownloadOnlyRows() = runBlocking {
        dao.upsert(entity("downloaded", localUri = "content://com.auralis.app.fileprovider/auralis_private/a"))
        dao.upsert(entity("stream-only", localUri = null))
        dao.upsert(entity("incomplete", localUri = null).copy(isInLibrary = false))

        assertEquals(listOf("downloaded"), dao.getDownloadedEpisodes().map { it.id })
    }

    @Test
    fun getRecentlyPlayedIncludesOnlyPlayableVisibleRowsAndOrdersNewestFirstWithinLimit() = runBlocking {
        dao.upsert(entity("old", lastPlayedAt = 100L, audioUrl = "https://cdn.example.test/old.mp3"))
        dao.upsert(entity("newest", lastPlayedAt = 300L, audioUrl = "https://cdn.example.test/newest.mp3"))
        dao.upsert(entity("middle", lastPlayedAt = 200L, audioUrl = "https://cdn.example.test/middle.mp3"))
        dao.upsert(entity("never-played", lastPlayedAt = null))
        dao.upsert(entity("unplayable-recent", lastPlayedAt = 500L))
        dao.upsert(
            entity("removed-stream", lastPlayedAt = 400L, audioUrl = "https://cdn.example.test/removed.mp3")
                .copy(isInLibrary = false),
        )

        assertEquals(
            listOf("newest", "middle"),
            dao.getRecentlyPlayed(limit = 2).map { it.id },
        )
    }

    @Test
    fun playbackResumptionSkipsNewerUnplayableRecentEpisodes() = runBlocking {
        dao.upsert(entity("older-playable", lastPlayedAt = 100L, localUri = "content://local/older"))
        dao.upsert(entity("newest-unplayable", lastPlayedAt = 300L))
        dao.upsert(entity("middle-playable", lastPlayedAt = 200L, audioUrl = "https://cdn.example.test/middle.mp3"))

        assertEquals("middle-playable", dao.getMostRecentlyPlayedPlayable()?.id)
    }

    @Test
    fun playbackResumptionFallsBackToPlayableLibraryEpisodeOnly() = runBlocking {
        dao.upsert(entity("not-in-library", title = "A", localUri = "content://local/a").copy(isInLibrary = false))
        dao.upsert(entity("unplayable-library", title = "B").copy(isInLibrary = true))
        dao.upsert(entity("playable-library", title = "C", audioUrl = "https://cdn.example.test/c.mp3").copy(isInLibrary = true))

        assertEquals("playable-library", dao.getFirstPlayableLibraryEpisode()?.id)
    }

    @Test
    fun playbackResumptionSkipsRemovedStreamOnlyRowsButKeepsDownloadedCopies() = runBlocking {
        dao.upsert(
            entity("removed-stream", lastPlayedAt = 300L, audioUrl = "https://cdn.example.test/new.mp3")
                .copy(isInLibrary = false),
        )
        dao.upsert(
            entity("downloaded-removed", lastPlayedAt = 200L, localUri = "content://local/download")
                .copy(isInLibrary = false),
        )

        assertEquals("downloaded-removed", dao.getMostRecentlyPlayedPlayable()?.id)
    }

    @Test
    fun voiceSearchHidesRemovedStreamOnlyRowsButKeepsDownloadsAndMembers() = runBlocking {
        dao.upsert(entity("library-stream", title = "History library", audioUrl = "https://cdn.example.test/a.mp3"))
        dao.upsert(
            entity("downloaded-removed", title = "History downloaded", localUri = "content://local/b")
                .copy(isInLibrary = false),
        )
        dao.upsert(
            entity("removed-stream", title = "History removed", audioUrl = "https://cdn.example.test/c.mp3")
                .copy(isInLibrary = false),
        )

        assertEquals(
            setOf("library-stream", "downloaded-removed"),
            dao.searchForPlayback("History").map { it.id }.toSet(),
        )
    }

    @Test
    fun recentAndDownloadQueriesKeepRemovedMembershipHistory() = runBlocking {
        dao.upsert(
            entity("removed-download", lastPlayedAt = 100L, localUri = "content://local/download")
                .copy(isInLibrary = false),
        )

        assertEquals(listOf("removed-download"), dao.getRecentlyPlayed().map { it.id })
        assertEquals(listOf("removed-download"), dao.getDownloadedEpisodes().map { it.id })
        assertEquals(emptyList<EpisodeEntity>(), dao.getLibraryEpisodes())
    }

    @Test
    fun voiceSearchPrefersExactAndPrefixTitleMatches() = runBlocking {
        dao.upsert(entity("contains", title = "The AI Future", localUri = "content://local/contains"))
        dao.upsert(entity("prefix", title = "AI for Everyone", audioUrl = "https://cdn.example.test/prefix.mp3"))
        dao.upsert(entity("exact", title = "AI", localUri = "content://local/exact"))

        val results = dao.searchForPlayback("ai")
        assertEquals(listOf("exact", "prefix", "contains"), results.map { it.id })
    }

    @Test
    fun voiceSearchMatchesPodcastNameAndExcludesUnplayableRows() = runBlocking {
        dao.upsert(
            entity(
                "podcast-match",
                title = "Episode 12",
                podcastName = "Auralis Technology",
                localUri = "content://local/episode-12",
            ),
        )
        dao.upsert(entity("unplayable", title = "Technology trends", podcastName = "Other"))

        assertEquals(listOf("podcast-match"), dao.searchForPlayback("technology").map { it.id })
    }

    @Test
    fun voiceSearchHonorsLimitAndReturnsNoRowsForUnknownQuery() = runBlocking {
        dao.upsert(entity("one", title = "History One", localUri = "content://local/1"))
        dao.upsert(entity("two", title = "History Two", localUri = "content://local/2"))

        assertEquals(listOf("one"), dao.searchForPlayback("History", limit = 1).map { it.id })
        assertEquals(emptyList<EpisodeEntity>(), dao.searchForPlayback("missing"))
    }

    @Test
    fun libraryAndPositionSurviveClosingAndReopeningTheDatabaseFile() = runBlocking {
        val name = "restart-test.db"
        context.deleteDatabase(name)
        try {
            val first = Room.databaseBuilder(context, AuralisDatabase::class.java, name)
                .allowMainThreadQueries()
                .build()
            first.episodeDao().upsert(entity("a", title = "persisted", localUri = "content://x/1"))
            first.episodeDao().updatePosition("a", positionMs = 77_000L, playedAt = 1_700_000_000_000L)
            first.close()

            val second = Room.databaseBuilder(context, AuralisDatabase::class.java, name)
                .allowMainThreadQueries()
                .build()
            try {
                val restored = second.episodeDao().getById("a")
                assertNotNull(restored)
                assertEquals("persisted", restored?.title)
                assertEquals("content://x/1", restored?.localUri)
                assertEquals(77_000L, restored?.lastPositionMs)
                assertEquals(1_700_000_000_000L, restored?.lastPlayedAt)
                assertEquals(1, second.episodeDao().observeAll().first().size)
            } finally {
                second.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
    @Test
    fun globalSearchNormalizesPersianAndExcludesRssAndDeletedRemoteRows() = runBlocking {
        dao.upsert(
            entity(
                "catalog-halfspace",
                title = "می‌خواهم کتاب",
                remoteId = "catalog-1",
                sourceId = "catalog:auralis",
                audioUrl = "https://example.test/catalog.mp3",
            ),
        )
        dao.upsert(
            entity(
                "rss-item",
                title = "می‌خواهم کتاب",
                remoteId = "rss-1",
                sourceId = "rss:feed-1",
                audioUrl = "https://example.test/rss.mp3",
            ),
        )
        dao.upsert(
            entity(
                "removed-item",
                title = "می‌خواهم کتاب",
                remoteId = "removed-1",
                sourceId = "catalog:auralis",
                audioUrl = "https://example.test/removed.mp3",
            ).copy(isInLibrary = false),
        )
        dao.upsert(
            entity(
                "downloaded-item",
                title = "می‌خواهم کتاب",
                remoteId = "downloaded-1",
                sourceId = "catalog:auralis",
                localUri = "content://downloads/kept.mp3",
            ).copy(isInLibrary = false),
        )

        val results = dao.searchForGlobalSearch("می خواهم")

        assertEquals(setOf("catalog-halfspace", "downloaded-item"), results.map { it.id }.toSet())
    }

}
