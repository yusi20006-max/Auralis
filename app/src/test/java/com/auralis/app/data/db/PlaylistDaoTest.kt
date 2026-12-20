package com.auralis.app.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PlaylistDaoTest {
    private lateinit var context: Context
    private lateinit var db: AuralisDatabase
    private lateinit var playlists: PlaylistDao
    private lateinit var episodes: EpisodeDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AuralisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        playlists = db.playlistDao()
        episodes = db.episodeDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun episode(id: String) = EpisodeEntity(
        id = id,
        title = "Episode $id",
        podcastName = "Auralis",
        localUri = "content://media/$id",
    )

    @Test
    fun favoriteIsIndependentFromLibraryMembershipAndPersists() = runBlocking {
        episodes.upsert(episode("one").copy(isInLibrary = false))
        episodes.setFavorite("one", true)
        val stored = episodes.getById("one")!!
        assertTrue(stored.isFavorite)
        assertFalse(stored.isInLibrary)
        episodes.setFavorite("one", false)
        assertFalse(episodes.getById("one")!!.isFavorite)
    }

    @Test
    fun playlistItemsKeepOrderAndDuplicateAddsAreIgnored() = runBlocking {
        val now = 100L
        playlists.insertPlaylist(PlaylistEntity("p1", "Driving", now, now))
        episodes.upsert(episode("one"))
        episodes.upsert(episode("two"))
        assertTrue(playlists.addEpisode("p1", episodes.getById("one")!!, now + 1))
        assertTrue(playlists.addEpisode("p1", episodes.getById("two")!!, now + 2))
        assertFalse(playlists.addEpisode("p1", episodes.getById("one")!!, now + 3))
        assertEquals(listOf("one", "two"), playlists.getItems("p1").map { it.episodeId })
    }

    @Test
    fun deletingPlaylistCascadesOnlyItsItemsAndNeverDeletesMediaRows() = runBlocking {
        playlists.insertPlaylist(PlaylistEntity("p1", "Keep", 1L, 1L))
        episodes.upsert(episode("one"))
        playlists.addEpisode("p1", episodes.getById("one")!!, 2L)
        playlists.deletePlaylist("p1")
        assertTrue(playlists.observePlaylists().first().isEmpty())
        assertTrue(playlists.getItems("p1").isEmpty())
        assertEquals("one", episodes.getById("one")?.id)
    }

    @Test
    fun playlistItemSnapshotSurvivesEpisodeRowRemoval() = runBlocking {
        playlists.insertPlaylist(PlaylistEntity("p1", "Archive", 1L, 1L))
        episodes.upsert(episode("one"))
        playlists.addEpisode("p1", episodes.getById("one")!!, 2L)
        episodes.delete("one")
        val item = playlists.getItems("p1").single()
        assertEquals("Episode one", item.titleSnapshot)
        assertEquals("one", item.episodeId)
    }

    @Test
    fun moveEpisodeRewritesPositionsInStableOrder() = runBlocking {
        playlists.insertPlaylist(PlaylistEntity("p1", "Order", 1L, 1L))
        listOf("one", "two", "three").forEachIndexed { index, id ->
            episodes.upsert(episode(id))
            playlists.addEpisode("p1", episodes.getById(id)!!, index.toLong() + 2L)
        }
        val items = playlists.getItems("p1")
        val moved = items.toMutableList().apply { add(0, removeAt(2)) }
        moved.forEachIndexed { index, item ->
            playlists.updatePosition("p1", item.episodeId, index)
        }
        assertEquals(listOf("three", "one", "two"), playlists.getItems("p1").map { it.episodeId })
    }
}
