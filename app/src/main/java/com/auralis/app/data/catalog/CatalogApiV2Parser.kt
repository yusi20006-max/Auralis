package com.auralis.app.data.catalog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URI
import java.time.Instant

/**
 * Strict parser for Catalog API v2. V1 remains a separate, unchanged contract.
 * Category relationships are validated by stable IDs, never display titles.
 */
object CatalogApiV2Parser {

    fun parseIndex(jsonText: String): CatalogJsonParser.ParsedCatalog {
        val root = JSONObject(jsonText)
        val revision = validateEnvelope(root)
        val categoryRows = root.requiredArray("categories")
        val categories = (0 until categoryRows.length()).map { index ->
            val item = categoryRows.optJSONObject(index)
                ?: throw JSONException("categories[$index] must be an object")
            parseCategory(item, index)
        }
        if (categories.map { it.id }.toSet().size != categories.size) {
            throw JSONException("Category IDs must be unique")
        }
        val categoryIds = categories.map { it.id }.toSet()

        val podcastRows = root.requiredArray("podcasts")
        val podcasts = (0 until podcastRows.length()).map { index ->
            val item = podcastRows.optJSONObject(index)
                ?: throw JSONException("podcasts[$index] must be an object")
            parsePodcast(item, index, requireDetailUrl = true)
        }
        if (podcasts.isEmpty()) throw JSONException("Catalog index contains no podcasts")
        if (podcasts.map { it.id }.toSet().size != podcasts.size) {
            throw JSONException("Podcast IDs must be unique")
        }
        podcasts.forEach { podcast ->
            if (podcast.categoryIds.isEmpty()) {
                throw JSONException("Podcast ${podcast.id} must belong to at least one category")
            }
            if (podcast.categoryIds.any { it !in categoryIds }) {
                throw JSONException("Podcast ${podcast.id} references an unknown category")
            }
        }

        return CatalogJsonParser.ParsedCatalog(
            podcasts = podcasts.sortedBy { it.sortOrder },
            episodes = emptyList(),
            categories = categories.sortedBy { it.sortOrder },
            sourceId = CatalogConfig.SOURCE_ID,
            schemaVersion = 2,
            catalogRevision = revision,
        )
    }

    fun parsePodcastDetail(jsonText: String): CatalogApiV1Parser.PodcastDetail {
        val root = JSONObject(jsonText)
        val revision = validateEnvelope(root)
        val podcastObject = root.optJSONObject("podcast")
            ?: throw JSONException("podcast must be an object")
        val podcast = parsePodcast(podcastObject, 0, requireDetailUrl = false)
        val rows = root.requiredArray("episodes")
        val episodes = (0 until rows.length()).map { index ->
            val item = rows.optJSONObject(index)
                ?: throw JSONException("episodes[$index] must be an object")
            parseEpisode(item, podcast.id, index)
        }
        if (episodes.map { it.id }.toSet().size != episodes.size) {
            throw JSONException("Episode IDs must be unique within the source")
        }
        val declaredCount = podcast.episodeCount
        if (declaredCount != 0 && declaredCount != episodes.size) {
            throw JSONException("Podcast episodeCount does not match detail")
        }
        return CatalogApiV1Parser.PodcastDetail(
            podcast = podcast.copy(episodeCount = episodes.size),
            episodes = episodes.sortedWith(compareBy<CatalogEpisode> { it.sortOrder }
                .thenBy { it.episodeNumber ?: Int.MAX_VALUE }),
            sourceId = CatalogConfig.SOURCE_ID,
            catalogRevision = revision,
        )
    }

    private fun parseCategory(item: JSONObject, index: Int): CatalogCategory {
        val id = item.requiredString("id").trim()
        val title = item.requiredString("title").trim()
        if (id.isEmpty() || title.isEmpty()) throw JSONException("Category id and title are required")
        val artwork = item.optionalString("artworkUrl")
            ?.let(CatalogConfig::resolveArtworkUrl)
            ?.takeIf(::isAllowedResourceUrl)
        return CatalogCategory(
            id = id,
            title = title,
            description = item.optionalString("description") ?: "",
            artworkUrl = artwork,
            sortOrder = item.optionalNonNegativeInt("sortOrder") ?: index,
        )
    }

    private fun parsePodcast(
        item: JSONObject,
        index: Int,
        requireDetailUrl: Boolean,
    ): CatalogPodcast {
        val id = item.requiredString("id").trim()
        val title = item.requiredString("title").trim()
        if (id.isEmpty() || title.isEmpty()) throw JSONException("Podcast id and title are required")
        val categoryIds = item.requiredStringArray("categoryIds")
        if (categoryIds.isEmpty() || categoryIds.any { it.isBlank() } ||
            categoryIds.toSet().size != categoryIds.size
        ) {
            throw JSONException("Podcast categoryIds must contain unique non-empty IDs")
        }
        val rawArtwork = item.optionalString("artworkUrl")
        val artwork = rawArtwork?.let(CatalogConfig::resolveArtworkUrl)?.takeIf(::isAllowedResourceUrl)
        val rawDetailUrl = item.optionalString("detailUrl")
        val detailUrl = rawDetailUrl?.let(CatalogConfig::resolveAudioUrl)?.takeIf(::isAllowedResourceUrl)
        if (requireDetailUrl && detailUrl == null) {
            throw JSONException("Podcast detailUrl must be a valid HTTPS URL")
        }
        return CatalogPodcast(
            id = id,
            title = title,
            description = item.optionalString("description") ?: "",
            coverUrl = artwork,
            isAiGenerated = item.optionalBoolean("isAiGenerated") ?: false,
            episodeCount = item.optionalNonNegativeInt("episodeCount") ?: 0,
            category = "همه",
            detailUrl = detailUrl,
            categoryIds = categoryIds,
            sortOrder = item.optionalNonNegativeInt("sortOrder") ?: index,
        )
    }

