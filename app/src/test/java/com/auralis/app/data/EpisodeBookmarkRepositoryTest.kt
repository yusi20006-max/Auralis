package com.auralis.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.data.db.AuralisDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class EpisodeBookmarkRepositoryTest {
    private lateinit var db: AuralisDatabase
    private lateinit var repository: EpisodeBookmarkRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = EpisodeBookmarkRepository(db.episodeBookmarkDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private val episode = Episode(
        id = "episode-1",
        title = "Episode title",
        podcastName = "Auralis",
        durationMs = 180_000L,
    )

    @Test
    fun savesBookmarksInTimestampOrderAndAllowsOptionalTitles() = runBlocking {
        assertTrue(repository.addBookmark(episode, 90_000L, 180_000L, "پایان بحث"))
        assertTrue(repository.addBookmark(episode, 12_000L, 180_000L, null))

        val bookmarks = repository.observeForEpisode(episode.id).first()
        assertEquals(listOf(12_000L, 90_000L), bookmarks.map { it.positionMs })
        assertEquals(null, bookmarks.first().title)
        assertEquals("Episode title", bookmarks.first().episodeTitleSnapshot)
    }

    @Test
    fun rejectsUnknownDurationAndPositionsOutsideEpisode() = runBlocking {
        assertFalse(repository.addBookmark(episode, 0L, 0L, "unknown"))
        assertFalse(repository.addBookmark(episode, -1L, 180_000L, "negative"))
        assertFalse(repository.addBookmark(episode, 180_000L, 180_000L, "at end"))
        assertFalse(repository.addBookmark(episode, 180_001L, 180_000L, "past end"))
        assertTrue(repository.observeForEpisode(episode.id).first().isEmpty())
    }

    @Test
    fun titleCanBeEditedAndBookmarkCanBeDeletedWithoutDeletingEpisode() = runBlocking {
        db.episodeDao().upsert(
            com.auralis.app.data.db.EpisodeEntity(
                id = episode.id,
                title = episode.title,
                podcastName = episode.podcastName,
                localUri = "content://media/episode-1",
            ),
        )
        assertTrue(repository.addBookmark(episode, 45_000L, 180_000L, ""))
        val bookmark = repository.observeForEpisode(episode.id).first().single()
        assertEquals(null, bookmark.title)

        repository.rename(bookmark.id, "  نکته کلیدی  ")
        assertEquals("نکته کلیدی", repository.observeForEpisode(episode.id).first().single().title)

        repository.delete(bookmark.id)
        assertTrue(repository.observeForEpisode(episode.id).first().isEmpty())
        assertNotNull(db.episodeDao().getById(episode.id))
    }

    @Test
    fun bookmarkSnapshotSurvivesEpisodeRowDeletion() = runBlocking {
        val episodeDao = db.episodeDao()
        episodeDao.upsert(
            com.auralis.app.data.db.EpisodeEntity(
                id = episode.id,
                title = episode.title,
                podcastName = episode.podcastName,
                localUri = "content://media/episode-1",
            ),
        )
        assertTrue(repository.addBookmark(episode, 30_000L, 180_000L, ""))
        episodeDao.delete(episode.id)

        val bookmark = repository.observeForEpisode(episode.id).first().single()
        assertEquals("Episode title", bookmark.episodeTitleSnapshot)
        assertEquals(30_000L, bookmark.positionMs)
    }
}
