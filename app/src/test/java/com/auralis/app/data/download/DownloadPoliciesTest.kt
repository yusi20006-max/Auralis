package com.auralis.app.data.download

import androidx.work.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPoliciesTest {
    @Test
    fun schedulerUsesUnmeteredOnlyWhenWifiOnlyIsEnabled() {
        assertEquals(NetworkType.UNMETERED, DownloadQueueScheduler.requiredNetworkType(true))
        assertEquals(NetworkType.CONNECTED, DownloadQueueScheduler.requiredNetworkType(false))
    }

    @Test
    fun retryPolicyIncludesTimeoutRateLimitAndServerErrorsOnly() {
        listOf(408, 425, 429, 500, 502, 503, 599).forEach {
            assertTrue("HTTP $it should be retried", DownloadRetryPolicy.isRetryableHttpStatus(it))
        }
        listOf(200, 206, 301, 400, 401, 403, 404, 410, 422).forEach {
            assertFalse("HTTP $it should not be retried", DownloadRetryPolicy.isRetryableHttpStatus(it))
        }
    }

    @Test
    fun storageGuardRequiresConfiguredFreeSpaceAndFailsClosed() {
        assertFalse(DownloadStoragePolicy.hasEnoughFreeSpace(-1L, 64L))
        assertFalse(DownloadStoragePolicy.hasEnoughFreeSpace(63L, 64L))
        assertTrue(DownloadStoragePolicy.hasEnoughFreeSpace(64L, 64L))
        assertTrue(DownloadStoragePolicy.hasEnoughFreeSpace(65L, 64L))
    }

    @Test
    fun storageGuardIncludesRemainingExpectedDownloadSizeAndSafetyMargin() {
        assertFalse(
            DownloadStoragePolicy.hasEnoughFreeSpace(
                availableBytes = 199L,
                minimumFreeSpaceBytes = 100L,
                expectedSizeBytes = 100L,
                bytesAlreadyDownloaded = 0L,
            ),
        )
        assertTrue(
            DownloadStoragePolicy.hasEnoughFreeSpace(
                availableBytes = 200L,
                minimumFreeSpaceBytes = 100L,
                expectedSizeBytes = 100L,
                bytesAlreadyDownloaded = 0L,
            ),
        )
        assertTrue(
            DownloadStoragePolicy.hasEnoughFreeSpace(
                availableBytes = 150L,
                minimumFreeSpaceBytes = 100L,
                expectedSizeBytes = 100L,
                bytesAlreadyDownloaded = 50L,
            ),
        )
    }

    @Test
    fun storageGuardTreatsUnknownSizeAsSafetyMarginOnlyAndSaturatesOverflow() {
        assertTrue(
            DownloadStoragePolicy.hasEnoughFreeSpace(
                availableBytes = 64L,
                minimumFreeSpaceBytes = 64L,
                expectedSizeBytes = null,
                bytesAlreadyDownloaded = 0L,
            ),
        )
        assertFalse(
            DownloadStoragePolicy.hasEnoughFreeSpace(
                availableBytes = Long.MAX_VALUE - 1L,
                minimumFreeSpaceBytes = Long.MAX_VALUE,
                expectedSizeBytes = 1L,
                bytesAlreadyDownloaded = 0L,
            ),
        )
    }
}