    private fun parseEpisode(item: JSONObject, expectedPodcastId: String, index: Int): CatalogEpisode {
        val id = item.requiredString("id").trim()
        val podcastId = item.requiredString("podcastId").trim()
        val title = item.requiredString("title").trim()
        if (id.isEmpty() || title.isEmpty() || podcastId != expectedPodcastId) {
            throw JSONException("Episode identity or podcastId is invalid")
        }
        val publishedAt = item.requiredString("publishedAt")
        val publishedMs = try {
            Instant.parse(publishedAt).toEpochMilli()
        } catch (_: Exception) {
            throw JSONException("publishedAt must be an RFC 3339 timestamp")
        }
        val durationMs = item.requiredLong("durationMs")
        if (durationMs <= 0L) throw JSONException("durationMs must be positive")
        val media = item.optJSONObject("media")
            ?: throw JSONException("media must be an object")
        val mediaUrl = media.requiredString("url")
        if (!isAllowedResourceUrl(mediaUrl)) throw JSONException("Media URL is not allowed")
        val mimeType = media.requiredString("mimeType")
        if (mimeType !in SUPPORTED_AUDIO_MIME_TYPES) throw JSONException("Unsupported media MIME type")
        val sizeBytes = media.requiredLong("sizeBytes")
        if (sizeBytes <= 0L) throw JSONException("media.sizeBytes must be positive")
        val sha256 = media.requiredString("sha256")
        if (!SHA256.matches(sha256)) throw JSONException("media.sha256 must be lowercase SHA-256 hex")
        val episodeNumber = item.optionalNonNegativeInt("episodeNumber")
        if (episodeNumber != null && episodeNumber <= 0) {
            throw JSONException("episodeNumber must be positive")
        }
        return CatalogEpisode(
            id = id,
            podcastId = podcastId,
            title = title,
            description = item.optionalString("description") ?: "",
            audioUrl = mediaUrl,
            durationMs = durationMs,
            publishedAtEpochMs = publishedMs,
            isAiGenerated = item.optionalBoolean("isAiGenerated") ?: false,
            summary = item.optionalString("summary")?.trim()?.takeIf { it.isNotEmpty() },
            sourceName = item.optionalString("sourceName")?.trim()?.takeIf { it.isNotEmpty() },
            language = item.optionalString("language")?.trim()?.takeIf { it.isNotEmpty() },
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            episodeNumber = episodeNumber,
            sortOrder = item.optionalNonNegativeInt("sortOrder") ?: index,
        )
    }

    private fun validateEnvelope(root: JSONObject): Long {
        if (root.requiredInt("schemaVersion") != 2) throw JSONException("Unsupported Catalog schemaVersion")
        if (root.requiredString("sourceId") != CatalogConfig.SOURCE_ID) {
            throw JSONException("Unexpected Catalog sourceId")
        }
        val revision = root.requiredLong("catalogRevision")
        if (revision < 0L) throw JSONException("catalogRevision must be non-negative")
        try {
            Instant.parse(root.requiredString("generatedAt"))
        } catch (_: Exception) {
            throw JSONException("generatedAt must be an RFC 3339 timestamp")
        }
        return revision
    }

    private fun isAllowedResourceUrl(value: String): Boolean = try {
        val uri = URI(value)
        uri.userInfo == null && !uri.host.isNullOrBlank() && (
            uri.scheme == "https" ||
                (uri.scheme == "http" && uri.host in setOf("127.0.0.1", "localhost", "::1"))
            )
    } catch (_: Exception) {
        false
    }

    private fun JSONObject.requiredArray(key: String): JSONArray =
        optJSONArray(key) ?: throw JSONException("$key must be an array")

    private fun JSONObject.requiredStringArray(key: String): List<String> {
        val array = requiredArray(key)
        return (0 until array.length()).map { index ->
            val value = array.opt(index)
            value as? String ?: throw JSONException("$key[$index] must be a string")
        }
    }

    private fun JSONObject.requiredString(key: String): String {
        val value = opt(key)
        if (value !is String || value.isBlank()) throw JSONException("$key must be a non-empty string")
        return value
    }

    private fun JSONObject.optionalString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is String) throw JSONException("$key must be a string or null")
        return value
    }

    private fun JSONObject.optionalBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Boolean) throw JSONException("$key must be a boolean or null")
        return value
    }

    private fun JSONObject.optionalNonNegativeInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val number = requiredLong(key)
        if (number !in 0..Int.MAX_VALUE.toLong()) throw JSONException("$key must be non-negative")
        return number.toInt()
    }

    private fun JSONObject.requiredInt(key: String): Int {
        val number = requiredLong(key)
        if (number !in 1..Int.MAX_VALUE.toLong()) throw JSONException("$key must be positive")
        return number.toInt()
    }

    private fun JSONObject.requiredLong(key: String): Long {
        val value = opt(key)
        if (value !is Number) throw JSONException("$key must be an integer")
        val number = value.toDouble()
        if (!number.isFinite() || number % 1.0 != 0.0 ||
            number > Long.MAX_VALUE.toDouble() || number < Long.MIN_VALUE.toDouble()
        ) throw JSONException("$key must be an integer")
        return number.toLong()
    }

    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val SUPPORTED_AUDIO_MIME_TYPES = setOf("audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg")
}
