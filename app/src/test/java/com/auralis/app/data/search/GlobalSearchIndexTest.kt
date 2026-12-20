package com.auralis.app.data.search

import com.auralis.app.data.Episode
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.DownloadTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchIndexTest {
    @Test
    fun emptyAndWhitespaceQueriesReturnNoResults() {
        assertTrue(GlobalSearchIndex.search("  ", emptyList(), emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun normalizesPersianHalfSpaceAndArabicKeyboardCharacters() {
        assertEquals("می خواهم کتاب", GlobalSearchIndex.normalize("مي‌خواهم كِتاب"))
        val podcast = CatalogPodcast(id = "p1", title = "می‌خواهم کتاب", description = "توضیح")
        val results = GlobalSearchIndex.search("مي خواهم", listOf(podcast), emptyList(), emptyList(), emptyList())
        assertEquals(1, results.size)
        assertEquals("p1", results.single().podcast?.id)
    }

    @Test
    fun mergesCatalogLibraryAndDownloadMatchesByStableRemoteIdentity() {
        val podcast = CatalogPodcast(id = "p1", title = "کتاب صوتی", description = "شرح")
        val catalogEpisode = CatalogEpisode(
            id = "e1", podcastId = "p1", title = "قسمت نخست",
            description = "توضیح", audioUrl = "https://example.test/audio.mp3",
        )
        val libraryEpisode = Episode(
            id = "local-row", title = "قسمت نخست", podcastName = "کتاب صوتی",
            remoteId = "e1", sourceId = "catalog:auralis", isInLibrary = true,
        )
        val task = DownloadTaskEntity(
            sourceId = "catalog:auralis", remoteId = "e1", title = "قسمت نخست",
            podcastName = "کتاب صوتی", description = "توضیح", durationMs = 0L,
            artworkUri = null, audioUrl = "https://example.test/audio.mp3",
            expectedSizeBytes = null, expectedSha256 = null,
            createdAtEpochMs = 1L, updatedAtEpochMs = 1L,
        )
        val results = GlobalSearchIndex.search(
            "نخست", listOf(podcast), listOf(catalogEpisode), listOf(libraryEpisode), listOf(task),
        )
        val episode = results.single { it.catalogEpisode != null }
        assertEquals(1, results.count { it.id == "remote:catalog:auralis:e1" })
        assertEquals(setOf("کاتالوگ", "کتابخانه", "دانلودها"), episode.sourceLabels.toSet())
        assertEquals(libraryEpisode.id, episode.episode?.id)
    }

    @Test
    fun rssDownloadRowsAreOutsideTheGlobalSearchScope() {
        val rssTask = DownloadTaskEntity(
            sourceId = "rss:feed-42", remoteId = "rss-episode",
            title = "قسمت RSS", podcastName = "فید آزمایشی",
            description = "", durationMs = 0L, artworkUri = null,
            audioUrl = "https://example.test/rss.mp3",
            expectedSizeBytes = null, expectedSha256 = null,
            createdAtEpochMs = 1L, updatedAtEpochMs = 1L,
        )
        assertTrue(GlobalSearchIndex.search("RSS", emptyList(), emptyList(), emptyList(), listOf(rssTask)).isEmpty())
    }

    @Test
    fun downloadOnlyRowsRemainSearchableWithoutBecomingPlayable() {
        val task = DownloadTaskEntity(
            sourceId = "catalog:auralis", remoteId = "queued",
            title = "قسمت در صف", podcastName = "مجموعه آزمایشی",
            description = "", durationMs = 0L, artworkUri = null,
            audioUrl = "https://example.test/queued.mp3",
            expectedSizeBytes = null, expectedSha256 = null,
            createdAtEpochMs = 1L, updatedAtEpochMs = 1L,
        )
        val result = GlobalSearchIndex.search("صف", emptyList(), emptyList(), emptyList(), listOf(task)).single()
        assertEquals("دانلودها", result.sourceLabels.single())
        assertTrue(!result.isActionable)
    }
}
