package com.auralis.app.data.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryBackupCodecTest {
    private val sample = LibraryBackupDocument(
        exportedAtEpochMs = 1_765_000_000_000L,
        episodes = listOf(
            BackupEpisode(
                id = "episode-1",
                title = "A test episode",
                podcastName = "Auralis",
                description = "Description",
                durationMs = 120_000L,
                artworkUri = "https://example.com/artwork.jpg",
                remoteId = "remote-1",
                audioUrl = "https://example.com/audio.mp3",
                isAiGenerated = false,
                lastPositionMs = 42_000L,
                lastPlayedAt = 1_765_000_000_000L,
                sourceId = "rss:feed-1",
                isInLibrary = true,
                podcastId = "show-1",
                chaptersJson = null,
                isFavorite = true,
            ),
        ),
        subscriptions = listOf(
            BackupFeedSubscription(
                id = "feed-1",
                url = "https://example.com/feed.xml",
                title = "Test feed",
                description = "Feed description",
                artworkUrl = null,
                createdAt = 1_765_000_000_000L,
            ),
        ),
        playbackSpeed = 1.25f,
        downloadPreferences = BackupDownloadPreferences(
            maxConcurrentDownloads = 2,
            wifiOnly = true,
            autoResume = false,
            minimumFreeSpaceBytes = 256L * 1024 * 1024,
        ),
    )

    @Test
    fun roundTripPreservesPortableMetadataAndPreferences() {
        val decoded = LibraryBackupCodec.decode(LibraryBackupCodec.encode(sample))
        assertEquals(sample, decoded)
    }

    @Test
    fun readsLegacyBackupWithoutPodcastId() {
        val legacyRoot = JSONObject(LibraryBackupCodec.encode(sample))
        legacyRoot.getJSONArray("episodes").getJSONObject(0).remove("podcastId")
        legacyRoot.getJSONArray("episodes").getJSONObject(0).remove("isFavorite")
        val decoded = LibraryBackupCodec.decode(legacyRoot.toString())
        assertEquals(null, decoded.episodes.single().podcastId)
        assertEquals(false, decoded.episodes.single().isFavorite)
    }

    @Test
    fun rejectsUnknownSchemaVersion() {
        val json = LibraryBackupCodec.encode(sample).replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        assertThrows(LibraryBackupFormatException::class.java) { LibraryBackupCodec.decode(json) }
    }

    @Test
    fun rejectsMalformedJson() {
        assertThrows(LibraryBackupFormatException::class.java) { LibraryBackupCodec.decode("{not-json") }
    }

    @Test
    fun rejectsDuplicateEpisodeIds() {
        val invalid = sample.copy(episodes = sample.episodes + sample.episodes.first())
        assertThrows(LibraryBackupFormatException::class.java) { LibraryBackupCodec.encode(invalid) }
    }

    @Test
    fun rejectsNonHttpsMediaAndFeedUrls() {
        val invalidEpisode = sample.episodes.first().copy(audioUrl = "http://example.com/audio.mp3")
        assertThrows(LibraryBackupFormatException::class.java) {
            LibraryBackupCodec.encode(sample.copy(episodes = listOf(invalidEpisode)))
        }
        val invalidFeed = sample.subscriptions.first().copy(url = "file:///tmp/feed.xml")
        assertThrows(LibraryBackupFormatException::class.java) {
            LibraryBackupCodec.encode(sample.copy(subscriptions = listOf(invalidFeed)))
        }
    }

    @Test
    fun rejectsPlaybackPositionBeyondDuration() {
        val invalidEpisode = sample.episodes.first().copy(lastPositionMs = 120_001L)
        assertThrows(LibraryBackupFormatException::class.java) {
            LibraryBackupCodec.encode(sample.copy(episodes = listOf(invalidEpisode)))
        }
    }

    @Test
    fun rejectsOversizedBackup() {
        val oversized = sample.copy(episodes = (1..LibraryBackupCodec.MAX_EPISODES).map { index ->
            sample.episodes.first().copy(id = "episode-$index", description = "x".repeat(1_000))
        })
        assertThrows(LibraryBackupFormatException::class.java) { LibraryBackupCodec.encode(oversized) }
    }
}
