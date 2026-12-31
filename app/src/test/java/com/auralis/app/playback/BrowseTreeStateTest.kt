package com.auralis.app.playback

import com.auralis.app.data.db.EpisodeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BrowseTreeStateTest {

    private fun episode(
        id: String,
        isInLibrary: Boolean = true,
        localUri: String? = null,
        audioUrl: String? = "https://example.com/$id.mp3",
        lastPlayedAt: Long? = null,
    ) = EpisodeEntity(
        id = id,
        title = "Episode $id",
        localUri = localUri,
        audioUrl = audioUrl,
        isInLibrary = isInLibrary,
        lastPlayedAt = lastPlayedAt,
    )

    @Test
    fun `counts follow browse folder rules`() {
        val state = BrowseTreeState.from(
            listOf(
                episode("a", lastPlayedAt = 10L),
                episode("b", isInLibrary = false, localUri = "file:///b.mp3", lastPlayedAt = 20L),
                episode("c", isInLibrary = false, lastPlayedAt = 30L),
                episode("d", audioUrl = null),
            ),
        )
        assertEquals(1, state.libraryCount)
        assertEquals(1, state.downloadsCount)
        assertEquals(2, state.recentCount)
    }

    @Test
    fun `signature changes when visible content changes`() {
        val before = BrowseTreeState.from(listOf(episode("a")))
        val after = BrowseTreeState.from(listOf(episode("a"), episode("b")))
        assertNotEquals(before.signature, after.signature)
    }

    @Test
    fun `signature stable for identical content`() {
        val episodes = listOf(episode("a", lastPlayedAt = 5L))
        assertEquals(
            BrowseTreeState.from(episodes).signature,
            BrowseTreeState.from(episodes).signature,
        )
    }
}
