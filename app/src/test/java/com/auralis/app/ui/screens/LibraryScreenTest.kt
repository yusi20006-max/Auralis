package com.auralis.app.ui.screens

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.Episode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class LibraryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun episodeCanBeMarkedPlayedAndUnplayedWithoutRemovingIt() {
        val episodes = mutableStateOf(
            listOf(Episode(id = "episode-1", title = "Test episode", localUri = Uri.parse("content://test/1"))),
        )
        composeRule.setContent {
            LibraryScreen(
                episodes = episodes.value,
                onEpisodeClick = {},
                onEpisodeDelete = {},
                onImportClick = {},
                onSetPlayed = { episode, played ->
                    episodes.value = episodes.value.map {
                        if (it.id == episode.id) it.copy(manualPlayedOverride = played) else it
                    }
                },
            )
        }

        composeRule.onNodeWithText("Auralis").performClick()
        composeRule.onNodeWithContentDescription("علامت‌گذاری Test episode به‌عنوان شنیده‌شده")
            .performScrollTo().assertExists().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("شنیده‌شده").assertExists()
        composeRule.runOnIdle {
            assertEquals(1, episodes.value.size)
            assertEquals(true, episodes.value.single().isPlayed)
        }

        composeRule.onNodeWithContentDescription("علامت‌گذاری Test episode به‌عنوان شنیده‌نشده")
            .performScrollTo().assertExists().performClick()
        composeRule.runOnIdle {
            assertEquals(1, episodes.value.size)
            assertEquals(false, episodes.value.single().isPlayed)
        }
    }
    @Test
    fun favoriteTogglePersistsInTheRenderedLibraryState() {
        val episodes = mutableStateOf(
            listOf(Episode(id = "favorite-1", title = "Favorite test", localUri = Uri.parse("content://test/favorite"))),
        )
        composeRule.setContent {
            LibraryScreen(
                episodes = episodes.value,
                onEpisodeClick = {},
                onEpisodeDelete = {},
                onImportClick = {},
                onToggleFavorite = { episode, favorite ->
                    episodes.value = episodes.value.map {
                        if (it.id == episode.id) it.copy(isFavorite = favorite) else it
                    }
                },
            )
        }
        composeRule.onNodeWithText("Auralis").performClick()
        composeRule.onNodeWithContentDescription("افزودن به علاقه‌مندی‌ها: Favorite test")
            .performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(true, episodes.value.single().isFavorite)
        }
        composeRule.onNodeWithContentDescription("افزودن به علاقه‌مندی‌ها: Favorite test").assertDoesNotExist()
    }

    @Test
    fun libraryStartsWithPodcastGroupsAndShowsFullEpisodeTitleAfterSelection() {
        val fullTitle = "عنوان کامل اپیزود که نباید کوتاه شود"
        val episodes = listOf(
            Episode(
                id = "grouped-episode",
                title = fullTitle,
                podcastName = "فارنهایت",
                localUri = Uri.parse("content://test/grouped"),
                isAiGenerated = true,
            ),
        )
        composeRule.setContent {
            LibraryScreen(
                episodes = episodes,
                onEpisodeClick = {},
                onEpisodeDelete = {},
                onImportClick = {},
            )
        }

        composeRule.onNodeWithText("فارنهایت").assertExists().performClick()
        composeRule.onNodeWithText(fullTitle).assertExists()
        composeRule.onAllNodesWithText("فارنهایت").assertCountEquals(2)
        composeRule.onNodeWithText("AI").assertDoesNotExist()
    }

    @Test
    fun podcastNamesDifferingOnlyByCaseKeepTheirEpisodes() {
        val episodes = listOf(
            Episode(id = "upper", title = "Uppercase episode", podcastName = "CaseProbeX", localUri = Uri.parse("content://test/upper")),
            Episode(id = "lower", title = "Lowercase episode", podcastName = "caseprobex", localUri = Uri.parse("content://test/lower")),
        )
        composeRule.setContent {
            LibraryScreen(
                episodes = episodes,
                onEpisodeClick = {},
                onEpisodeDelete = {},
                onImportClick = {},
            )
        }

        composeRule.onNodeWithText("CaseProbeX").assertExists().performClick()
        composeRule.onNodeWithText("Uppercase episode").assertExists()
        composeRule.onNodeWithText("‹ بازگشت به پادکست‌ها").performClick()
        composeRule.onNodeWithText("caseprobex").assertExists().performClick()
        composeRule.onNodeWithText("Lowercase episode").assertExists()
    }
}
