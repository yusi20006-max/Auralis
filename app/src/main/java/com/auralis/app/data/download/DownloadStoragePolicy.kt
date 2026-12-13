package com.auralis.app.data.download

/** Conservative guard: unknown/negative available space is never treated as sufficient. */
object DownloadStoragePolicy {
    fun hasEnoughFreeSpace(availableBytes: Long, minimumFreeSpaceBytes: Long): Boolean =
        hasEnoughFreeSpace(
            availableBytes = availableBytes,
            minimumFreeSpaceBytes = minimumFreeSpaceBytes,
            expectedSizeBytes = null,
            bytesAlreadyDownloaded = 0L,
        )

    fun hasEnoughFreeSpace(
        availableBytes: Long,
        minimumFreeSpaceBytes: Long,
        expectedSizeBytes: Long?,
        bytesAlreadyDownloaded: Long,
    ): Boolean {
        if (availableBytes < 0L || minimumFreeSpaceBytes < 0L) return false

        val remainingBytes = expectedSizeBytes
            ?.takeIf { it > 0L }
            ?.minus(bytesAlreadyDownloaded.coerceAtLeast(0L))
            ?.coerceAtLeast(0L)
            ?: 0L
        val requiredBytes = if (Long.MAX_VALUE - minimumFreeSpaceBytes < remainingBytes) {
            Long.MAX_VALUE
        } else {
            minimumFreeSpaceBytes + remainingBytes
        }
        return availableBytes >= requiredBytes
    }
}
