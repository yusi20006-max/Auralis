package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.download.DownloadSettings
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun downloadSettingsExposeConcurrencyNetworkResumeAndStorageControls() {
        val concurrency = AtomicInteger(1)
        var wifiOnly = false
        var autoResume = true
        var minimumFreeSpace = DownloadSettings().minimumFreeSpaceBytes

        composeRule.setContent {
            SettingsScreen(
                playbackSpeed = 1f,
                onSpeedChange = {},
                onBack = {},
                versionName = "test",
                versionCode = 1,
                downloadSettings = DownloadSettings(),
                onConcurrencyChange = { concurrency.set(it) },
                onWifiOnlyChange = { wifiOnly = it },
                onAutoResumeChange = { autoResume = it },
                onMinimumFreeSpaceChange = { minimumFreeSpace = it },
                onOpenLicenses = {},
                onExportBackup = {},
                onImportBackup = {},
                backupPreview = null,
                onRestoreBackup = {},
                onDismissBackupPreview = {},
                backupBusy = false,
            )
        }

        composeRule.onNodeWithText("دانلود همزمان").assertExists()
        composeRule.onNodeWithText("در حالت خاموش، داده همراه مجاز است و ممکن است هزینه داشته باشد")
            .assertExists()
        composeRule.onNodeWithText("۳").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(3, concurrency.get()) }

        composeRule.onNodeWithContentDescription("فقط Wi-Fi").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(wifiOnly) }

        composeRule.onNodeWithContentDescription("ادامه خودکار").performScrollTo().performClick()
        composeRule.runOnIdle { assertFalse(autoResume) }

        composeRule.onNodeWithContentDescription("حداقل فضای آزاد").performScrollTo().assertExists()
        composeRule.runOnIdle { assertEquals(DownloadSettings().minimumFreeSpaceBytes, minimumFreeSpace) }
    }
}
