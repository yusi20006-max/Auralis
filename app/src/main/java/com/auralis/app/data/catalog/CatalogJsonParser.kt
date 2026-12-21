package com.auralis.app.data.catalog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Parses legacy catalogs and dispatches explicitly versioned documents to
 * their immutable API parser. A malformed document never silently downgrades.
 */
object CatalogJsonParser {

    data class ParsedCatalog(
        val podcasts: List<CatalogPodcast>,
        val episodes: List<CatalogEpisode>,
        val sourceId: String? = null,
        val schemaVersion: Int? = null,
        val catalogRevision: Long? = null,
        val categories: List<CatalogCategory> = emptyList(),
    )

    fun parse(jsonText: String): ParsedCatalog {
        val root = JSONObject(jsonText)
        if (root.has("schemaVersion")) {
            return when (root.requiredSchemaVersion()) {
                1 -> CatalogApiV1Parser.parseIndex(jsonText)
                2 -> CatalogApiV2Parser.parseIndex(jsonText)
                else -> throw JSONException("Unsupported Catalog schemaVersion")
            }
        }
        validateLegacyVersion(root)
        val podcasts = readArray(root, "podcasts")?.let(::parsePodcasts).orEmpty()
        val episodes = readArray(root, "episodes")?.let(::parseEpisodes).orEmpty()
        return ParsedCatalog(
            podcasts = podcasts,
            episodes = episodes,
            schemaVersion = LEGACY_SCHEMA_VERSION,
        )
    }

    fun parsePodcastDetail(jsonText: String): CatalogApiV1Parser.PodcastDetail {
        val root = JSONObject(jsonText)
        return if (!root.has("schemaVersion")) {
            CatalogApiV1Parser.parsePodcastDetail(jsonText)
        } else {
            when (root.requiredSchemaVersion()) {
                1 -> CatalogApiV1Parser.parsePodcastDetail(jsonText)
                2 -> CatalogApiV2Parser.parsePodcastDetail(jsonText)
                else -> throw JSONException("Unsupported Catalog schemaVersion")
            }
        }
    }

    private fun JSONObject.requiredSchemaVersion(): Int {
        val value = opt("schemaVersion")
        if (value !is Number) throw JSONException("schemaVersion must be an integer")
        val number = value.toDouble()
        if (!number.isFinite() || number % 1.0 != 0.0 ||
            number < Int.MIN_VALUE || number > Int.MAX_VALUE
        ) throw JSONException("schemaVersion must be an integer")
        return number.toInt()
    }

    /**
     * Legacy documents have no `schemaVersion`. An explicit top-level `version`
     * identifies the legacy schema and must not silently select another format.
     */
    private fun validateLegacyVersion(root: JSONObject) {
        if (!root.has("version") || root.isNull("version")) return
        val value = root.opt("version")
        if (value !is Number) throw JSONException("version must be an integer")
        val number = value.toDouble()
        if (!number.isFinite() || number % 1.0 != 0.0 ||
            number < Int.MIN_VALUE || number > Int.MAX_VALUE
        ) throw JSONException("version must be an integer")
        if (number.toInt() != LEGACY_DOCUMENT_VERSION) {
            throw JSONException("Unsupported legacy Catalog version")
        }
    }

    private fun readArray(root: JSONObject, key: String): JSONArray? {
        if (!root.has(key) || root.isNull(key)) return null
        return root.optJSONArray(key)
            ?: throw JSONException("Catalog field '$key' must be an array")
    }

