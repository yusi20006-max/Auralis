package com.auralis.app.data.db

import androidx.room.Entity
import androidx.room.Index
import com.auralis.app.data.download.DownloadIdentity

object DownloadTaskStatus {
    const val QUEUED = "queued"
    const val DOWNLOADING = "downloading"
    const val PAUSED = "paused"
    const val INTERRUPTED = "interrupted"
    const val FAILED = "failed"
    const val COMPLETED = "completed"
}

/**
 * Durable metadata for a remote download. The composite source identity is the
 * primary key; a matching remoteId from another source is always a different task.
 *
 * The actual resumable ETag is stored atomically beside the .part file by
 * PrivateDownloadStore. This row retains the content validators needed to verify
 * that the sidecar still belongs to the same representation.
 */
@Entity(
    tableName = "download_tasks",
    primaryKeys = ["sourceId", "remoteId"],
    indices = [
        Index(value = ["status", "priority", "createdAtEpochMs"]),
        Index(value = ["updatedAtEpochMs"]),
    ],
)
data class DownloadTaskEntity(
    val sourceId: String,
    val remoteId: String,
    val title: String,
    val podcastName: String,
    val description: String,
    val durationMs: Long,
    val artworkUri: String?,
    val audioUrl: String,
    val expectedSizeBytes: Long?,
    val expectedSha256: String?,
    val status: String = DownloadTaskStatus.QUEUED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = expectedSizeBytes,
    val errorMessage: String? = null,
    val retryAfterEpochMillis: Long? = null,
    val priority: Int = 0,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isAutomatic: Boolean = false,
    /** Stable Catalog podcast ID; RSS uses its feed-scoped source ID. */
    val podcastId: String? = null,
) {
    fun identity(): DownloadIdentity = DownloadIdentity(sourceId, remoteId)
}
