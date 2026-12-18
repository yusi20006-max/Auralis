package com.auralis.app.data

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContinueListeningPolicyTest {

    private fun episode(
        id: String,
        playedAt: Long?,
        position: Long,
        duration: Long = 100_000L,
        completedAt: Long? = null,
        local: Boolean = true,
    ) = Episode(
        id = id,
        title = id,
        durationMs = duration,
        localUri = if (local) Uri.parse("content://episodes/$id") else null,
        audioUrl = if (local) null else "https://example.test/$id.mp3",
        lastPositionMs = position,
        lastPlayedAt = playedAt,
        lastCompletedAt = completedAt,
    )

    @Test
    fun returnsOnlyPlayableUnfinishedEpisodesInMostRecentOrder() {
        val selected = ContinueListeningPolicy.select(
            listOf(
                episode("older", playedAt = 10L, position = 20_000L),
                episode("newer", playedAt = 30L, position = 40_000L, local = false),
                episode("completed", playedAt = 50L, position = 80_000L, completedAt = 60L),
                episode("at-end", playedAt = 40L, position = 100_000L),
                episode("no-position", playedAt = 70L, position = 0L),
                episode("not-playable", playedAt = 80L, position = 10_000L, local = false)
                    .copy(audioUrl = null),
            ),
        )

        assertEquals(listOf("newer", "older"), selected.map { it.id })
    }

    @Test
    fun keepsUnknownDurationAndEpisodesOutsideLibrary() {
        val episode = episode(
            "download-only",
            playedAt = 100L,
            position = 12_000L,
            duration = 0L,
        ).copy(isInLibrary = false)

        assertEquals(listOf(episode), ContinueListeningPolicy.select(listOf(episode)))
    }

    @Test
    fun appliesLimitAndHandlesEmptyOrInvalidLimit() {
        val episodes = (1L..3L).map { index ->
            episode("episode-$index", playedAt = index, position = 1_000L)
        }

        assertEquals(listOf("episode-3", "episode-2"), ContinueListeningPolicy.select(episodes, 2).map { it.id })
        assertEquals(emptyList<Episode>(), ContinueListeningPolicy.select(episodes, 0))
        assertEquals(emptyList<Episode>(), ContinueListeningPolicy.select(emptyList()))
    }
}
