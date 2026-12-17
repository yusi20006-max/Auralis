package com.auralis.app.data.download

import android.net.Uri

/** Byte-accurate progress emitted by the storage layer, including unknown response lengths. */
data class DownloadTransferProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long?,
)

/**
 * Actual bytes owned by one source-aware private download identity.
 * Partial bytes are counted separately and never treated as playable media.
 */
data class DownloadFileUsage(
    val completedBytes: Long = 0L,
    val partialBytes: Long = 0L,
    val hasCompletedFile: Boolean = completedBytes > 64L,
) {
    val totalBytes: Long get() = completedBytes.coerceAtLeast(0L) + partialBytes.coerceAtLeast(0L)
}

/**
 * Read-only storage inventory. Untracked files are reported but deliberately not deletable
 * because their source ownership cannot be proven from the current Room rows.
 */
data class DownloadStorageSnapshot(
    val entries: Map<DownloadIdentity, DownloadFileUsage> = emptyMap(),
    val untrackedFileCount: Int = 0,
    val untrackedBytes: Long = 0L,
    val missingCompletedCount: Int = 0,
) {
    val completedBytes: Long get() = entries.values.sumOf { it.completedBytes.coerceAtLeast(0L) }
    val partialBytes: Long get() = entries.values.sumOf { it.partialBytes.coerceAtLeast(0L) }
    val totalBytes: Long get() = completedBytes + partialBytes + untrackedBytes.coerceAtLeast(0L)
}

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

    /** Inspect exact source-owned files without mutating or deleting anything. */
    fun inspectStorage(identities: Collection<DownloadIdentity>): DownloadStorageSnapshot {
        val entries = identities.distinct().associateWith { identity ->
            val completed = completedBytes(identity).coerceAtLeast(0L)
            val partial = partialBytes(identity).coerceAtLeast(0L)
            DownloadFileUsage(
                completedBytes = completed,
                partialBytes = partial,
                hasCompletedFile = hasLocalCopy(identity) && completed > 64L,
            )
        }
        return DownloadStorageSnapshot(entries = entries)
    }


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
