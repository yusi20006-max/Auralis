package com.auralis.app.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogHttpClient
import com.auralis.app.data.catalog.CatalogLoadState
import com.auralis.app.data.catalog.CatalogRepository
import com.auralis.app.data.catalog.CatalogTestFixtures
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.download.DownloadIdentity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class CatalogPodcastDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun playDownloadAndLibraryMembershipAreSeparateAccessibleActions() {
        val repository = CatalogTestFixtures.loadedRepository()
        val podcast = repository.getPodcast(CatalogTestFixtures.PODCAST_ID)!!
        val episode = repository.getEpisode(CatalogTestFixtures.EPISODE_ID)!!
        val identity = DownloadIdentity("catalog:auralis", episode.id)
        val libraryMembership = mutableStateOf(emptySet<DownloadIdentity>())
        val playCalls = AtomicInteger()
        val downloadCalls = AtomicInteger()
        val addCalls = AtomicInteger()

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = podcast,
                catalogRepository = repository,
                libraryIdentities = libraryMembership.value,
                isDownloaded = { false },
                loadState = CatalogLoadState.Idle,
                onAddToLibrary = {
                    addCalls.incrementAndGet()
                    libraryMembership.value = libraryMembership.value + identity
                },
                onRemoveFromLibrary = { libraryMembership.value = libraryMembership.value - identity },
                onPlayEpisode = { playCalls.incrementAndGet() },
                onDownloadEpisode = { downloadCalls.incrementAndGet() },
                onBack = {},
            )
        }

        composeRule.onNodeWithText("منبع: ناشر آزمایشی").performScrollTo().assertExists()
        composeRule.onNodeWithText("زبان: fa-IR").assertExists()
        composeRule.onNodeWithText("ادامه خلاصه").performScrollTo().performClick()
        composeRule.onNodeWithText("نمایش کمتر").assertExists()

        composeRule.onNodeWithContentDescription("پخش آنلاین " + episode.title)
            .performScrollTo()
            .assertExists()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(1, playCalls.get())
            assertTrue("Play must not create Library membership", libraryMembership.value.isEmpty())
        }

        composeRule.onNodeWithContentDescription("دانلود خصوصی " + episode.title)
            .performScrollTo()
            .assertExists()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(1, downloadCalls.get())
            assertEquals("Download must not dispatch the Add action handler", 0, addCalls.get())
            assertTrue(libraryMembership.value.isEmpty())
        }

        composeRule.onNodeWithContentDescription("افزودن " + episode.title + " به کتابخانه")
            .performScrollTo()
            .assertExists()
            .performClick()
        composeRule.waitUntil(5_000) { libraryMembership.value.contains(identity) }
        composeRule.runOnIdle { assertEquals(1, addCalls.get()) }
        composeRule.onNodeWithContentDescription("حذف عضویت " + episode.title + " از کتابخانه")
            .assertExists()
            .performClick()
        composeRule.waitUntil(5_000) { libraryMembership.value.isEmpty() }
    }

    @Test
    fun loadingAndOfflineStatesAreVisibleWithoutHidingCachedContent() {
        val repository = CatalogTestFixtures.loadedRepository()
        val podcast = repository.getPodcast(CatalogTestFixtures.PODCAST_ID)!!
        val loadState = mutableStateOf<CatalogLoadState>(CatalogLoadState.Loading)

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = podcast,
                catalogRepository = repository,
                loadState = loadState.value,
                onBack = {},
            )
        }

        composeRule.onNodeWithText("در حال بررسی به‌روزرسانی کاتالوگ…").assertExists()
        composeRule.onNodeWithText(podcast.title).assertExists()

        composeRule.runOnIdle {
            loadState.value = CatalogLoadState.Skipped("offline")
        }
        composeRule.onNodeWithText("دریافت آنلاین غیرفعال است؛ محتوای موجود نمایش داده می‌شود.")
            .assertExists()
        composeRule.onNodeWithText(podcast.title).assertExists()
    }

    @Test
    fun detailFetchShowsLoadingInsteadOfFalseEmptyState() {
        val previousUrl = CatalogConfig.catalogUrl
        CatalogConfig.catalogUrl = "https://catalog.example/index.json"

        val requestEntered = CountDownLatch(1)
        val releaseRequest = CountDownLatch(1)
        val requestExited = CountDownLatch(1)
        val detailRequestCount = AtomicInteger()

        val indexJson = """
            {
              "schemaVersion": 2,
              "sourceId": "catalog:auralis",
              "catalogRevision": 7,
              "generatedAt": "2026-12-11T00:00:00Z",
              "categories": [
                {"id": "literature", "title": "ادبیات", "sortOrder": 10}
              ],
              "podcasts": [
                {
                  "id": "remote-empty",
                  "title": "Remote podcast",
                  "description": "Remote detail pending",
                  "categoryIds": ["literature"],
                  "episodeCount": 1,
                  "sortOrder": 10,
                  "detailUrl": "https://catalog.example/remote-empty.json"
                }
              ]
            }
        """.trimIndent()

        val repository = CatalogRepository(
            CatalogHttpClient { url ->
                if (url.endsWith("index.json")) {
                    indexJson
                } else {
                    detailRequestCount.incrementAndGet()
                    println("HTTP_DETAIL_ENTER url=$url")
                    requestEntered.countDown()
                    try {
                        check(releaseRequest.await(5, TimeUnit.SECONDS)) {
                            "Test did not release the controlled detail HTTP response"
                        }
                        println("HTTP_DETAIL_RESPONSE_RELEASED url=$url")
                        error("simulated detail HTTP failure after release")
                    } finally {
                        println("HTTP_DETAIL_EXIT url=$url")
                        requestExited.countDown()
                    }
                }
            },
        )

        try {
            // Register the podcast through the real Catalog v2 Index parser.
            val indexResult = runBlocking { repository.refresh() }
            println("CATALOG_INDEX_REFRESH state=$indexResult")
            assertTrue(
                "Catalog v2 Index refresh failed: $indexResult",
                indexResult is CatalogLoadState.Success,
            )

            val registeredPodcast = repository.getPodcast("remote-empty")
            assertTrue("Index did not register remote-empty", registeredPodcast != null)
            val podcast = requireNotNull(registeredPodcast)

            composeRule.setContent {
                CatalogPodcastDetailScreen(
                    podcast = podcast,
                    catalogRepository = repository,
                    onBack = {},
                )
            }

            // Evidence 1: the Detail request must enter the injected HTTP client.
            composeRule.waitUntil(5_000) { requestEntered.count == 0L }
            assertEquals("Exactly one Detail request must enter HTTP", 1, detailRequestCount.get())

            // Evidence 2: while the HTTP response is held, Loading must be visible,
            // and the screen must not claim that the collection is truly empty.
            composeRule.onNodeWithText("در حال دریافت اپیزودها…").assertExists()
            composeRule.onNodeWithText("برای این پادکست هنوز اپیزودی ثبت نشده است.")
                .assertDoesNotExist()

            // Evidence 3: release the controlled response and observe HTTP exit.
            releaseRequest.countDown()
            composeRule.waitUntil(5_000) { requestExited.count == 0L }

            // Evidence 4: Repository must publish the terminal Error after HTTP exits.
            composeRule.waitUntil(5_000) {
                repository.loadState.value is CatalogLoadState.Error
            }
            println("CATALOG_DETAIL_TERMINAL_STATE state=${repository.loadState.value}")
            composeRule.onNodeWithText("دریافت اپیزودها ناموفق بود؛ برای تلاش دوباره اقدام کنید.")
                .assertExists()
            composeRule.onNodeWithText("برای این پادکست هنوز اپیزودی ثبت نشده است.")
                .assertDoesNotExist()
            assertEquals("Detail HTTP request count changed unexpectedly", 1, detailRequestCount.get())
        } finally {
            releaseRequest.countDown()
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun podcastWithoutEpisodesShowsExplicitEmptyState() {
        val repository = CatalogRepository()
        val emptyPodcast = CatalogPodcast(
            id = "empty-podcast",
            title = "Empty podcast",
            description = "No episodes yet",
        )

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = emptyPodcast,
                catalogRepository = repository,
                onBack = {},
            )
        }

        composeRule.onNodeWithText("برای این پادکست هنوز اپیزودی ثبت نشده است.").assertExists()
    }

    @Test
    fun missingArtworkUsesSquareAccessiblePlaceholder() {
        composeRule.setContent {
            PodcastArtwork(
                coverUrl = null,
                title = "Auralis",
                modifier = Modifier.size(56.dp),
            )
        }

        composeRule.onNodeWithContentDescription("جلد پادکست Auralis")
            .assertExists()
            .assertWidthIsEqualTo(56.dp)
            .assertHeightIsEqualTo(56.dp)
        composeRule.onNodeWithText("A").assertExists()
    }

    @Test
    fun catalogErrorShowsRetryAction() {
        val repository = CatalogTestFixtures.loadedRepository()
        val podcast = repository.getPodcast(CatalogTestFixtures.PODCAST_ID)!!
        val retryCalls = AtomicInteger()

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = podcast,
                catalogRepository = repository,
                loadState = CatalogLoadState.Error("network unavailable"),
                onRetryCatalog = { retryCalls.incrementAndGet() },
                onBack = {},
            )
        }

        composeRule.onNodeWithText("دریافت کاتالوگ آنلاین ناموفق بود؛ محتوای قبلی حفظ شده است.")
            .assertExists()
        composeRule.onNodeWithText("تلاش دوباره")
            .assertExists()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, retryCalls.get()) }
    }
    @Test
    fun downloadFailureExposesAnIndependentRetryAction() {
        val repository = CatalogTestFixtures.loadedRepository()
        val podcast = repository.getPodcast(CatalogTestFixtures.PODCAST_ID)!!
        val episode = repository.getEpisode(CatalogTestFixtures.EPISODE_ID)!!
        val identity = DownloadIdentity("catalog:auralis", episode.id)
        val downloadCalls = AtomicInteger()

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = podcast,
                catalogRepository = repository,
                downloadErrors = mapOf(identity to "network unavailable"),
                isDownloaded = { false },
                onDownloadEpisode = { downloadCalls.incrementAndGet() },
                onBack = {},
            )
        }

        composeRule.onNodeWithContentDescription("تلاش دوباره برای دانلود " + episode.title)
            .performScrollTo()
            .assertExists()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, downloadCalls.get()) }
        composeRule.onNodeWithContentDescription("افزودن " + episode.title + " به کتابخانه")
            .assertExists()
    }

    @Test
    fun failedLibraryActionCanBeRetriedWithoutChangingDownloadState() {
        val repository = CatalogTestFixtures.loadedRepository()
        val podcast = repository.getPodcast(CatalogTestFixtures.PODCAST_ID)!!
        val episode = repository.getEpisode(CatalogTestFixtures.EPISODE_ID)!!
        val calls = AtomicInteger()

        composeRule.setContent {
            CatalogPodcastDetailScreen(
                podcast = podcast,
                catalogRepository = repository,
                isDownloaded = { false },
                onAddToLibrary = {
                    if (calls.incrementAndGet() == 1) error("temporary database failure")
                },
                onBack = {},
            )
        }

        composeRule.onNodeWithContentDescription("افزودن " + episode.title + " به کتابخانه")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(5_000) { calls.get() == 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("تلاش دوباره").assertExists().performClick()
        composeRule.waitUntil(5_000) { calls.get() == 2 }
        composeRule.runOnIdle { assertEquals(2, calls.get()) }
    }

}
