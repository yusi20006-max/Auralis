package com.auralis.app.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.auralis.app.ui.components.FeatureTourHost
import com.auralis.app.ui.components.FeatureTourPreferences
import com.auralis.app.ui.components.FeatureTourStep
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogHttpClient
import com.auralis.app.data.catalog.CatalogRepository
import com.auralis.app.data.catalog.CatalogLoadState
import com.auralis.app.data.catalog.CatalogTestFixtures
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class ExploreScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exploreNavigatesCategoriesCollectionsAndEpisodesFromExplicitFixture() {
        val repository = CatalogTestFixtures.loadedRepository()

        composeRule.setContent {
            ExploreScreen(
                onImportClick = {},
                catalogRepository = repository,
            )
        }

        composeRule.onNodeWithText("دسته‌بندی‌های موضوعی").assertExists().performClick()
        composeRule.onNodeWithContentDescription("دسته‌بندی فلسفه")
            .assertExists()
            .performClick()

        composeRule.onNodeWithText("مجموعه‌ها").assertExists()
        composeRule.onNodeWithText(CatalogTestFixtures.PODCAST_TITLE)
            .assertExists()
            .performClick()

        composeRule.onNodeWithText("اپیزودها").assertExists()
        composeRule.onNodeWithText(CatalogTestFixtures.EPISODE_TITLE).assertExists()

        composeRule.onNodeWithText("بازگشت").performClick()
        composeRule.onNodeWithText("مجموعه‌ها").assertExists()
        composeRule.onNodeWithText("‹ دسته‌بندی‌ها").performClick()
        composeRule.onNodeWithText("دسته‌بندی‌های موضوعی").assertExists()
    }

    @Test
    fun exploreUsesRealV2FixtureAndShowsMultiCategoryCollectionEpisodes() {
        val previousUrl = CatalogConfig.catalogUrl
        CatalogConfig.catalogUrl = "https://catalog.example/index.json"
        val indexJson = """
            {
              "schemaVersion":2,"sourceId":"catalog:auralis","catalogRevision":7,
              "generatedAt":"2026-12-11T00:00:00Z",
              "categories":[
                {"id":"literature","title":"ادبیات","sortOrder":10},
                {"id":"history","title":"تاریخی","sortOrder":20}
              ],
              "podcasts":[
                {"id":"shahnameh","title":"شاهنامه نسخه دوم",
                 "categoryIds":["literature","history"],"episodeCount":1,"sortOrder":10,
                 "detailUrl":"https://catalog.example/shahnameh.json"}
              ]
            }
        """.trimIndent()
        val detailJson = """
            {
              "schemaVersion":2,"sourceId":"catalog:auralis","catalogRevision":7,
              "generatedAt":"2026-12-11T00:00:00Z",
              "podcast":{"id":"shahnameh","title":"شاهنامه نسخه دوم",
                "categoryIds":["history","literature"],"episodeCount":1},
              "episodes":[
                {"id":"shahnameh-001","podcastId":"shahnameh","title":"اپیزود نسخه دوم",
                 "publishedAt":"2026-12-11T00:00:00Z","durationMs":120000,
                 "episodeNumber":1,"sortOrder":10,
                 "media":{"url":"https://media.example/episode.mp3","mimeType":"audio/mpeg",
                   "sizeBytes":1024,
                   "sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}}
              ]
            }
        """.trimIndent()
        val indexRequestCount = AtomicInteger()
        val detailRequestCount = AtomicInteger()
        val detailResponseCount = AtomicInteger()
        val repository = CatalogRepository(
            CatalogHttpClient { url ->
                if (url.endsWith("index.json")) {
                    indexRequestCount.incrementAndGet()
                    indexJson
                } else {
                    detailRequestCount.incrementAndGet()
                    println("DETAIL_HTTP_ENTER url=$url")
                    detailResponseCount.incrementAndGet()
                    println("DETAIL_HTTP_RESPONSE_RETURNED url=$url")
                    detailJson
                }
            },
        )

        try {
            composeRule.setContent {
                ExploreScreen(onImportClick = {}, catalogRepository = repository)
            }

            composeRule.waitUntil(5_000) {
                repository.loadState.value is CatalogLoadState.Success &&
                    repository.getCategory("literature") != null &&
                    repository.getPodcast("shahnameh") != null
            }
            println(
                "INDEX_REFRESH_TERMINAL state=${repository.loadState.value} " +
                    "indexRequests=${indexRequestCount.get()}",
            )
            composeRule.waitForIdle()
            composeRule.onNodeWithText("دسته‌بندی‌های موضوعی").performClick()
            composeRule.onNodeWithContentDescription("دسته‌بندی ادبیات")
                .assertExists()
                .performClick()
            val loadedPodcast = repository.getPodcast("shahnameh")
            assertEquals(
                "Index v2 detailUrl must survive parsing",
                "https://catalog.example/shahnameh.json",
                loadedPodcast?.detailUrl,
            )
            println(
                "INDEX_PODCAST_DETAIL_URL id=shahnameh detailUrl=${loadedPodcast?.detailUrl}",
            )

            composeRule.onNodeWithText("شاهنامه نسخه دوم")
                .assertExists()
                .performClick()

            // Prove the collection click switched Explore into the detail screen
            // before waiting for its asynchronous HTTP request.
            composeRule.onNodeWithText("اپیزودها").assertExists()
            println("DETAIL_SCREEN_ENTERED podcastId=shahnameh")

            composeRule.waitUntil(5_000) { detailRequestCount.get() > 0 }
            composeRule.waitUntil(5_000) { detailResponseCount.get() > 0 }
            composeRule.waitUntil(5_000) {
                repository.getEpisode("shahnameh-001") != null ||
                    repository.loadState.value is CatalogLoadState.Error
            }
            println(
                "DETAIL_REPOSITORY_TERMINAL state=${repository.loadState.value} " +
                    "episodePresent=${repository.getEpisode("shahnameh-001") != null} " +
                    "httpEntries=${detailRequestCount.get()} " +
                    "httpResponses=${detailResponseCount.get()}",
            )
            assertEquals(
                "Catalog v2 detail request failed: ${repository.loadState.value}",
                true,
                repository.getEpisode("shahnameh-001") != null,
            )
            composeRule.waitForIdle()
            composeRule.onNodeWithText("اپیزود نسخه دوم").assertExists()

            composeRule.onNodeWithText("بازگشت").performClick()
            composeRule.onNodeWithText("‹ دسته‌بندی‌ها").performClick()
            composeRule.onNodeWithContentDescription("دسته‌بندی تاریخی")
                .assertExists()
                .performClick()
            composeRule.onNodeWithText("شاهنامه نسخه دوم").assertExists()
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun localImportEntryRemainsAvailableOnExploreRoot() {
        val repository = CatalogRepository(
            CatalogHttpClient { error("Network unavailable") },
        )
        composeRule.setContent {
            ExploreScreen(onImportClick = {}, catalogRepository = repository)
        }
        composeRule.onNodeWithTag("explore-list").performScrollToNode(hasText("وارد کردن فایل صوتی"))
        composeRule.onNodeWithText("وارد کردن فایل صوتی").assertExists()
    }

    @Test
    fun exploreTourHighlightsCompactCategorySelectorBeforeOpeningSection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FeatureTourPreferences.setEnabled(context, true)
        FeatureTourPreferences.markPrompted(context)

        composeRule.setContent {
            FeatureTourHost(
                screenKey = "explore-root-tour-test",
                steps = listOf(
                    FeatureTourStep(
                        "explore_categories",
                        "کشف محتوا",
                        "از دسته‌بندی‌ها برای پیدا کردن پادکست‌های تازه استفاده کن.",
                    ),
                ),
            ) {
                ExploreScreen(
                    onImportClick = {},
                    catalogRepository = CatalogTestFixtures.loadedRepository(),
                )
            }
        }

        composeRule.onNodeWithText("کشف محتوا").assertExists()
    }
}
