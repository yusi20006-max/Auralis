package com.auralis.app.data.backup

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Portable, versioned snapshot of user-owned Auralis metadata.
 *
 * Device-bound media URIs, downloaded bytes, resumable transfer state and secrets are
 * deliberately absent. A restored local-only episode therefore requires the user to
 * relink its media before it can play.
 */
data class BackupEpisode(
    val id: String,
    val title: String,
    val podcastName: String,
    val description: String,
    val durationMs: Long,
    val artworkUri: String?,
    val remoteId: String?,
    val audioUrl: String?,
    val isAiGenerated: Boolean,
    val lastPositionMs: Long,
    val lastPlayedAt: Long?,
    val sourceId: String?,
    val isInLibrary: Boolean,
    val chaptersJson: String?,
    val podcastId: String? = null,
    val isFavorite: Boolean = false,
)

data class BackupFeedSubscription(
    val id: String,
    val url: String,
    val title: String,
    val description: String,
    val artworkUrl: String?,
    val createdAt: Long,
)

data class BackupDownloadPreferences(
    val maxConcurrentDownloads: Int,
    val wifiOnly: Boolean,
    val autoResume: Boolean,
    val minimumFreeSpaceBytes: Long,
)

data class LibraryBackupDocument(
    val exportedAtEpochMs: Long,
    val episodes: List<BackupEpisode>,
    val subscriptions: List<BackupFeedSubscription>,
    val playbackSpeed: Float,
    val downloadPreferences: BackupDownloadPreferences,
)

class LibraryBackupFormatException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

/** Strict JSON codec. No third-party serialization dependency is required. */
object LibraryBackupCodec {
    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_FILE_BYTES = 10 * 1024 * 1024
    const val MAX_EPISODES = 10_000
    const val MAX_SUBSCRIPTIONS = 500

    fun encode(document: LibraryBackupDocument): String {
        try {
            validate(document)
        } catch (error: LibraryBackupFormatException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw LibraryBackupFormatException(
                error.message ?: "Backup data is invalid.",
                error,
            )
        }
        val root = JSONObject()
            .put("schemaVersion", CURRENT_SCHEMA_VERSION)
            .put("exportedAtEpochMs", document.exportedAtEpochMs)
            .put("episodes", JSONArray().apply {
                document.episodes.forEach { episode ->
                    put(JSONObject()
                        .put("id", episode.id)
                        .put("title", episode.title)
                        .put("podcastName", episode.podcastName)
                        .put("description", episode.description)
                        .put("durationMs", episode.durationMs)
                        .putNullable("artworkUri", episode.artworkUri)
                        .putNullable("remoteId", episode.remoteId)
                        .putNullable("audioUrl", episode.audioUrl)
                        .put("isAiGenerated", episode.isAiGenerated)
                        .put("lastPositionMs", episode.lastPositionMs)
                        .putNullable("lastPlayedAt", episode.lastPlayedAt)
                        .putNullable("sourceId", episode.sourceId)
                        .put("isInLibrary", episode.isInLibrary)
                        .putNullable("podcastId", episode.podcastId)
                        .putNullable("chaptersJson", episode.chaptersJson)
                        .put("isFavorite", episode.isFavorite))
                }
            })
            .put("subscriptions", JSONArray().apply {
                document.subscriptions.forEach { feed ->
                    put(JSONObject()
                        .put("id", feed.id)
                        .put("url", feed.url)
                        .put("title", feed.title)
                        .put("description", feed.description)
                        .putNullable("artworkUrl", feed.artworkUrl)
                        .put("createdAt", feed.createdAt))
                }
            })
            .put("preferences", JSONObject()
                .put("playbackSpeed", document.playbackSpeed.toDouble())
                .put("maxConcurrentDownloads", document.downloadPreferences.maxConcurrentDownloads)
                .put("wifiOnly", document.downloadPreferences.wifiOnly)
                .put("autoResume", document.downloadPreferences.autoResume)
                .put("minimumFreeSpaceBytes", document.downloadPreferences.minimumFreeSpaceBytes))

        val json = root.toString(2)
        if (json.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw LibraryBackupFormatException("Backup exceeds the 10 MiB size limit.")
        }
        return json
    }