    private fun parsePodcasts(array: JSONArray): List<CatalogPodcast> {
        val out = ArrayList<CatalogPodcast>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val parsed = runCatching {
                val id = item.stringValue("id").trim()
                val title = item.stringValue("title").trim()
                if (id.isEmpty() || title.isEmpty()) return@runCatching null

                val rawCover = item.optionalString("coverUrl")
                CatalogPodcast(
                    id = id,
                    title = title,
                    description = item.optionalString("description") ?: "",
                    coverUrl = CatalogConfig.resolveArtworkUrl(rawCover),
                    isAiGenerated = item.optionalBoolean("isAiGenerated") ?: true,
                    episodeCount = item.optionalNonNegativeInt("episodeCount") ?: 0,
                    category = item.optionalString("category")?.ifBlank { "همه" } ?: "همه",
                )
            }.getOrNull()
            if (parsed != null) out.add(parsed)
        }
        return out
    }

    private fun parseEpisodes(array: JSONArray): List<CatalogEpisode> {
        val out = ArrayList<CatalogEpisode>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            // Malformed integrity claims invalidate the document instead of being dropped
            // row-by-row, so a truncated Catalog cannot look successfully verified.
            val media = parseLegacyMedia(item)
            val integrityDurationMs = if (media == null) {
                null
            } else {
                val duration = item.optionalNonNegativeLong("durationMs")
                if (duration == null || duration <= 0L) {
                    throw JSONException("durationMs must be positive with legacy media integrity")
                }
                duration
            }
            val parsed = runCatching {
                val id = item.stringValue("id").trim()
                val podcastId = item.stringValue("podcastId").trim()
                val title = item.stringValue("title").trim()
                val audioUrl = CatalogConfig.resolveAudioUrl(item.stringValue("audioUrl"))
                if (id.isEmpty() || podcastId.isEmpty() || title.isEmpty() || audioUrl.isEmpty()) {
                    return@runCatching null
                }

                CatalogEpisode(
                    id = id,
                    podcastId = podcastId,
                    title = title,
                    description = item.optionalString("description") ?: "",
                    audioUrl = audioUrl,
                    durationMs = integrityDurationMs
                        ?: item.optionalNonNegativeLong("durationMs")
                        ?: 0L,
                    publishedAtEpochMs = item.optionalNonNegativeLong("publishedAtEpochMs") ?: 0L,
                    isAiGenerated = item.optionalBoolean("isAiGenerated") ?: true,
                    summary = item.optionalString("summary")?.trim()?.takeIf { it.isNotEmpty() },
                    sourceName = item.optionalString("sourceName")?.trim()?.takeIf { it.isNotEmpty() },
                    language = item.optionalString("language")?.trim()?.takeIf { it.isNotEmpty() },
                    mimeType = media?.mimeType,
                    sizeBytes = media?.sizeBytes,
                    sha256 = media?.sha256,
                )
            }.getOrNull()
            if (parsed != null) out.add(parsed)
        }
        return out
    }

    private data class LegacyMedia(
        val mimeType: String,
        val sizeBytes: Long,
        val sha256: String,
    )

    private fun parseLegacyMedia(item: JSONObject): LegacyMedia? {
        if (item.has("media") && !item.isNull("media")) {
            throw JSONException("Legacy Catalog episode media requires schemaVersion 1 or 2")
        }
        val mimePresent = item.has("mimeType") && !item.isNull("mimeType")
        val sizePresent = item.has("sizeBytes") && !item.isNull("sizeBytes")
        val shaPresent = item.has("sha256") && !item.isNull("sha256")
        if (!mimePresent && !sizePresent && !shaPresent) return null
        if (!mimePresent || !sizePresent || !shaPresent) {
            throw JSONException(
                "Legacy media integrity requires mimeType, sizeBytes and sha256 together",
            )
        }

        val mimeType = item.optionalString("mimeType").orEmpty()
        if (mimeType !in SUPPORTED_AUDIO_MIME_TYPES) {
            throw JSONException("Unsupported media MIME type")
        }
        val sizeBytes = item.optionalNonNegativeLong("sizeBytes")
            ?: throw JSONException("sizeBytes must be an integer")
        if (sizeBytes <= 0L) throw JSONException("sizeBytes must be positive")
        val sha256 = item.optionalString("sha256").orEmpty()
        if (!SHA256.matches(sha256)) throw JSONException("sha256 must be lowercase SHA-256 hex")
        return LegacyMedia(mimeType = mimeType, sizeBytes = sizeBytes, sha256 = sha256)
    }

    private fun JSONObject.stringValue(key: String): String {
        val value = opt(key)
        if (value !is String) throw JSONException("Catalog field '$key' must be a string")
        return value
    }

    private fun JSONObject.optionalString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is String) throw JSONException("Catalog field '$key' must be a string or null")
        return value
    }

    private fun JSONObject.optionalBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Boolean) throw JSONException("Catalog field '$key' must be a boolean or null")
        return value
    }

    private fun JSONObject.optionalNonNegativeInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Number) throw JSONException("Catalog field '$key' must be a number or null")
        val number = value.toDouble()
        if (!number.isFinite() || number < 0 || number % 1.0 != 0.0 || number > Int.MAX_VALUE) {
            throw JSONException("Catalog field '$key' must be a non-negative integer")
        }
        return number.toInt()
    }

    private fun JSONObject.optionalNonNegativeLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        val value = opt(key)
        if (value !is Number) throw JSONException("Catalog field '$key' must be a number or null")
        val number = value.toDouble()
        if (!number.isFinite() || number < 0 || number % 1.0 != 0.0 || number > Long.MAX_VALUE.toDouble()) {
            throw JSONException("Catalog field '$key' must be a non-negative integer")
        }
        return number.toLong()
    }

    /**
     * Marker for documents without `schemaVersion`. API v1 stays `1` and v2 stays `2`;
     * `0` makes the legacy path explicit to callers and tests.
     */
    const val LEGACY_SCHEMA_VERSION = 0

    private const val LEGACY_DOCUMENT_VERSION = 1
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val SUPPORTED_AUDIO_MIME_TYPES =
        setOf("audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg")
}
