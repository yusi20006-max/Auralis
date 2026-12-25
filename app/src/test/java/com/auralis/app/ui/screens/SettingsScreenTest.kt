package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.download.DownloadSettings
import com.auralis.app.data.Episode
import com.auralis.app.ui.theme.AuralisThemeMode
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
@Config(sdk = [34], qualifiers = "fa")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun voiceBoostIsVisibleAsAnExperimentalSetting() {
        composeRule.setContent {
            SettingsScreen(
                playbackSpeed = 1f,
                onSpeedChange = {},
                onBack = {},
                versionName = "test",
                versionCode = 1,
                downloadSettings = DownloadSettings(),
                onConcurrencyChange = {},
                onWifiOnlyChange = {},
                onAutoResumeChange = {},
                onMinimumFreeSpaceChange = {},
                onOpenLicenses = {},
                onExportBackup = {},
                onImportBackup = {},
                backupPreview = null,
                onRestoreBackup = {},
                onDismissBackupPreview = {},
                backupBusy = false,
                voiceBoostAvailable = true,
            )
        }

        composeRule.onNodeWithText("تقویت وضوح گفتار (آزمایشی)").performScrollTo().assertExists()
        composeRule.onNodeWithText("فقط در نسخه آزمایشی فعال است؛ نتیجه به دستگاه و نوع صدا بستگی دارد.")
            .performScrollTo().assertExists()
    }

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
        composeRule.onAllNodesWithText("۳")[0].performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(3, concurrency.get()) }

        composeRule.onNodeWithContentDescription("فقط Wi-Fi").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(wifiOnly) }

        composeRule.onNodeWithContentDescription("ادامه خودکار").performScrollTo().performClick()
        composeRule.runOnIdle { assertFalse(autoResume) }

        composeRule.onNodeWithContentDescription("حداقل فضای آزاد").performScrollTo().assertExists()
        composeRule.runOnIdle { assertEquals(DownloadSettings().minimumFreeSpaceBytes, minimumFreeSpace) }
    }

    @Test
    fun appearanceSettingsExposeSystemLightDarkAndPersistSelectionCallback() {
        var selectedMode = AuralisThemeMode.SYSTEM
        composeRule.setContent {
            SettingsScreen(
                playbackSpeed = 1f,
                onSpeedChange = {},
                onBack = {},
                versionName = "test",
                versionCode = 1,
                downloadSettings = DownloadSettings(),
                onConcurrencyChange = {},
                onWifiOnlyChange = {},
                onAutoResumeChange = {},
                onMinimumFreeSpaceChange = {},
                onOpenLicenses = {},
                onExportBackup = {},
                onImportBackup = {},
                backupPreview = null,
                onRestoreBackup = {},
                onDismissBackupPreview = {},
                backupBusy = false,
                themeMode = selectedMode,
                onThemeModeChange = { selectedMode = it },
            )
        }

        composeRule.onNodeWithText("روشن").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(AuralisThemeMode.LIGHT, selectedMode) }
        composeRule.onNodeWithText("تیره").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(AuralisThemeMode.DARK, selectedMode) }
        composeRule.onNodeWithText("پیروی از سیستم").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(AuralisThemeMode.SYSTEM, selectedMode) }
    }

    @Test
    fun autoDeleteIsOptInRetentionAndPerEpisodeKeepAreExposed() {
        var enabled = false
        var retentionDays = 7
        var excluded = false
        composeRule.setContent {
            SettingsScreen(
                playbackSpeed = 1f,
                onSpeedChange = {},
                onBack = {},
                versionName = "test",
                versionCode = 1,
                downloadSettings = DownloadSettings(),
                onConcurrencyChange = {},
                onWifiOnlyChange = {},
                onAutoResumeChange = {},
                onMinimumFreeSpaceChange = {},
                onOpenLicenses = {},
                onExportBackup = {},
                onImportBackup = {},
                backupPreview = null,
                onRestoreBackup = {},
                onDismissBackupPreview = {},
                backupBusy = false,
                autoDeleteEnabled = enabled,
                onAutoDeleteEnabledChange = { enabled = it },
                autoDeleteRetentionDays = retentionDays,
                onAutoDeleteRetentionDaysChange = { retentionDays = it },
                autoDeleteEpisodes = listOf(
                    Episode(
                        id = "episode-keep",
                        title = "Keep me",
                        lastCompletedAt = 1L,
                    ),
                ),
                autoDeleteCandidateCount = 1,
                onAutoDeleteExcludeChange = { id, value ->
                    if (id == "episode-keep") excluded = value
                },
            )
        }

        composeRule.onNodeWithContentDescription("فعال‌سازی حذف خودکار")
            .performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(enabled) }

        composeRule.onNodeWithText("۱۴").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(14, retentionDays) }

        composeRule.onNodeWithContentDescription("Keep me")
            .performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(excluded) }
    }
}
