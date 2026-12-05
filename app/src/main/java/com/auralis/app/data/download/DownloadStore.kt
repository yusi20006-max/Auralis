package com.auralis.app.data.download

import android.net.Uri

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

    fun deleteExact(identity: DownloadIdentity): Boolean
}
