package com.auralis.app.data.download

import android.net.Uri

/** Byte-accurate progress emitted by the storage layer, including unknown response lengths. */
data class DownloadTransferProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long?,
)

/** Storage operations used by LibraryRepository; identity is always explicit. */
interface DownloadStore {
    fun hasLocalCopy(identity: DownloadIdentity): Boolean
    fun uriForIdentity(identity: DownloadIdentity): Uri?

    /** Cancel is destructive for the active partial transfer; use pause to retain resumable bytes. */
    fun cancel(identity: DownloadIdentity)

    /** Pause should retain a partial only when its validator metadata makes resume safe. */
    fun pause(identity: DownloadIdentity) {
        cancel(identity)
    }

    /** Clear a prior pause signal before an explicit resume attempt. */
    fun resume(identity: DownloadIdentity) = Unit

    fun partialBytes(identity: DownloadIdentity): Long = 0L
    fun completedBytes(identity: DownloadIdentity): Long = 0L

    fun hasResumablePartial(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
    ): Boolean = false

    fun download(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long? = null,
        expectedSha256: String? = null,
        onProgress: ((Float) -> Unit)? = null,
    ): Uri

    /**
     * Byte-level progress API. Implementations that do not expose byte callbacks
     * may keep the legacy download behavior; production storage overrides this.
     */
    fun downloadWithProgress(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long? = null,
        expectedSha256: String? = null,
        onTransferProgress: (DownloadTransferProgress) -> Unit,
    ): Uri = download(identity, url, expectedSizeBytes, expectedSha256)

    fun deleteExact(identity: DownloadIdentity): Boolean
}
