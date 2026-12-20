package com.auralis.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.auralis.app.data.PlaybackPreferences
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.db.FeedSubscriptionEntity
import com.auralis.app.data.download.DownloadPreferences
import java.io.IOException

enum class BackupRestoreMode { MERGE, REPLACE }

data class BackupRestorePreview(
    val incomingEpisodes: Int,
    val incomingSubscriptions: Int,
    val matchingEpisodes: Int,
    val matchingSubscriptions: Int,
    val newEpisodes: Int,
    val newSubscriptions: Int,
)

class LibraryBackupRepository internal constructor(
    private val appContext: Context,
    private val database: AuralisDatabase,
    private val playbackPreferences: PlaybackPreferences,
    private val downloadPreferences: DownloadPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext,
        AuralisDatabase.get(context.applicationContext),
        PlaybackPreferences(context.applicationContext),
        DownloadPreferences.get(context.applicationContext),
    )

    suspend fun createDocument(): LibraryBackupDocument {
        val episodes = database.episodeDao().getAllForBackup().map { entity ->
            BackupEpisode(
                id = entity.id,
                title = entity.title,
                podcastName = entity.podcastName,
                description = entity.description,
                durationMs = entity.durationMs.coerceAtLeast(0L),
                artworkUri = entity.artworkUri?.takeIf(::isHttpsUrl),
                remoteId = entity.remoteId,
                audioUrl = entity.audioUrl?.takeIf(::isHttpsUrl),
                isAiGenerated = entity.isAiGenerated,
                lastPositionMs = if (entity.durationMs > 0L) {
                    entity.lastPositionMs.coerceIn(0L, entity.durationMs)
                } else {
                    entity.lastPositionMs.coerceAtLeast(0L)
                },
                lastPlayedAt = entity.lastPlayedAt,
                sourceId = entity.sourceId,
                isInLibrary = entity.isInLibrary,
                chaptersJson = entity.chaptersJson,
                podcastId = entity.podcastId,
                isFavorite = entity.isFavorite,
            )
        }
        val subscriptions = database.feedSubscriptionDao().getAllForBackup().map { feed ->
            BackupFeedSubscription(
                id = feed.id,
                url = feed.url,
                title = feed.title,
                description = feed.description,
                artworkUrl = feed.artworkUrl?.takeIf(::isHttpsUrl),
                createdAt = feed.createdAt,
            )
        }
        val download = downloadPreferences.current
        val document = LibraryBackupDocument(
            exportedAtEpochMs = System.currentTimeMillis(),
            episodes = episodes,
            subscriptions = subscriptions,
            playbackSpeed = playbackPreferences.speed.value,
            downloadPreferences = BackupDownloadPreferences(
                maxConcurrentDownloads = download.maxConcurrentDownloads,
                wifiOnly = download.wifiOnly,
                autoResume = download.autoResume,
                minimumFreeSpaceBytes = download.minimumFreeSpaceBytes,
            ),
        )
        // Validate and enforce the same size/schema limits used by import.
        LibraryBackupCodec.encode(document)
        return document
    }

    suspend fun writeBackup(uri: Uri) {
        val json = LibraryBackupCodec.encode(createDocument())
        val stream = appContext.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("نمی‌توان فایل مقصد را باز کرد.")
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
    }

    suspend fun readBackup(uri: Uri): LibraryBackupDocument {
        val stream = appContext.contentResolver.openInputStream(uri)
            ?: throw IOException("نمی‌توان فایل پشتیبان را باز کرد.")
        val bytes = stream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > LibraryBackupCodec.MAX_FILE_BYTES) {
                    throw LibraryBackupFormatException("حجم فایل پشتیبان بیشتر از ۱۰ مگابایت است.")
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        return LibraryBackupCodec.decode(bytes.toString(Charsets.UTF_8))
    }

    suspend fun preview(document: LibraryBackupDocument): BackupRestorePreview {
        val existingEpisodes = database.episodeDao().getAllForBackup()
        val existingFeeds = database.feedSubscriptionDao().getAllForBackup()
        val episodeIds = existingEpisodes.map { it.id }.toSet()
        val episodeIdentities = existingEpisodes.mapNotNull { row ->
            if (row.sourceId != null && row.remoteId != null) row.sourceId to row.remoteId else null
        }.toSet()
        val feedIds = existingFeeds.map { it.id }.toSet()
        val feedUrls = existingFeeds.map { it.url }.toSet()
        val matchingEpisodes = document.episodes.count { incoming ->
            incoming.id in episodeIds ||
                (incoming.sourceId != null && incoming.remoteId != null &&
                    (incoming.sourceId to incoming.remoteId) in episodeIdentities)
        }
        val matchingFeeds = document.subscriptions.count { incoming ->
            incoming.id in feedIds || incoming.url in feedUrls
        }
        return BackupRestorePreview(
            incomingEpisodes = document.episodes.size,
            incomingSubscriptions = document.subscriptions.size,
            matchingEpisodes = matchingEpisodes,
            matchingSubscriptions = matchingFeeds,
            newEpisodes = document.episodes.size - matchingEpisodes,
            newSubscriptions = document.subscriptions.size - matchingFeeds,
        )
    }

    suspend fun restore(document: LibraryBackupDocument, mode: BackupRestoreMode) {
        // Re-validate even when callers pass a document that did not come from decode().
        LibraryBackupCodec.encode(document)

        database.withTransaction {
            val episodeDao = database.episodeDao()
            val feedDao = database.feedSubscriptionDao()
            val currentEpisodes = episodeDao.getAllForBackup()
            val currentFeeds = feedDao.getAllForBackup()

            val currentEpisodeById = currentEpisodes.associateBy { it.id }
            val currentEpisodeByIdentity = currentEpisodes.mapNotNull { row ->
                if (row.sourceId != null && row.remoteId != null) {
                    (row.sourceId to row.remoteId) to row
                } else null
            }.toMap()

            val restoredEpisodes = document.episodes.map { incoming ->
                val existing = if (incoming.sourceId != null && incoming.remoteId != null) {
                    currentEpisodeByIdentity[incoming.sourceId to incoming.remoteId]
                        ?: currentEpisodeById[incoming.id]
                } else {
                    currentEpisodeById[incoming.id]
                }
                incoming.toEntity(existing?.id ?: incoming.id, existing?.localUri)
            }

            val currentFeedById = currentFeeds.associateBy { it.id }
            val currentFeedByUrl = currentFeeds.associateBy { it.url }
            val restoredFeeds = document.subscriptions.map { incoming ->
                val existing = currentFeedByUrl[incoming.url] ?: currentFeedById[incoming.id]
                FeedSubscriptionEntity(
                    id = existing?.id ?: incoming.id,
                    url = incoming.url,
                    title = incoming.title,
                    description = incoming.description,
                    artworkUrl = incoming.artworkUrl,
                    etag = null,
                    lastModified = null,
                    lastFetchedAt = null,
                    lastError = null,
                    createdAt = incoming.createdAt,
                )
            }

            if (mode == BackupRestoreMode.REPLACE) {
                episodeDao.deleteAll()
                feedDao.deleteAll()
                episodeDao.insertAll(restoredEpisodes)
                feedDao.insertAll(restoredFeeds)
            } else {
                restoredEpisodes.forEach { episodeDao.upsert(it) }
                restoredFeeds.forEach { incoming ->
                    val existing = feedDao.getById(incoming.id)
                        ?: feedDao.getByUrl(incoming.url)
                    if (existing == null) feedDao.insert(incoming)
                    else feedDao.update(incoming)
                }
            }
        }

        // SharedPreferences are applied only after the database transaction commits.
        playbackPreferences.setSpeed(document.playbackSpeed)
        val download = document.downloadPreferences
        downloadPreferences.setMaxConcurrentDownloads(download.maxConcurrentDownloads)
        downloadPreferences.setWifiOnly(download.wifiOnly)
        downloadPreferences.setAutoResume(download.autoResume)
        downloadPreferences.setMinimumFreeSpaceBytes(download.minimumFreeSpaceBytes)
    }

    private fun BackupEpisode.toEntity(idOverride: String, localUri: String?): EpisodeEntity =
        EpisodeEntity(
            id = idOverride,
            title = title,
            podcastName = podcastName,
            description = description,
            durationMs = durationMs,
            artworkUri = artworkUri,
            localUri = localUri,
            remoteId = remoteId,
            audioUrl = audioUrl,
            isAiGenerated = isAiGenerated,
            lastPositionMs = lastPositionMs,
            lastPlayedAt = lastPlayedAt,
            sourceId = sourceId,
            isInLibrary = isInLibrary,
            chaptersJson = chaptersJson,
            podcastId = podcastId,
            isFavorite = isFavorite,
        )

    private fun isHttpsUrl(value: String): Boolean = runCatching {
        val uri = java.net.URI(value)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.userInfo == null && !uri.host.equals("localhost", ignoreCase = true)
    }.getOrDefault(false)
}