    fun decode(json: String): LibraryBackupDocument {
        if (json.toByteArray(Charsets.UTF_8).size > MAX_FILE_BYTES) {
            throw LibraryBackupFormatException("Backup exceeds the 10 MiB size limit.")
        }
        try {
            val root = JSONObject(json)
            val version = root.requiredInt("schemaVersion")
            if (version != CURRENT_SCHEMA_VERSION) {
                throw LibraryBackupFormatException("Unsupported backup schema version: $version")
            }
            val episodesJson = root.requiredArray("episodes")
            val feedsJson = root.requiredArray("subscriptions")
            if (episodesJson.length() > MAX_EPISODES) {
                throw LibraryBackupFormatException("Backup contains too many episodes.")
            }
            if (feedsJson.length() > MAX_SUBSCRIPTIONS) {
                throw LibraryBackupFormatException("Backup contains too many subscriptions.")
            }
            val preferences = root.requiredObject("preferences")
            val document = LibraryBackupDocument(
                exportedAtEpochMs = root.requiredLong("exportedAtEpochMs"),
                episodes = (0 until episodesJson.length()).map { index ->
                    val item = episodesJson.getJSONObject(index)
                    BackupEpisode(
                        id = item.requiredString("id"),
                        title = item.requiredString("title"),
                        podcastName = item.requiredString("podcastName"),
                        description = item.requiredString("description"),
                        durationMs = item.requiredLong("durationMs"),
                        artworkUri = item.nullableString("artworkUri"),
                        remoteId = item.nullableString("remoteId"),
                        audioUrl = item.nullableString("audioUrl"),
                        isAiGenerated = item.requiredBoolean("isAiGenerated"),
                        lastPositionMs = item.requiredLong("lastPositionMs"),
                        lastPlayedAt = item.nullableLong("lastPlayedAt"),
                        sourceId = item.nullableString("sourceId"),
                        isInLibrary = item.requiredBoolean("isInLibrary"),
                        chaptersJson = item.nullableString("chaptersJson"),
                        podcastId = if (item.has("podcastId")) item.nullableString("podcastId") else null,
                        isFavorite = if (item.has("isFavorite")) item.getBoolean("isFavorite") else false,
                    )
                },
                subscriptions = (0 until feedsJson.length()).map { index ->
                    val item = feedsJson.getJSONObject(index)
                    BackupFeedSubscription(
                        id = item.requiredString("id"),
                        url = item.requiredString("url"),
                        title = item.requiredString("title"),
                        description = item.requiredString("description"),
                        artworkUrl = item.nullableString("artworkUrl"),
                        createdAt = item.requiredLong("createdAt"),
                    )
                },
                playbackSpeed = preferences.requiredDouble("playbackSpeed").toFloat(),
                downloadPreferences = BackupDownloadPreferences(
                    maxConcurrentDownloads = preferences.requiredInt("maxConcurrentDownloads"),
                    wifiOnly = preferences.requiredBoolean("wifiOnly"),
                    autoResume = preferences.requiredBoolean("autoResume"),
                    minimumFreeSpaceBytes = preferences.requiredLong("minimumFreeSpaceBytes"),
                ),
            )
            validate(document)
            return document
        } catch (error: LibraryBackupFormatException) {
            throw error
        } catch (error: JSONException) {
            throw LibraryBackupFormatException("Backup JSON is malformed or missing required fields.", error)
        } catch (error: IllegalArgumentException) {
            throw LibraryBackupFormatException(error.message ?: "Backup data is invalid.", error)
        }
    }

