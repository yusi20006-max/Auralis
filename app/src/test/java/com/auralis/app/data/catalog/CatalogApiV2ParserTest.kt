package com.auralis.app.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CatalogApiV2ParserTest {

    @Test
    fun parsesStableCategoriesAndMultiCategoryCollections() {
        val parsed = CatalogJsonParser.parse(indexJson())

        assertEquals(2, parsed.schemaVersion)
        assertEquals(listOf("literature", "history"), parsed.categories.map { it.id })
        assertEquals(listOf("shahnameh", "history-series"), parsed.podcasts.map { it.id })
        assertEquals(listOf("literature", "history"), parsed.podcasts.first().categoryIds)
        assertEquals("https://catalog.example/podcasts/shahnameh.json", parsed.podcasts.first().detailUrl)
    }

    @Test
    fun rejectsPodcastReferencesToUnknownCategoryIds() {
        val invalid = indexJson().replace(
            "\"categoryIds\":[\"literature\",\"history\"]",
            "\"categoryIds\":[\"unknown-category\"]",
        )
        assertThrows(JSONException::class.java) { CatalogJsonParser.parse(invalid) }
    }

    @Test
    fun rejectsDuplicateCategoryIds() {
        val invalid = indexJson().replace(
            "\"id\":\"history\",\"title\":\"تاریخی\"",
            "\"id\":\"literature\",\"title\":\"تاریخی\"",
        )
        assertThrows(JSONException::class.java) { CatalogJsonParser.parse(invalid) }
    }

    @Test
    fun parsesDetailAndOrdersEpisodesBySortOrder() {
        val detail = CatalogJsonParser.parsePodcastDetail(detailJson())

        assertEquals("shahnameh", detail.podcast.id)
        assertEquals(listOf("episode-1", "episode-2"), detail.episodes.map { it.id })
        assertEquals(listOf(1, 2), detail.episodes.map { it.episodeNumber })
        assertEquals(2, detail.podcast.episodeCount)
        assertEquals(CatalogConfig.SOURCE_ID, detail.sourceId)
        assertEquals(7L, detail.catalogRevision)
        assertEquals("خلاصه تحریریه‌ای", detail.episodes.first().summary)
        assertEquals("ناشر نمونه", detail.episodes.first().sourceName)
        assertEquals("fa-IR", detail.episodes.first().language)
        assertEquals(null, detail.episodes.last().summary)
        assertEquals(null, detail.episodes.last().sourceName)
        assertEquals(null, detail.episodes.last().language)
    }

    @Test
    fun rejectsFractionalSchemaVersionInsteadOfCoercingIt() {
        assertThrows(JSONException::class.java) {
            CatalogJsonParser.parse("""{"schemaVersion":2.5}""")
        }
    }

    @Test
    fun legacyAndV1CatalogsStillUseTheirExistingParsers() {
        val legacy = CatalogJsonParser.parse(
            """{"podcasts":[{"id":"p","title":"Legacy","category":"علم"}],"episodes":[]}""",
        )
        assertEquals(CatalogJsonParser.LEGACY_SCHEMA_VERSION, legacy.schemaVersion)
        assertEquals("علم", legacy.podcasts.single().category)
        assertTrue(legacy.categories.isEmpty())

        val v1 = CatalogApiV1Parser.parseIndex(
            """
            {
              "schemaVersion":1,
              "sourceId":"catalog:auralis",
              "catalogRevision":7,
              "generatedAt":"2026-12-11T00:00:00Z",
              "podcasts":[{
                "id":"v1-podcast",
                "title":"V1",
                "episodeCount":0,
                "detailUrl":"https://catalog.example/v1-detail.json"
              }]
            }
            """.trimIndent(),
        )
        assertEquals(1, v1.schemaVersion)
        assertTrue(v1.categories.isEmpty())
    }

    private fun indexJson(): String =
        """
        {
          "schemaVersion":2,
          "sourceId":"catalog:auralis",
          "catalogRevision":7,
          "generatedAt":"2026-12-11T00:00:00Z",
          "categories":[
            {"id":"literature","title":"ادبیات و داستان","description":"داستان","sortOrder":10},
            {"id":"history","title":"تاریخی","description":"تاریخ","sortOrder":20}
          ],
          "podcasts":[
            {
              "id":"shahnameh",
              "title":"شاهنامه فردوسی",
              "description":"روایت صوتی",
              "artworkUrl":null,
              "categoryIds":["literature","history"],
              "episodeCount":2,
              "sortOrder":10,
              "detailUrl":"https://catalog.example/podcasts/shahnameh.json"
            },
            {
              "id":"history-series",
              "title":"تاریخ ایران",
              "description":"",
              "categoryIds":["history"],
              "episodeCount":0,
              "sortOrder":20,
              "detailUrl":"https://catalog.example/podcasts/history.json"
            }
          ]
        }
        """.trimIndent()

    private fun detailJson(): String =
        """
        {
          "schemaVersion":2,
          "sourceId":"catalog:auralis",
          "catalogRevision":7,
          "generatedAt":"2026-12-11T00:00:00Z",
          "podcast":{
            "id":"shahnameh",
            "title":"شاهنامه فردوسی",
            "description":"روایت صوتی",
            "categoryIds":["literature","history"],
            "episodeCount":2
          },
          "episodes":[
            {
              "id":"episode-2","podcastId":"shahnameh","title":"قسمت دوم",
              "publishedAt":"2026-12-11T00:00:00Z","durationMs":120000,
              "episodeNumber":2,"sortOrder":20,
              "media":{"url":"https://media.example/2.mp3","mimeType":"audio/mpeg",
                "sizeBytes":2000,"sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"}
            },
            {
              "id":"episode-1","podcastId":"shahnameh","title":"قسمت اول",
              "publishedAt":"2026-12-10T00:00:00Z","durationMs":110000,
              "episodeNumber":1,"sortOrder":10,
              "summary":"خلاصه تحریریه‌ای","sourceName":"ناشر نمونه","language":"fa-IR",
              "media":{"url":"https://media.example/1.mp3","mimeType":"audio/mpeg",
                "sizeBytes":1000,"sha256":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"}
            }
          ]
        }
        """.trimIndent()
}
