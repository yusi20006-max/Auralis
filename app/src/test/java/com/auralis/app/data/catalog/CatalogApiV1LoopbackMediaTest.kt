package com.auralis.app.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CatalogApiV1LoopbackMediaTest {

    private fun detailJson(mediaUrl: String) = """
        {
          "schemaVersion": 1,
          "sourceId": "catalog:auralis",
          "catalogRevision": 1,
          "generatedAt": "2026-12-05T00:00:00Z",
          "podcast": {
            "id": "range-resume-test",
            "title": "Range Test",
            "description": "Local media origin test",
            "artworkUrl": null,
            "isAiGenerated": true,
            "episodeCount": 1,
            "category": "test"
          },
          "episodes": [{
            "id": "range-resume-episode",
            "podcastId": "range-resume-test",
            "title": "Range Test Episode",
            "description": "Synthetic test media",
            "publishedAt": "2026-12-05T00:00:00Z",
            "durationMs": 20016,
            "isAiGenerated": true,
            "media": {
              "url": "$mediaUrl",
              "mimeType": "audio/mpeg",
              "sizeBytes": 320256,
              "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            }
          }]
        }
    """.trimIndent()

    @Test
    fun loopbackHttpMediaUrlIsAcceptedForLocalDebugOrigin() {
        val parsed = CatalogApiV1Parser.parsePodcastDetail(
            detailJson("http://127.0.0.1:8766/media/range-resume-test.mp3"),
        )
        assertEquals(
            "http://127.0.0.1:8766/media/range-resume-test.mp3",
            parsed.episodes.single().audioUrl,
        )
    }

    @Test
    fun localhostAliasIsAcceptedForLocalDebugOrigin() {
        val parsed = CatalogApiV1Parser.parsePodcastDetail(
            detailJson("http://localhost:8766/media/range-resume-test.mp3"),
        )
        assertEquals("localhost", java.net.URI(parsed.episodes.single().audioUrl).host)
    }

    @Test
    fun nonLoopbackHttpMediaUrlIsRejected() {
        assertThrows(JSONException::class.java) {
            CatalogApiV1Parser.parsePodcastDetail(
                detailJson("http://192.168.1.20:8766/media/range-resume-test.mp3"),
            )
        }
    }

    @Test
    fun embeddedCredentialsOnLoopbackMediaUrlAreRejected() {
        assertThrows(JSONException::class.java) {
            CatalogApiV1Parser.parsePodcastDetail(
                detailJson("http://user:password@127.0.0.1:8766/media/range-resume-test.mp3"),
            )
        }
    }
}
