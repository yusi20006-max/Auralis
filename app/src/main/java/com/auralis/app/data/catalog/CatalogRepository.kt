package com.auralis.app.data.catalog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class CatalogHttpResponse(
    val body: String?,
    val etag: String? = null,
    val lastModified: String? = null,
    val notModified: Boolean = false,
)

/** Injectable boundary for deterministic CatalogRepository tests. */
fun interface CatalogHttpClient {
    fun get(url: String): String

    /** Conditional GET; simple test transports remain source-compatible. */
    fun getResponse(
        url: String,
        ifNoneMatch: String?,
        ifModifiedSince: String?,
    ): CatalogHttpResponse = CatalogHttpResponse(body = get(url))
}

/** Production HTTP implementation; timeouts are configurable for local-server tests. */
class UrlConnectionCatalogHttpClient(
    private val connectTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
) : CatalogHttpClient {

    init {
        require(connectTimeoutMs > 0)
        require(readTimeoutMs > 0)
    }

    override fun get(url: String): String =
        getResponse(url, null, null).body ?: throw CatalogHttpException(304)

    override fun getResponse(
        url: String,
        ifNoneMatch: String?,
        ifModifiedSince: String?,
    ): CatalogHttpResponse {
        val connection = openSafeConnection(url, ifNoneMatch, ifModifiedSince)
        try {
            val code = connection.responseCode
            val etag = connection.getHeaderField("ETag")
            val lastModified = connection.getHeaderField("Last-Modified")
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return CatalogHttpResponse(
                    body = null,
                    etag = etag ?: ifNoneMatch,
                    lastModified = lastModified ?: ifModifiedSince,
                    notModified = true,
                )
            }
            if (code !in 200..299) throw CatalogHttpException(code)
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return CatalogHttpResponse(body, etag, lastModified)
        } finally {
            connection.disconnect()
        }
    }

    private fun openSafeConnection(
        url: String,
        ifNoneMatch: String?,
        ifModifiedSince: String?,
    ): HttpURLConnection {
        val initial = URL(url)
        require(isAllowedCatalogUrl(initial)) { "Catalog URLs must be HTTPS; HTTP is allowed only for loopback tests" }
        var current = initial
        repeat(MAX_REDIRECTS + 1) {
            val candidate = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                if (!ifNoneMatch.isNullOrBlank()) setRequestProperty("If-None-Match", ifNoneMatch)
                if (!ifModifiedSince.isNullOrBlank()) setRequestProperty("If-Modified-Since", ifModifiedSince)
            }
            val code = try {
                candidate.responseCode
            } catch (failure: Exception) {
                candidate.disconnect()
                throw failure
            }
            if (code !in REDIRECT_CODES) return candidate

            val location = candidate.getHeaderField("Location")
            if (location.isNullOrBlank()) {
                candidate.disconnect()
                throw IllegalStateException("Catalog redirect is missing Location")
            }
            val next = try {
                URL(current, location)
            } catch (failure: Exception) {
                candidate.disconnect()
                throw IllegalStateException("Catalog redirect URL is invalid", failure)
            }
            if (!isAllowedCatalogUrl(next) || !sameOrigin(initial, next)) {
                candidate.disconnect()
                throw IllegalStateException("Catalog redirect must remain on the same HTTPS origin")
            }
            candidate.disconnect()
            current = next
        }
        throw IllegalStateException("Too many Catalog redirects")
    }

    private fun isAllowedCatalogUrl(url: URL): Boolean = try {
        val uri = url.toURI()
        uri.userInfo == null && !uri.host.isNullOrBlank() && (
            uri.scheme == "https" ||
                (uri.scheme == "http" && uri.host in LOOPBACK_HOSTS)
            )
    } catch (_: Exception) {
        false
    }

    private fun sameOrigin(first: URL, second: URL): Boolean =
        first.protocol.equals(second.protocol, ignoreCase = true) &&
            first.host.equals(second.host, ignoreCase = true) &&
            effectivePort(first) == effectivePort(second)

    private fun effectivePort(url: URL): Int =
        if (url.port >= 0) url.port else url.defaultPort

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 12_000
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308,
        )
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1")
    }
}

class CatalogHttpException(val statusCode: Int) : IllegalStateException("HTTP " + statusCode)

/**
 * The built-in sample remains available as initial/offline content. A failed
 * refresh never replaces the last known lists and is always reported as Error.
 */
