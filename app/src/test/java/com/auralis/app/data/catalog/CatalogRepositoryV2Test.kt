package com.auralis.app.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CatalogRepositoryV2Test {

    @Test
    fun v2CategoriesFilterCollectionsAndDetailKeepsCategoryIdentity() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            CatalogConfig.catalogUrl = "https://catalog.example/index.json"
            val repository = CatalogRepository(
                CatalogHttpClient { url ->
                    if (url.endsWith("index.json")) indexJson() else detailJson()
                },
            )

            assertTrue(repository.refresh() is CatalogLoadState.Success)
            assertEquals(
                listOf("literature", "history"),
                repository.observeCategories().first().map { it.id },
            )
            assertEquals(
                listOf("shahnameh"),
                repository.observeCategoryCollections("literature").first().map { it.id },
            )
            assertEquals(
                listOf("shahnameh", "history-series"),
                repository.observeCategoryCollections("history").first().map { it.id },
            )

            assertTrue(repository.refreshPodcastDetail("shahnameh") is CatalogLoadState.Success)
            assertEquals(
                listOf("episode-1", "episode-2"),
                repository.observeEpisodes("shahnameh").first().map { it.id },
            )
            assertEquals(
                listOf("literature", "history"),
                repository.getPodcast("shahnameh")?.categoryIds,
            )
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun newCatalogRevisionInvalidatesPreviouslyLoadedEpisodes() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            var revision = 7
            CatalogConfig.catalogUrl = "https://catalog.example/index.json"
            val repository = CatalogRepository(
                CatalogHttpClient { url ->
                    if (url.endsWith("index.json")) indexJson(revision)
                    else detailJson(revision)
                },
            )
            assertTrue(repository.refresh() is CatalogLoadState.Success)
            assertTrue(repository.refreshPodcastDetail("shahnameh") is CatalogLoadState.Success)
            assertEquals(2, repository.observeEpisodes("shahnameh").first().size)

            revision = 8
            assertTrue(repository.refresh() is CatalogLoadState.Success)
            assertTrue(repository.observeEpisodes("shahnameh").first().isEmpty())
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun failedV2RefreshKeepsPreviousCategoriesAndCollections() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            var response = indexJson()
            CatalogConfig.catalogUrl = "https://catalog.example/index.json"
            val repository = CatalogRepository(CatalogHttpClient { response })

            assertTrue(repository.refresh() is CatalogLoadState.Success)
            val previousCategories = repository.observeCategories().first()
            val previousPodcasts = repository.observePodcasts().first()

            response = indexJson().replace(
                "\"categoryIds\":[\"literature\",\"history\"]",
                "\"categoryIds\":[\"unknown\"]",
            )
            assertTrue(repository.refresh() is CatalogLoadState.Error)
            assertEquals(previousCategories, repository.observeCategories().first())
            assertEquals(previousPodcasts, repository.observePodcasts().first())
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    private fun indexJson(revision: Int = 7): String =
        """
        {
          "schemaVersion":2,"sourceId":"catalog:auralis","catalogRevision":$revision,
          "generatedAt":"2026-12-11T00:00:00Z",
          "categories":[
            {"id":"literature","title":"ادبیات و داستان","sortOrder":10},
            {"id":"history","title":"تاریخی","sortOrder":20}
          ],
          "podcasts":[
            {"id":"shahnameh","title":"شاهنامه فردوسی","categoryIds":["literature","history"],
             "episodeCount":2,"sortOrder":10,"detailUrl":"https://catalog.example/shahnameh.json"},
            {"id":"history-series","title":"تاریخ ایران","categoryIds":["history"],
             "episodeCount":0,"sortOrder":20,"detailUrl":"https://catalog.example/history.json"}
          ]
        }
        """.trimIndent()

    private fun detailJson(revision: Int = 7): String =
        """
        {
          "schemaVersion":2,"sourceId":"catalog:auralis","catalogRevision":$revision,
          "generatedAt":"2026-12-11T00:00:00Z",
          "podcast":{"id":"shahnameh","title":"شاهنامه فردوسی",
            "categoryIds":["history","literature"],"episodeCount":2},
          "episodes":[
            {"id":"episode-1","podcastId":"shahnameh","title":"آغاز",
             "publishedAt":"2026-12-10T00:00:00Z","durationMs":100000,
             "episodeNumber":1,"sortOrder":10,
             "media":{"url":"https://media.example/1.mp3","mimeType":"audio/mpeg",
               "sizeBytes":1000,"sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}},
            {"id":"episode-2","podcastId":"shahnameh","title":"ادامه",
             "publishedAt":"2026-12-11T00:00:00Z","durationMs":100000,
             "episodeNumber":2,"sortOrder":20,
             "media":{"url":"https://media.example/2.mp3","mimeType":"audio/mpeg",
               "sizeBytes":1000,"sha256":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}}
          ]
        }
        """.trimIndent()
}
