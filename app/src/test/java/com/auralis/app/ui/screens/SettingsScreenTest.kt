package com.auralis.app.ui.screens

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.auralis.app.data.download.DownloadSettings
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        var wifiOnly = true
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
            )
        }

        composeRule.onNodeWithText("دانلود همزمان").assertExists()
        composeRule.onNodeWithText("۳").performClick()
        composeRule.runOnIdle { assertEquals(3, concurrency.get()) }

        composeRule.onNode(hasText("فقط Wi-Fi").and(hasClickAction()), useUnmergedTree = true).performClick()
        composeRule.runOnIdle { assertFalse(wifiOnly) }

        composeRule.onNode(hasText("ادامه خودکار").and(hasClickAction()), useUnmergedTree = true).performClick()
        composeRule.runOnIdle { assertFalse(autoResume) }

        composeRule.onNodeWithContentDescription("حداقل فضای آزاد").assertExists()
        composeRule.runOnIdle { assertEquals(DownloadSettings().minimumFreeSpaceBytes, minimumFreeSpace) }
    }
}