class CatalogRepository(
    private val httpClient: CatalogHttpClient = UrlConnectionCatalogHttpClient(),
) {
    private val podcasts = MutableStateFlow(SAMPLE_PODCASTS)
    private val episodes = MutableStateFlow(SAMPLE_EPISODES)
    private data class CachedResponse(
        val body: String,
        val etag: String?,
        val lastModified: String?,
    )

    @Volatile
    private var indexCache: CachedResponse? = null
    @Volatile
    private var indexRevision: Long? = null
    private val detailCaches = mutableMapOf<String, CachedResponse>()

    private val _loadState = MutableStateFlow<CatalogLoadState>(CatalogLoadState.Idle)
    val loadState = _loadState.asStateFlow()

    /** Return a cached body for HTTP 304, retrying unconditionally after a cold-cache 304. */
    private fun fetchCached(url: String, cached: CachedResponse?): CachedResponse {
        var response = httpClient.getResponse(url, cached?.etag, cached?.lastModified)
        if (response.notModified && cached == null) {
            response = httpClient.getResponse(url, null, null)
        }
        if (response.notModified) {
            return cached ?: throw CatalogHttpException(HttpURLConnection.HTTP_NOT_MODIFIED)
        }
        val body = response.body ?: throw IllegalStateException("Catalog response body is missing")
        return CachedResponse(body, response.etag, response.lastModified)
    }

    fun observePodcasts(): Flow<List<CatalogPodcast>> = podcasts.asStateFlow()

    fun observePodcasts(category: String): Flow<List<CatalogPodcast>> =
        podcasts.map { list ->
            if (category == "همه") list else list.filter { it.category == category }
        }

    fun observeEpisodes(podcastId: String? = null): Flow<List<CatalogEpisode>> {
        if (podcastId == null) return episodes.asStateFlow()
        return episodes.map { list -> list.filter { it.podcastId == podcastId } }
    }

    fun getPodcast(id: String): CatalogPodcast? = podcasts.value.find { it.id == id }
    fun getEpisode(id: String): CatalogEpisode? = episodes.value.find { it.id == id }

    /**
     * Fetch one podcast detail resource without making the catalog index depend on
     * network availability. Existing cached episodes remain visible on failure.
     */
    suspend fun refreshPodcastDetail(podcastId: String): CatalogLoadState = withContext(Dispatchers.IO) {
        val podcast = getPodcast(podcastId)
            ?: return@withContext CatalogLoadState.Error("podcast not found")
        val detailUrl = podcast.detailUrl
            ?: return@withContext CatalogLoadState.Error("podcast detail unavailable")
        _loadState.value = CatalogLoadState.Loading
        try {
            val cached = synchronized(detailCaches) { detailCaches[detailUrl] }
            val fetched = fetchCached(detailUrl, cached)
            val detail = CatalogJsonParser.parsePodcastDetail(fetched.body)
            if (detail.sourceId != CatalogConfig.SOURCE_ID || detail.podcast.id != podcastId) {
                throw IllegalStateException("Catalog detail identity mismatch")
            }
            val expectedRevision = indexRevision
            if (expectedRevision != null && detail.catalogRevision != expectedRevision) {
                throw IllegalStateException("Catalog detail revision does not match the current index")
            }
            if (detail.episodes.size != podcast.episodeCount) {
                throw IllegalStateException("Catalog detail episodeCount does not match the index")
            }
            val existingEpisodeIds = episodes.value
                .asSequence()
                .filterNot { it.podcastId == podcastId }
                .map { it.id }
                .toSet()
            if (detail.episodes.any { it.id in existingEpisodeIds }) {
                throw IllegalStateException("Catalog episode IDs must be unique within the source")
            }
            val mergedPodcast = detail.podcast.copy(
                detailUrl = detailUrl,
                episodeCount = detail.episodes.size,
            )
            podcasts.value = podcasts.value.map { if (it.id == podcastId) mergedPodcast else it }
            episodes.value = episodes.value.filterNot { it.podcastId == podcastId } + detail.episodes
            synchronized(detailCaches) { detailCaches[detailUrl] = fetched }
            val state = CatalogLoadState.Success(podcasts.value.size, episodes.value.size)
            _loadState.value = state
            state
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            val detail = (failure as? CatalogHttpException)?.message
                ?: "Catalog detail request or parsing failed (" + failure.javaClass.simpleName + ")"
            val state = CatalogLoadState.Error(detail)
            _loadState.value = state
            state
        }
    }

    /** Fetch, parse, and atomically replace the in-memory catalog only on success. */
    suspend fun refresh(): CatalogLoadState = withContext(Dispatchers.IO) {
        val url = CatalogConfig.catalogUrl.trim()
        if (url.isEmpty()) {
            val state = CatalogLoadState.Skipped("catalogUrl empty")
            _loadState.value = state
            return@withContext state
        }

        _loadState.value = CatalogLoadState.Loading
        try {
            val fetched = fetchCached(url, indexCache)
            val parsed = CatalogJsonParser.parse(fetched.body)
            if (parsed.podcasts.isEmpty()) {
                val state = CatalogLoadState.Error("empty catalog")
                _loadState.value = state
                return@withContext state
            }

            if (parsed.schemaVersion == 1) {
                val revision = parsed.catalogRevision
                    ?: throw IllegalStateException("Catalog v1 revision is missing")
                val previousRevision = indexRevision
                if (previousRevision != null && revision < previousRevision) {
                    throw IllegalStateException("Catalog revision moved backwards")
                }
                if (previousRevision != null && revision > previousRevision) {
                    synchronized(detailCaches) { detailCaches.clear() }
                }
                indexRevision = revision
            } else {
                indexRevision = null
                synchronized(detailCaches) { detailCaches.clear() }
            }

            podcasts.value = parsed.podcasts
            episodes.value = if (parsed.schemaVersion == 1) {
                val validPodcastIds = parsed.podcasts.map { it.id }.toSet()
                episodes.value.filter { it.podcastId in validPodcastIds } + parsed.episodes
            } else {
                parsed.episodes
            }
            indexCache = fetched
            val state = CatalogLoadState.Success(parsed.podcasts.size, episodes.value.size)
            _loadState.value = state
            state
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            // Do not expose raw URLs, response bodies, or arbitrary server text to UI state.
            val detail = (failure as? CatalogHttpException)?.message
                ?: "Catalog request or parsing failed (" + failure.javaClass.simpleName + ")"
            val state = CatalogLoadState.Error(detail)
            _loadState.value = state
            state
        }
    }

    companion object {
        private const val STREAM_1 =
            "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3"
        private const val STREAM_2 =
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"
        private const val STREAM_3 =
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3"
        private const val STREAM_4 =
            "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3"

        private val SAMPLE_PODCASTS = listOf(
            CatalogPodcast(
                id = "ai-philosophy",
                title = "فلسفه با هوش مصنوعی",
                description = "گفت‌وگوهای کوتاه تولیدشده با AI درباره معنا، اخلاق و آگاهی.",
                isAiGenerated = true,
                episodeCount = 2,
                category = "فلسفه",
            ),
            CatalogPodcast(
                id = "ai-science",
                title = "علم به زبان ساده",
                description = "اپیزودهای علمی کوتاه با روایت AI.",
                isAiGenerated = true,
                episodeCount = 1,
                category = "علم",
            ),
            CatalogPodcast(
                id = "ai-tech",
                title = "مرزهای تکنولوژی",
                description = "نگاهی به آینده ابزارها و مدل‌های زبانی.",
                isAiGenerated = true,
                episodeCount = 1,
                category = "تکنولوژی",
            ),
        )

        private val SAMPLE_EPISODES = listOf(
            CatalogEpisode(
                id = "ep-philo-1",
                podcastId = "ai-philosophy",
                title = "آیا ماشین می‌تواند بفهمد؟",
                description = "نمونه استریم HTTPS برای تست پخش آنلاین.",
                audioUrl = STREAM_1,
                durationMs = 0L,
                isAiGenerated = true,
            ),
            CatalogEpisode(
                id = "ep-philo-2",
                podcastId = "ai-philosophy",
                title = "اخلاق تولید محتوا با AI",
                description = "نمونه استریم — SoundHelix 1.",
                audioUrl = STREAM_2,
                durationMs = 0L,
                isAiGenerated = true,
            ),
            CatalogEpisode(
                id = "ep-sci-1",
                podcastId = "ai-science",
                title = "سیاه‌چاله‌ها در ده دقیقه",
                description = "نمونه استریم — SoundHelix 2.",
                audioUrl = STREAM_3,
                durationMs = 0L,
                isAiGenerated = true,
            ),
            CatalogEpisode(
                id = "ep-tech-1",
                podcastId = "ai-tech",
                title = "مدل‌های زبانی چه چیزی را بلدند؟",
                description = "نمونه استریم — SoundHelix 3.",
                audioUrl = STREAM_4,
                durationMs = 0L,
                isAiGenerated = true,
            ),
        )
    }
}

sealed class CatalogLoadState {
    data object Idle : CatalogLoadState()
    data object Loading : CatalogLoadState()
    data class Success(val podcastCount: Int, val episodeCount: Int) : CatalogLoadState()
    data class Error(val message: String) : CatalogLoadState()
    data class Skipped(val reason: String) : CatalogLoadState()
}