    private fun validate(document: LibraryBackupDocument) {
        require(document.exportedAtEpochMs >= 0L) { "Invalid export timestamp." }
        require(document.episodes.size <= MAX_EPISODES) { "Backup contains too many episodes." }
        require(document.subscriptions.size <= MAX_SUBSCRIPTIONS) { "Backup contains too many subscriptions." }
        require(document.playbackSpeed.isFinite() && document.playbackSpeed in 0.5f..2.0f) {
            "Playback speed is outside the supported range."
        }
        val prefs = document.downloadPreferences
        require(prefs.maxConcurrentDownloads in 1..3) { "Invalid concurrent download limit." }
        require(prefs.minimumFreeSpaceBytes in (64L * 1024 * 1024)..(4L * 1024 * 1024 * 1024)) {
            "Invalid minimum free-space setting."
        }

        val episodeIds = HashSet<String>()
        val remoteIds = HashSet<Pair<String, String>>()
        document.episodes.forEach { item ->
            require(item.id.isNotBlank() && item.id.length <= 256) { "Invalid episode ID." }
            require(episodeIds.add(item.id)) { "Duplicate episode ID." }
            require(item.title.isNotBlank() && item.title.length <= 2_000) { "Invalid episode title." }
            require(item.podcastName.length <= 1_000 && item.description.length <= 20_000) {
                "Episode metadata exceeds allowed field limits."
            }
            require(item.durationMs >= 0L && item.lastPositionMs >= 0L) { "Negative episode time value." }
            require(item.durationMs == 0L || item.lastPositionMs <= item.durationMs) {
                "Episode playback position exceeds its duration."
            }
            require(item.lastPlayedAt == null || item.lastPlayedAt >= 0L) { "Invalid playback timestamp." }
            require(item.sourceId == null || item.sourceId.length <= 512) { "Invalid source ID." }
            require(item.podcastId == null || item.podcastId.length <= 512) { "Invalid podcast ID." }
            require(item.remoteId == null || item.remoteId.length <= 2_000) { "Invalid remote ID." }
            if (item.sourceId != null && item.remoteId != null) {
                require(remoteIds.add(item.sourceId to item.remoteId)) { "Duplicate source episode identity." }
            }
            require(item.audioUrl == null || isHttpsUrl(item.audioUrl)) { "Only HTTPS media URLs may be included." }
            require(item.artworkUri == null || isHttpsUrl(item.artworkUri)) {
                "Only HTTPS artwork URLs may be included."
            }
            require(item.chaptersJson == null || item.chaptersJson.length <= 100_000) {
                "Chapter metadata exceeds the allowed field limit."
            }
        }

        val feedIds = HashSet<String>()
        val feedUrls = HashSet<String>()
        document.subscriptions.forEach { feed ->
            require(feed.id.isNotBlank() && feed.id.length <= 256) { "Invalid subscription ID." }
            require(feedIds.add(feed.id)) { "Duplicate subscription ID." }
            require(isHttpsUrl(feed.url) && feed.url.length <= 4_096) { "Invalid subscription URL." }
            require(feedUrls.add(feed.url)) { "Duplicate subscription URL." }
            require(feed.title.isNotBlank() && feed.title.length <= 2_000) { "Invalid subscription title." }
            require(feed.description.length <= 20_000) { "Subscription description exceeds the allowed limit." }
            require(feed.artworkUrl == null || isHttpsUrl(feed.artworkUrl)) {
                "Only HTTPS subscription artwork URLs may be included."
            }
            require(feed.createdAt >= 0L) { "Invalid subscription timestamp." }
        }
    }

    private fun isHttpsUrl(value: String): Boolean =
        runCatching {
            val uri = java.net.URI(value)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
                uri.userInfo == null && uri.host != "localhost"
        }.getOrDefault(false)

    private fun JSONObject.putNullable(key: String, value: String?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.putNullable(key: String, value: Long?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.requiredString(key: String): String {
        if (!has(key) || isNull(key) || opt(key) !is String) throw JSONException("Missing string: $key")
        return getString(key)
    }

    private fun JSONObject.nullableString(key: String): String? {
        if (!has(key)) throw JSONException("Missing field: $key")
        if (isNull(key)) return null
        if (opt(key) !is String) throw JSONException("Invalid string: $key")
        return getString(key)
    }

    private fun JSONObject.requiredLong(key: String): Long {
        val value = opt(key)
        if (value !is Number) throw JSONException("Missing number: $key")
        val number = value.toDouble()
        if (!number.isFinite() || number % 1.0 != 0.0 || number < Long.MIN_VALUE.toDouble() || number > Long.MAX_VALUE.toDouble()) {
            throw JSONException("Invalid integer: $key")
        }
        return value.toLong()
    }

    private fun JSONObject.nullableLong(key: String): Long? {
        if (!has(key)) throw JSONException("Missing field: $key")
        if (isNull(key)) return null
        return requiredLong(key)
    }

    private fun JSONObject.requiredInt(key: String): Int {
        val value = requiredLong(key)
        if (value !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) throw JSONException("Invalid integer: $key")
        return value.toInt()
    }

    private fun JSONObject.requiredDouble(key: String): Double {
        val value = opt(key)
        if (value !is Number) throw JSONException("Missing number: $key")
        return value.toDouble()
    }

    private fun JSONObject.requiredBoolean(key: String): Boolean {
        val value = opt(key)
        if (value !is Boolean) throw JSONException("Missing boolean: $key")
        return value
    }

    private fun JSONObject.requiredArray(key: String): JSONArray {
        val value = opt(key)
        return value as? JSONArray ?: throw JSONException("Missing array: $key")
    }

    private fun JSONObject.requiredObject(key: String): JSONObject {
        val value = opt(key)
        return value as? JSONObject ?: throw JSONException("Missing object: $key")
    }
}
