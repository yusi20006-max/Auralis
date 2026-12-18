package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.download.DownloadFileUsage
import com.auralis.app.data.download.DownloadStorageSnapshot
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class DownloadsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun completedDownloadRequiresExplicitAddToLibraryAction() {
        val task = task("completed", DownloadTaskStatus.COMPLETED, "Episode completed")
        val addCalls = AtomicInteger()
        val deleteCalls = AtomicInteger()

        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(task),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = { deleteCalls.incrementAndGet() },
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = { identity ->
                    if (identity == task.identity()) addCalls.incrementAndGet()
                },
            )
        }

        composeRule.onNodeWithText("Episode completed").assertExists()
        composeRule.onNodeWithContentDescription("افزودن به کتابخانه").assertExists().performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(1, addCalls.get())
            assertEquals(0, deleteCalls.get())
        }
    }

    @Test
    fun deleteRequiresConfirmationAndPreservesLibrarySemanticsInCopy() {
        val task = task("completed-delete", DownloadTaskStatus.COMPLETED, "Episode to delete")
        val deleteCalls = AtomicInteger()

        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(task),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = { deleteCalls.incrementAndGet() },
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }

        composeRule.onNodeWithContentDescription("حذف فایل دانلودشده").performScrollTo().performClick()
        composeRule.onNodeWithText("حذف").assertExists()
        composeRule.runOnIdle { assertEquals(0, deleteCalls.get()) }
        composeRule.onNodeWithText("حذف").performClick()
        composeRule.runOnIdle { assertEquals(1, deleteCalls.get()) }
    }

    @Test
    fun statusFilterShowsOnlyMatchingTasksAndOfflineBannerIsVisible() {
        val queued = task("queued", DownloadTaskStatus.QUEUED, "Queued episode")
        val failed = task("failed", DownloadTaskStatus.FAILED, "Failed episode")
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(queued, failed),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = true,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }

        composeRule.onNodeWithText("اتصال اینترنت در دسترس نیست؛ صف دانلودها حفظ می‌شود و پس از اتصال ادامه خواهد یافت.")
            .assertExists()
        composeRule.onNodeWithText("خطادار").performClick()
        composeRule.onNodeWithText("Failed episode").assertExists()
        composeRule.onNodeWithText("Queued episode").assertDoesNotExist()
    }

    @Test
    fun pausedTaskExposesResumeAction() {
        val paused = task("paused", DownloadTaskStatus.PAUSED, "Paused episode")
        val resumeCalls = AtomicInteger()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(paused),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = { resumeCalls.incrementAndGet() },
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("ادامه دانلود").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, resumeCalls.get()) }
    }

    @Test
    fun queuedTaskExposesExplicitStartAction() {
        val queued = task("queued-start", DownloadTaskStatus.QUEUED, "Queued episode")
        val startCalls = AtomicInteger()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(queued),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = { startCalls.incrementAndGet() },
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("شروع دانلود").assertExists().performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, startCalls.get()) }
    }

    @Test
    fun loadingStateIsShownBeforeRoomEmitsTheQueue() {
        composeRule.setContent {
            DownloadsScreen(
                tasks = emptyList(),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = true,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithText("در حال بارگذاری دانلودها…").assertExists()
    }

    @Test
    fun profileDownloadsRowOpensTheDownloadsDestination() {
        val calls = AtomicInteger()
        composeRule.setContent {
            ProfileScreen(
                episodeCount = 0,
                versionName = "test",
                versionCode = 1,
                onOpenSettings = {},
                onOpenDownloads = { calls.incrementAndGet() },
            )
        }
        composeRule.onNodeWithText("دانلودها").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, calls.get()) }
    }

    @Test
    fun downloadingTaskExposesPauseAction() {
        val downloading = task("downloading", DownloadTaskStatus.DOWNLOADING, "Downloading episode")
        val pauseCalls = AtomicInteger()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(downloading),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = { pauseCalls.incrementAndGet() },
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("توقف موقت دانلود").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, pauseCalls.get()) }
    }

    @Test
    fun failedTaskExposesRetryAction() {
        val failed = task("failed-retry", DownloadTaskStatus.FAILED, "Failed episode")
        val retryCalls = AtomicInteger()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(failed),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = { retryCalls.incrementAndGet() },
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("تلاش دوباره برای دانلود").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, retryCalls.get()) }
    }

    @Test
    fun interruptedTaskExposesResumeAction() {
        val interrupted = task("interrupted", DownloadTaskStatus.INTERRUPTED, "Interrupted episode")
        val resumeCalls = AtomicInteger()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(interrupted),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = { resumeCalls.incrementAndGet() },
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("ادامه دانلود").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, resumeCalls.get()) }
    }

    @Test
    fun queuedTaskPriorityActionsUseTheExactIdentityAndClampInScreenLayer() {
        val queued = task("priority", DownloadTaskStatus.QUEUED, "Priority episode")
        val changes = mutableListOf<Pair<com.auralis.app.data.download.DownloadIdentity, Int>>()
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(queued.copy(priority = 100)),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { identity, priority -> changes += identity to priority },
                onPlay = {},
                onAddToLibrary = {},
            )
        }
        composeRule.onNodeWithContentDescription("افزایش اولویت").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("کاهش اولویت").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(2, changes.size)
            assertEquals(com.auralis.app.data.download.DownloadIdentity("catalog:auralis", "priority"), changes[0].first)
            assertEquals(100, changes[0].second)
            assertEquals(99, changes[1].second)
        }
    }

    @Test
    fun unknownLengthDownloadShowsConnectingAndIndeterminateProgressWithoutFakePercent() {
        val downloading = task("unknown-length", DownloadTaskStatus.DOWNLOADING, "Unknown length episode")
            .copy(expectedSizeBytes = null, totalBytes = null, bytesDownloaded = 0L)
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(downloading),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }

        composeRule.onNodeWithText("در حال اتصال").assertExists()
        composeRule.onNodeWithText("حجم کل نامشخص").assertExists()
        composeRule.onNodeWithContentDescription("پیشرفت نامعین دانلود").assertExists()
        composeRule.onNodeWithText("0%").assertDoesNotExist()
    }

    @Test
    fun knownLengthDownloadShowsActualBytePercentage() {
        val downloading = task("known-length", DownloadTaskStatus.DOWNLOADING, "Known length episode")
            .copy(bytesDownloaded = 512L, totalBytes = 1_024L, expectedSizeBytes = 1_024L)
        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(downloading),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }

        composeRule.onNodeWithText("۵۰%").assertExists()
        composeRule.onAllNodesWithText("در حال دانلود").assertCountEquals(2)
    }


    @Test
    fun storageSummaryShowsActualBytesMissingRecordsAndPreservedUnknownFiles() {
        val completed = task("summary", DownloadTaskStatus.COMPLETED, "Summary episode")
        val missing = task("missing-summary", DownloadTaskStatus.COMPLETED, "Missing episode")
        val snapshot = DownloadStorageSnapshot(
            entries = mapOf(
                completed.identity() to DownloadFileUsage(
                    completedBytes = 2_048L,
                    partialBytes = 512L,
                    hasCompletedFile = true,
                ),
            ),
            untrackedFileCount = 1,
            untrackedBytes = 64L,
            missingCompletedCount = 1,
        )

        composeRule.setContent {
            DownloadsScreen(
                tasks = listOf(completed, missing),
                episodes = emptyList(),
                speeds = emptyMap(),
                isLoading = false,
                isOffline = false,
                storageSnapshot = snapshot,
                onBack = {},
                onPause = {},
                onResume = {},
                onRetry = {},
                onDelete = {},
                onPriorityChange = { _, _ -> },
                onPlay = {},
                onAddToLibrary = {},
            )
        }

        composeRule.onNodeWithText("فضای مصرف‌شده توسط دانلودها").assertExists()
        composeRule.onNodeWithText("2.6 KB").assertExists()
        composeRule.onNodeWithText("کامل: 2.0 KB").assertExists()
        composeRule.onNodeWithText("ناقص: 512 B").assertExists()
        composeRule.onNodeWithText("۱ رکورد تکمیل‌شده فایل متناظر ندارد.").assertExists()
        composeRule.onNodeWithText("۱ فایل ناشناخته (۶۴ B) شناسایی شد؛ برای جلوگیری از حذف اشتباه حفظ شده است.").assertExists()
    }

    private fun task(remoteId: String, status: String, title: String) = DownloadTaskEntity(
        sourceId = "catalog:auralis",
        remoteId = remoteId,
        title = title,
        podcastName = "Test podcast",
        description = "Description",
        durationMs = 60_000L,
        artworkUri = null,
        audioUrl = "https://example.com/$remoteId.mp3",
        expectedSizeBytes = 1_000L,
        expectedSha256 = null,
        status = status,
        bytesDownloaded = if (status == DownloadTaskStatus.COMPLETED) 1_000L else 250L,
        totalBytes = 1_000L,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )
}
