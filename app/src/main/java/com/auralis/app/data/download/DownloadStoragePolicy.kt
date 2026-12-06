package com.auralis.app.data.download

/** Conservative guard: unknown/negative available space is never treated as sufficient. */
object DownloadStoragePolicy {
    fun hasEnoughFreeSpace(availableBytes: Long, minimumFreeSpaceBytes: Long): Boolean =
        availableBytes >= minimumFreeSpaceBytes && availableBytes >= 0L
}
