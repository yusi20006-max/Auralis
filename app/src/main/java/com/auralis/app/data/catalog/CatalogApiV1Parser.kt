package com.auralis.app.data.catalog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant

/**
 * Strict parser for the provider-neutral, public read-only Catalog API v1.
 * A malformed document is rejected as a whole so callers retain last-known-good data.
 */
object CatalogApiV1Parser {
    data class PodcastDetail(
        val podcast: CatalogPodcast,
        val episodes: List<CatalogEpisode>,
        val sourceId: String,
        val catalogRevision: Long,
    )

    fun parseIndex(jsonText: String): CatalogJsonParser.ParsedCatalog {
        val root = JSONObject(jsonText)
        val revision = validateEnvelope(root)
        val rows = root.requiredArray("podcasts")
        val podcasts = (0 until rows.length()).map { index ->
            val item = rows.optJSONObject(index)
                ?: throw JSONException("podcasts[$index] must be an object")
            parsePodcast(item, requireDetailUrl = true)
        }
        if (podcasts.isEmpty()) throw JSONException("Catalog index contains no podcasts")
        if (podcasts.map { it.id }.toSet().size != podcasts.size) {
            throw JSONException("Catalog podcast IDs must be unique")
        }
        return CatalogJsonParser.ParsedCatalog(
            podcasts = podcasts,
            episodes = emptyList(),
            sourceId = CatalogConfig.SOURCE_ID,
            schemaVersion = 1,
            catalogRevision = revision,
        )
    }

    fun parsePodcastDetail(jsonText: String): PodcastDetail {
        val root = JSONObject(jsonText)
        val revision = validateEnvelope(root)
        val podcastObject = root.optJSONObject("podcast")
            ?: throw JSONException("podcast must be an object")
        val podcast = parsePodcast(podcastObject, requireDetailUrl = false)
        val rows = root.requiredArray("episodes")
        val episodes = (0 until rows.length()).map { index ->
            val item = rows.optJSONObject(index)
                ?: throw JSONException("episodes[$index] must be an object")
            parseEpisode(item, podcast.id)
        }
        if (episodes.map { it.id }.toSet().size != episodes.size) {
            throw JSONException("Episode IDs must be unique within the source")
        }
        return PodcastDetail(podcast, episodes, CatalogConfig.SOURCE_ID, revision)
    }

    private fun validateEnvelope(root: JSONObject): Long {
        val version = root.requiredInt("schemaVersion")
        if (version != 1) throw JSONException("Unsupported Catalog schemaVersion")
        val sourceId = root.requiredString("sourceId")
        if (sourceId != CatalogConfig.SOURCE_ID) throw JSONException("Unexpected Catalog sourceId")
        val revision = root.requiredLong("catalogRevision")
        if (revision < 0L) throw JSONException("catalogRevision must be non-negative")
        val generatedAt = root.requiredString("generatedAt")
        try {
            Instant.parse(generatedAt)
        } catch (_: Exception) {
            throw JSONException("generatedAt must be an RFC 3339 UTC timestamp")
        }
        return revision
    }

    private fun parsePodcast(item: JSONObject, requireDetailUrl: Boolean): CatalogPodcast {
        val id = item.requiredString("id").trim()
        val title = item.requiredString("title").trim()
        if (id.isEmpty() || title.isEmpty()) throw JSONException("Podcast id and title are required")
        val artwork = item.optionalString("artworkUrl")
        val detail = item.optionalString("detailUrl")
        val resolvedArtwork = artwork?.let(CatalogConfig::resolveArtworkUrl)?.takeIf(::isAllowedResourceUrl)
        val resolvedDetail = detail?.let(CatalogConfig::resolveAudioUrl)?.takeIf(::isAllowedResourceUrl)
        if (requireDetailUrl && detail.isNullOrBlank()) {
            throw JSONException("Podcast detailUrl is required in the Catalog index")
        }
        val episodeCount = item.optionalInt("episodeCount") ?: 0
        if (episodeCount < 0) throw JSONException("episodeCount must be non-negative")
        return CatalogPodcast(
            id = id,
            title = title,
            description = item.optionalString("description") ?: "",
            coverUrl = resolvedArtwork,
            isAiGenerated = item.optionalBoolean("isAiGenerated") ?: false,
            episodeCount = episodeCount,
            category = item.optionalString("category")?.ifBlank { "همه" } ?: "همه",
            detailUrl = resolvedDetail,
        ).also {
            if (artwork != null && it.coverUrl == null) {
                // Invalid optional artwork is safely treated as absent.
            }
            if (requireDetailUrl && it.detailUrl == null) {
                throw JSONException("Podcast detailUrl must be a valid HTTPS URL")
            }
        }
    }

    private fun parseEpisode(item: JSONObject, expectedPodcastId: String): CatalogEpisode {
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
            throw JSONException("publishedAt must be an RFC 3339 UTC timestamp")
        }
        val durationMs = item.requiredLong("durationMs")
        if (durationMs <= 0L) throw JSONException("durationMs must be positive")
        val media = item.optJSONObject("media")
            ?: throw JSONException("media must be an object")
        val mediaUrl = media.requiredString("url")
        if (!isAllowedResourceUrl(mediaUrl)) {
            throw JSONException("Media URL must be HTTPS or loopback HTTP without embedded credentials")
        }
        val mimeType = media.requiredString("mimeType")
        if (mimeType !in SUPPORTED_AUDIO_MIME_TYPES) {
            throw JSONException("Unsupported media MIME type")
        }
        val sizeBytes = media.requiredLong("sizeBytes")
        if (sizeBytes <= 0L) throw JSONException("media.sizeBytes must be positive")
        val sha256 = media.requiredString("sha256")
        if (!SHA256.matches(sha256)) throw JSONException("media.sha256 must be lowercase SHA-256 hex")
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
        )
    }

    private fun isAllowedResourceUrl(value: String): Boolean = try {
        val uri = java.net.URI(value)
        uri.userInfo == null && !uri.host.isNullOrBlank() && (
            uri.scheme == "https" ||
                (uri.scheme == "http" && uri.host in setOf("127.0.0.1", "localhost", "::1"))
            )
    } catch (_: Exception) {
        false
    }

    private fun JSONObject.requiredArray(key: String): JSONArray =
        optJSONArray(key) ?: throw JSONException("$key must be an array")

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

    private fun JSONObject.requiredInt(key: String): Int {
        val value = requiredLong(key)
        if (value !in 1..Int.MAX_VALUE.toLong()) throw JSONException("$key must be a positive integer")
        return value.toInt()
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

    private fun JSONObject.optionalInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val number = requiredLong(key)
        if (number !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
            throw JSONException("$key is out of range")
        }
        return number.toInt()
    }

    private fun JSONObject.optionalBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Boolean) throw JSONException("$key must be a boolean or null")
        return value
    }

    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val SUPPORTED_AUDIO_MIME_TYPES = setOf("audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg")
}
