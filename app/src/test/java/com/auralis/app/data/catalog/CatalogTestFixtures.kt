package com.auralis.app.data.catalog

import kotlinx.coroutines.runBlocking

/**
 * Explicit, test-only remote Catalog fixture.
 *
 * This data is never packaged into the application source set. Tests must load
 * it through CatalogRepository.refresh(), just as production loads a remote index.
 */
object CatalogTestFixtures {
    const val PODCAST_ID = "test-philosophy"
    const val EPISODE_ID = "test-philosophy-episode-1"
    const val CATEGORY = "فلسفه"
    const val PODCAST_TITLE = "مجموعه آزمایشی فلسفه"
    const val EPISODE_TITLE = "اپیزود آزمایشی اول"

    private val catalogJson = """
        {
          "version": 1,
          "podcasts": [{
            "id": "$PODCAST_ID",
            "title": "$PODCAST_TITLE",
            "description": "Explicit test fixture loaded from an injected transport.",
            "coverUrl": null,
            "isAiGenerated": false,
            "episodeCount": 1,
            "category": "$CATEGORY"
          }],
          "episodes": [{
            "id": "$EPISODE_ID",
            "podcastId": "$PODCAST_ID",
            "title": "$EPISODE_TITLE",
            "description": "Test-only remote episode.",
            "summary": "A publisher-reviewed summary that is intentionally long enough to exercise the expand and collapse controls in the episode detail screen. It gives listeners a concise editorial overview without replacing the full episode description.",
            "sourceName": "ناشر آزمایشی",
            "language": "fa-IR",
            "audioUrl": "https://media.example.test/audio/test-episode.mp3",
            "durationMs": 90000,
            "publishedAtEpochMs": 1700000000000,
            "isAiGenerated": false
          }]
        }
    """.trimIndent()

    fun loadedRepository(): CatalogRepository {
        val previousUrl = CatalogConfig.catalogUrl
        CatalogConfig.catalogUrl = "https://catalog.example.test/catalog.json"
        return try {
            CatalogRepository(CatalogHttpClient { catalogJson }).also { repository ->
                val result = runBlocking { repository.refresh() }
                check(result == CatalogLoadState.Success(1, 1)) {
                    "Test Catalog fixture failed to load: $result"
                }
            }
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }
}
