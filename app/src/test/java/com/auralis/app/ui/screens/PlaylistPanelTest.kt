package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import com.auralis.app.data.Episode
import com.auralis.app.data.db.PlaylistEntity
import com.auralis.app.data.db.PlaylistItemEntity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class PlaylistPanelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playlistPlayAndReorderActionsExposeTheStoredOrder() {
        val playlist = PlaylistEntity("playlist-1", "رانندگی", 1L, 1L)
        val items = listOf(
            PlaylistItemEntity("playlist-1", "episode-1", null, null, "قسمت اول", "پادکست", 0),
            PlaylistItemEntity("playlist-1", "episode-2", null, null, "قسمت دوم", "پادکست", 1),
        )
        var played: List<PlaylistItemEntity>? = null
        var moved: Triple<String, String, Int>? = null
        composeRule.setContent {
            PlaylistPanel(
                playlists = listOf(playlist),
                selectedPlaylistId = playlist.id,
                selectedItems = items,
                episodes = listOf(
                    Episode(id = "episode-1", title = "قسمت اول"),
                    Episode(id = "episode-2", title = "قسمت دوم"),
                ),
                onSelectPlaylist = {},
                onCreatePlaylist = {},
                onDeletePlaylist = {},
                onRenamePlaylist = { _, _ -> },
                onPlayPlaylist = { played = it },
                onRemoveItem = { _, _ -> },
                onMoveItem = { id, episodeId, offset -> moved = Triple(id, episodeId, offset) },
            )
        }

        composeRule.onNodeWithText("پخش فهرست").performClick()
        composeRule.runOnIdle { assertEquals(items, played) }

        composeRule.onAllNodesWithText("پایین")[0].performClick()
        composeRule.runOnIdle {
            assertEquals(Triple("playlist-1", "episode-1", 1), moved)
        }
    }
}
