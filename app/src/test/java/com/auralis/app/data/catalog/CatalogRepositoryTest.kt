package com.auralis.app.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.json.JSONException
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStreamReader
import java.net.ServerSocket
import java.nio.charset.StandardCharsets.UTF_8
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CatalogRepositoryTest {

    @Test
    fun observePodcastsReturnsSeededCatalog() = runBlocking {
        val repository = CatalogRepository()
        val podcasts = repository.observePodcasts().first()
        assertTrue(podcasts.isNotEmpty())
        assertTrue(podcasts.all { it.id.isNotBlank() && it.title.isNotBlank() })
    }

    @Test
    fun observePodcastsFiltersByCategory() = runBlocking {
        val repository = CatalogRepository()
        val philosophy = repository.observePodcasts("فلسفه").first()
        assertTrue(philosophy.isNotEmpty())
        assertTrue(philosophy.all { it.category == "فلسفه" })

        val all = repository.observePodcasts("همه").first()
        assertTrue(all.size >= philosophy.size)
    }

    @Test
    fun observeEpisodesForPodcastReturnsOnlyMatchingRows() = runBlocking {
        val repository = CatalogRepository()
        val episodes = repository.observeEpisodes("ai-philosophy").first()
        assertTrue(episodes.isNotEmpty())
        assertTrue(episodes.all { it.podcastId == "ai-philosophy" })
        assertTrue(episodes.all { it.audioUrl.startsWith("http") })
    }

    @Test
    fun getPodcastAndEpisodeLookup() {
        val repository = CatalogRepository()
        assertNotNull(repository.getPodcast("ai-science"))
        assertNull(repository.getPodcast("missing-podcast"))
        assertNotNull(repository.getEpisode("ep-sci-1"))
        assertNull(repository.getEpisode("missing-episode"))
    }

    @Test
    fun catalogSourceIdIsStableForHostedCatalog() {
        assertEquals("catalog:auralis", CatalogConfig.SOURCE_ID)
    }

    @Test
    fun defaultCatalogUrlPointsAtHostedJson() {
        assertTrue(CatalogConfig.catalogUrl.contains("catalog.json"))
        assertTrue(CatalogConfig.catalogUrl.startsWith("https://"))
    }

    @Test
    fun resolveAudioUrlKeepsAbsoluteHttps() {
        assertEquals(
            "https://example.com/a.mp3",
            CatalogConfig.resolveAudioUrl("https://example.com/a.mp3"),
        )
    }

    @Test
    fun resolveAudioUrlJoinsRelativePathWhenBaseConfigured() {
        val previous = CatalogConfig.baseUrl
        try {
            CatalogConfig.baseUrl = "https://cdn.example/"
            assertEquals(
                "https://cdn.example/audio/ep1.mp3",
                CatalogConfig.resolveAudioUrl("/audio/ep1.mp3"),
            )
        } finally {
            CatalogConfig.baseUrl = previous
        }
    }

    @Test
    fun refreshUsesRealHttpRequestAndReplacesSampleCatalogOnSuccess() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(response = httpResponse(200, validCatalogJson())).use { server ->
            try {
                CatalogConfig.catalogUrl = server.url
                val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))

                val result = repository.refresh()

                assertEquals(CatalogLoadState.Success(1, 1), result)
                assertEquals(result, repository.loadState.value)
                assertNull(repository.getPodcast("ai-philosophy"))
                assertEquals("remote-podcast", repository.getPodcast("remote-podcast")?.id)
                assertEquals("remote-episode", repository.getEpisode("remote-episode")?.id)
                assertEquals(
                    "https://cdn.example/audio.mp3",
                    repository.getEpisode("remote-episode")?.audioUrl,
                )
            } finally {
                CatalogConfig.catalogUrl = previousUrl
            }
        }
    }

    @Test
    fun httpClientSendsJsonAcceptHeaderAndUsesConfiguredEndpoint() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(response = httpResponse(200, validCatalogJson())).use { server ->
            try {
                CatalogConfig.catalogUrl = server.url
                val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                assertTrue(repository.refresh() is CatalogLoadState.Success)
                assertTrue(server.requestLine.startsWith("GET /catalog.json?key=not-a-secret HTTP/1.1"))
                assertTrue(server.requestHeaders.contains("Accept: application/json"))
            } finally {
                CatalogConfig.catalogUrl = previousUrl
            }
        }
    }

    @Test
    fun httpClient4xxAnd5xxAreErrorsAndDoNotReplaceCachedCatalog() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            for (statusCode in listOf(404, 503)) {
                LocalHttpServer(response = httpResponse(statusCode, """{"error":"upstream detail"}""")).use { server ->
                    CatalogConfig.catalogUrl = server.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                    val beforePodcasts = repository.observePodcasts().first()
                    val beforeEpisodes = repository.observeEpisodes().first()

                    val result = repository.refresh()

                    assertEquals(CatalogLoadState.Error("HTTP " + statusCode), result)
                    assertEquals(beforePodcasts, repository.observePodcasts().first())
                    assertEquals(beforeEpisodes, repository.observeEpisodes().first())
                    assertEquals(result, repository.loadState.value)
                    val error = result as CatalogLoadState.Error
                    assertFalse(error.message.contains("upstream detail"))
                    assertFalse(error.message.contains("not-a-secret"))
                }
            }
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun failedRefreshAfterRemoteSuccessKeepsLastKnownGoodCatalog() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
            LocalHttpServer(response = httpResponse(200, validCatalogJson())).use { successServer ->
                CatalogConfig.catalogUrl = successServer.url
                assertEquals(CatalogLoadState.Success(1, 1), repository.refresh())
            }

            val cachedPodcast = repository.getPodcast("remote-podcast")
            val cachedEpisode = repository.getEpisode("remote-episode")
            LocalHttpServer(response = httpResponse(503, """{"error":"unavailable"}""")).use { failedServer ->
                CatalogConfig.catalogUrl = failedServer.url
                val result = repository.refresh()

                assertEquals(CatalogLoadState.Error("HTTP 503"), result)
                assertEquals(cachedPodcast, repository.getPodcast("remote-podcast"))
                assertEquals(cachedEpisode, repository.getEpisode("remote-episode"))
                assertNull(repository.getPodcast("ai-philosophy"))
            }
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun readTimeoutIsReportedAndPreviousCatalogRemainsAvailable() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(holdOpenMillis = 500).use { server ->
            try {
                CatalogConfig.catalogUrl = server.url
                val repository = CatalogRepository(UrlConnectionCatalogHttpClient(500, 100))
                val before = repository.observePodcasts().first()

                val result = repository.refresh()

                assertTrue(result is CatalogLoadState.Error)
                assertTrue((result as CatalogLoadState.Error).message.contains("SocketTimeoutException"))
                assertEquals(before, repository.observePodcasts().first())
                assertNotNull(repository.getPodcast("ai-philosophy"))
            } finally {
                CatalogConfig.catalogUrl = previousUrl
            }
        }
    }

    @Test
    fun disconnectedSocketIsReportedAndDoesNotEraseCatalog() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(disconnectWithoutResponse = true).use { server ->
            try {
                CatalogConfig.catalogUrl = server.url
                val repository = CatalogRepository(UrlConnectionCatalogHttpClient(500, 500))
                val before = repository.observeEpisodes().first()

                val result = repository.refresh()

                assertTrue(result is CatalogLoadState.Error)
                assertEquals(before, repository.observeEpisodes().first())
                assertNotNull(repository.getEpisode("ep-philo-1"))
            } finally {
                CatalogConfig.catalogUrl = previousUrl
            }
        }
    }

    @Test
    fun emptyAndMalformedSuccessfulResponsesAreErrorsNotRemoteSuccess() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            for (body in listOf("", "{broken-json")) {
                LocalHttpServer(response = httpResponse(200, body)).use { server ->
                    CatalogConfig.catalogUrl = server.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                    val before = repository.observePodcasts().first()

                    val result = repository.refresh()

                    assertTrue(result is CatalogLoadState.Error)
                    assertEquals(before, repository.observePodcasts().first())
                    assertNotNull(repository.getPodcast("ai-philosophy"))
                }
            }
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun validHttpResponseWithNoPodcastsIsAnErrorAndKeepsCache() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(response = httpResponse(200, """{"podcasts":[],"episodes":[]}""")).use { server ->
            try {
                CatalogConfig.catalogUrl = server.url
                val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                val before = repository.observePodcasts().first()

                val result = repository.refresh()

                assertEquals(CatalogLoadState.Error("empty catalog"), result)
                assertEquals(before, repository.observePodcasts().first())
            } finally {
                CatalogConfig.catalogUrl = previousUrl
            }
        }
    }

    @Test
    fun blankEndpointIsSkippedWithoutClaimingRemoteSuccess() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            CatalogConfig.catalogUrl = "  "
            val repository = CatalogRepository(CatalogHttpClient { error("HTTP must not be called") })

            val result = repository.refresh()

            assertEquals(CatalogLoadState.Skipped("catalogUrl empty"), result)
            assertNotNull(repository.getPodcast("ai-philosophy"))
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun injectedTransportCanVerifyRefreshWithoutPublicNetwork() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        try {
            CatalogConfig.catalogUrl = "https://catalog.invalid/catalog.json"
            var requestedUrl: String? = null
            val repository = CatalogRepository(CatalogHttpClient { url ->
                requestedUrl = url
                validCatalogJson()
            })

            val result = repository.refresh()

            assertEquals(CatalogLoadState.Success(1, 1), result)
            assertEquals(CatalogConfig.catalogUrl, requestedUrl)
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    @Test
    fun versionedCatalogIndexValidatesEnvelopeAndMapsV1Fields() {
        val parsed = CatalogJsonParser.parse(versionedIndexJson("https://catalog.example/v1/podcasts/p1.json"))
        assertEquals(1, parsed.schemaVersion)
        assertEquals(CatalogConfig.SOURCE_ID, parsed.sourceId)
        assertEquals(12L, parsed.catalogRevision)
        assertEquals("p1", parsed.podcasts.single().id)
        assertEquals("https://catalog.example/v1/podcasts/p1.json", parsed.podcasts.single().detailUrl)
        assertTrue(parsed.episodes.isEmpty())

        assertThrows(JSONException::class.java) {
            CatalogJsonParser.parse(versionedIndexJson("https://catalog.example/v1/podcasts/p1.json")
                .replace(CatalogConfig.SOURCE_ID, "catalog:unexpected"))
        }
        assertThrows(JSONException::class.java) {
            CatalogJsonParser.parse(versionedIndexJson("https://catalog.example/v1/podcasts/p1.json")
                .replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"))
        }
    }

    @Test
    fun versionedPodcastDetailLoadsThroughLocalHttpAndPreservesRemoteIdentity() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(response = httpResponse(200, versionedDetailJson())).use { detailServer ->
            LocalHttpServer(
                response = httpResponse(
                    200,
                    versionedIndexJson(detailServer.url),
                ),
            ).use { indexServer ->
                try {
                    CatalogConfig.catalogUrl = indexServer.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))

                    val indexResult = repository.refresh()
                    assertEquals(CatalogLoadState.Success(1, 0), indexResult)
                    assertEquals("p1", repository.getPodcast("p1")?.id)
                    assertTrue(repository.observeEpisodes("p1").first().isEmpty())

                    val detailResult = repository.refreshPodcastDetail("p1")

                    assertEquals(CatalogLoadState.Success(1, 1), detailResult)
                    val episode = repository.getEpisode("e1")
                    assertNotNull(episode)
                    assertEquals("e1", episode?.id)
                    assertEquals("p1", episode?.podcastId)
                    assertEquals("https://media.example.invalid/audio/e1.mp3", episode?.audioUrl)
                    assertEquals("audio/mpeg", episode?.mimeType)
                    assertEquals(1024L, episode?.sizeBytes)
                    assertEquals("a".repeat(64), episode?.sha256)
                    assertTrue(detailServer.requestLine.startsWith("GET /catalog.json"))
                } finally {
                    CatalogConfig.catalogUrl = previousUrl
                }
            }
        }
    }

    @Test
    fun invalidVersionedDetailDoesNotReplaceCachedEpisodes() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(response = httpResponse(200, versionedDetailJson()
            .replace("\"sourceId\": \"${CatalogConfig.SOURCE_ID}\"", "\"sourceId\": \"catalog:wrong\""))).use { detailServer ->
            LocalHttpServer(response = httpResponse(200, versionedIndexJson(detailServer.url))).use { indexServer ->
                try {
                    CatalogConfig.catalogUrl = indexServer.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                    assertTrue(repository.refresh() is CatalogLoadState.Success)
                    val before = repository.observeEpisodes("p1").first()

                    val result = repository.refreshPodcastDetail("p1")

                    assertTrue(result is CatalogLoadState.Error)
                    assertEquals(before, repository.observeEpisodes("p1").first())
                } finally {
                    CatalogConfig.catalogUrl = previousUrl
                }
            }
        }
    }

    @Test
    fun conditionalIndexAndPodcastDetailRequestsReuseCachedBodiesOnNotModified() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        ConditionalHttpServer(versionedDetailJson()).use { detailServer ->
            ConditionalHttpServer(versionedIndexJson(detailServer.url)).use { indexServer ->
                try {
                    CatalogConfig.catalogUrl = indexServer.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))

                    assertTrue(repository.refresh() is CatalogLoadState.Success)
                    assertTrue(repository.refresh() is CatalogLoadState.Success)
                    assertTrue(indexServer.secondRequestHeaders.contains("If-None-Match: \"catalog-revision-12\""))
                    assertTrue(indexServer.secondRequestHeaders.contains("If-Modified-Since: Thu, 03 Dec 2026 12:00:00 GMT"))

                    assertTrue(repository.refreshPodcastDetail("p1") is CatalogLoadState.Success)
                    val cachedEpisodes = repository.observeEpisodes("p1").first()
                    assertTrue(repository.refreshPodcastDetail("p1") is CatalogLoadState.Success)
                    assertEquals(cachedEpisodes, repository.observeEpisodes("p1").first())
                    assertTrue(detailServer.secondRequestHeaders.contains("If-None-Match: \"catalog-revision-12\""))
                    assertTrue(detailServer.secondRequestHeaders.contains("If-Modified-Since: Thu, 03 Dec 2026 12:00:00 GMT"))
                } finally {
                    CatalogConfig.catalogUrl = previousUrl
                }
            }
        }
    }

    private class ConditionalHttpServer(private val body: String) : Closeable {
        private val server = ServerSocket(0)
        val url: String = "http://127.0.0.1:" + server.localPort + "/catalog.json?key=not-a-secret"
        @Volatile var secondRequestHeaders: String = ""
            private set

        private val worker = thread(isDaemon = true, name = "catalog-conditional-http-server") {
            try {
                repeat(2) { requestIndex ->
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), UTF_8))
                        reader.readLine()
                        val headers = StringBuilder()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            headers.append(line).append('\n')
                        }
                        if (requestIndex == 1) secondRequestHeaders = headers.toString()
                        val output = socket.getOutputStream()
                        if (requestIndex == 0) {
                            val payload = body.toByteArray(UTF_8)
                            val response = "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/json; charset=utf-8\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "ETag: \"catalog-revision-12\"\r\n" +
                                "Last-Modified: Thu, 03 Dec 2026 12:00:00 GMT\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(UTF_8))
                            output.write(payload)
                        } else {
                            val response = "HTTP/1.1 304 Not Modified\r\n" +
                                "ETag: \"catalog-revision-12\"\r\n" +
                                "Last-Modified: Thu, 03 Dec 2026 12:00:00 GMT\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(UTF_8))
                        }
                        output.flush()
                    }
                }
            } catch (_: Exception) {
                // Client or test shutdown can close the listener after the expected requests.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }

    @Test
    fun catalogHttpClientFollowsOnlySameOriginRedirects() {
        RedirectHttpServer(location = "/final", body = validCatalogJson(), acceptSecondRequest = true).use { server ->
            val response = UrlConnectionCatalogHttpClient(1_000, 1_000).getResponse(server.url, null, null)
            assertEquals(validCatalogJson(), response.body)
            assertTrue(server.secondRequestLine.startsWith("GET /final"))
        }
    }

    @Test
    fun catalogHttpClientRejectsCrossOriginRedirectBeforeFollowingIt() {
        RedirectHttpServer(
            location = "https://example.invalid/catalog.json",
            body = validCatalogJson(),
            acceptSecondRequest = false,
        ).use { server ->
            assertThrows(IllegalStateException::class.java) {
                UrlConnectionCatalogHttpClient(1_000, 1_000).getResponse(server.url, null, null)
            }
            assertEquals("", server.secondRequestLine)
        }
    }

    private class RedirectHttpServer(
        private val location: String,
        private val body: String,
        private val acceptSecondRequest: Boolean,
    ) : Closeable {
        private val server = ServerSocket(0)
        val url: String = "http://127.0.0.1:" + server.localPort + "/start"
        @Volatile var secondRequestLine: String = ""
            private set

        private val worker = thread(isDaemon = true, name = "catalog-redirect-test-server") {
            try {
                repeat(if (acceptSecondRequest) 2 else 1) { requestIndex ->
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), UTF_8))
                        val requestLine = reader.readLine().orEmpty()
                        while (reader.readLine()?.isNotEmpty() == true) {
                            // Consume request headers.
                        }
                        if (requestIndex == 1) secondRequestLine = requestLine
                        val output = socket.getOutputStream()
                        if (requestIndex == 0) {
                            val response = "HTTP/1.1 302 Found\r\n" +
                                "Location: $location\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(UTF_8))
                        } else {
                            val payload = body.toByteArray(UTF_8)
                            val response = "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/json; charset=utf-8\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(UTF_8))
                            output.write(payload)
                        }
                        output.flush()
                    }
                }
            } catch (_: Exception) {
                // Closing the listener after the expected redirect path is normal.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }

    @Test
    fun stalePodcastDetailRevisionDoesNotReplaceCachedEpisodes() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        LocalHttpServer(
            response = httpResponse(
                200,
                versionedDetailJson().replace("\"catalogRevision\": 12", "\"catalogRevision\": 11"),
            ),
        ).use { detailServer ->
            LocalHttpServer(response = httpResponse(200, versionedIndexJson(detailServer.url))).use { indexServer ->
                try {
                    CatalogConfig.catalogUrl = indexServer.url
                    val repository = CatalogRepository(UrlConnectionCatalogHttpClient(1_000, 1_000))
                    assertTrue(repository.refresh() is CatalogLoadState.Success)
                    val before = repository.observeEpisodes("p1").first()

                    val result = repository.refreshPodcastDetail("p1")

                    assertTrue(result is CatalogLoadState.Error)
                    assertEquals(before, repository.observeEpisodes("p1").first())
                } finally {
                    CatalogConfig.catalogUrl = previousUrl
                }
            }
        }
    }

    @Test
    fun catalogRevisionCannotMoveBackwards() = runBlocking {
        val previousUrl = CatalogConfig.catalogUrl
        var requestCount = 0
        val httpClient = CatalogHttpClient {
            requestCount++
            if (requestCount == 1) {
                versionedIndexJson("https://catalog.example/v1/podcasts/p1.json")
            } else {
                versionedIndexJson("https://catalog.example/v1/podcasts/p1.json")
                    .replace("\"catalogRevision\": 12", "\"catalogRevision\": 11")
            }
        }
        try {
            CatalogConfig.catalogUrl = "https://catalog.example/v1/catalog.json"
            val repository = CatalogRepository(httpClient)
            assertTrue(repository.refresh() is CatalogLoadState.Success)
            val previousPodcasts = repository.observePodcasts().first()

            val result = repository.refresh()

            assertTrue(result is CatalogLoadState.Error)
            assertEquals(previousPodcasts, repository.observePodcasts().first())
        } finally {
            CatalogConfig.catalogUrl = previousUrl
        }
    }

    private class LocalHttpServer(
        private val response: ByteArray? = null,
        private val holdOpenMillis: Long = 0,
        private val disconnectWithoutResponse: Boolean = false,
    ) : Closeable {
        private val server = ServerSocket(0)
        @Volatile var requestLine: String = ""
            private set
        @Volatile var requestHeaders: String = ""
            private set
        val url: String = "http://127.0.0.1:" + server.localPort + "/catalog.json?key=not-a-secret"

        private val worker = thread(isDaemon = true, name = "catalog-test-http-server") {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 1_000
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), UTF_8))
                    requestLine = reader.readLine().orEmpty()
                    val headers = StringBuilder()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        headers.append(line).append('\n')
                    }
                    requestHeaders = headers.toString()

                    when {
                        disconnectWithoutResponse -> Unit
                        holdOpenMillis > 0 -> Thread.sleep(holdOpenMillis)
                        response != null -> {
                            socket.getOutputStream().apply {
                                write(response)
                                flush()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Socket closure is expected in timeout/disconnect test cases.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }

    companion object {
        private fun versionedIndexJson(detailUrl: String): String =
            """
            {
              "schemaVersion": 1,
              "sourceId": "${CatalogConfig.SOURCE_ID}",
              "catalogRevision": 12,
              "generatedAt": "2026-12-04T00:00:00Z",
              "podcasts": [{
                "id": "p1",
                "title": "Versioned podcast",
                "description": "Catalog v1 fixture",
                "artworkUrl": null,
                "category": "علم",
                "isAiGenerated": false,
                "episodeCount": 1,
                "detailUrl": "$detailUrl"
              }]
            }
            """.trimIndent()

        private fun versionedDetailJson(): String =
            """
            {
              "schemaVersion": 1,
              "sourceId": "${CatalogConfig.SOURCE_ID}",
              "catalogRevision": 12,
              "generatedAt": "2026-12-04T00:00:00Z",
              "podcast": {
                "id": "p1",
                "title": "Versioned podcast",
                "description": "Catalog v1 detail",
                "artworkUrl": null,
                "category": "علم",
                "isAiGenerated": false
              },
              "episodes": [{
                "id": "e1",
                "podcastId": "p1",
                "title": "Versioned episode",
                "description": "Immutable media fixture",
                "publishedAt": "2026-12-03T12:00:00Z",
                "durationMs": 90000,
                "isAiGenerated": false,
                "media": {
                  "url": "https://media.example.invalid/audio/e1.mp3",
                  "mimeType": "audio/mpeg",
                  "sizeBytes": 1024,
                  "sha256": "${"a".repeat(64)}"
                }
              }]
            }
            """.trimIndent()

        private fun validCatalogJson(): String =
            """
            {
              "version": 1,
              "podcasts": [{
                "id": "remote-podcast",
                "title": "Remote podcast",
                "description": "Fetched over localhost HTTP",
                "coverUrl": "https://cdn.example/cover.jpg",
                "isAiGenerated": true,
                "episodeCount": 1,
                "category": "علم"
              }],
              "episodes": [{
                "id": "remote-episode",
                "podcastId": "remote-podcast",
                "title": "Remote episode",
                "audioUrl": "https://cdn.example/audio.mp3",
                "durationMs": 90000,
                "publishedAtEpochMs": 1700000000000
              }]
            }
            """.trimIndent()

        private fun httpResponse(statusCode: Int, body: String): ByteArray {
            val reason = when (statusCode) {
                200 -> "OK"
                404 -> "Not Found"
                503 -> "Service Unavailable"
                else -> "Test Response"
            }
            val payload = body.toByteArray(UTF_8)
            val headers = "HTTP/1.1 $statusCode $reason\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${payload.size}\r\n" +
                "Connection: close\r\n\r\n"
            return headers.toByteArray(UTF_8) + payload
        }
    }
}
