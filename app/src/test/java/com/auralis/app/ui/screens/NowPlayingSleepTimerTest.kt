package com.auralis.app.ui.screens

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.auralis.app.data.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class NowPlayingSleepTimerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun customSleepTimerAcceptsPersianDigitsAndStartsRequestedDuration() {
        var selectedDurationMs: Long? = null

        composeRule.setContent {
            NowPlayingScreen(
                episode = Episode(id = "episode-1", title = "قسمت آزمایشی"),
                isPlaying = true,
                positionMs = 0L,
                durationMs = 10 * 60_000L,
                playbackSpeed = 1f,
                onSpeedChange = {},
                skipSilenceEnabled = false,
                onSkipSilenceChange = {},
                onSleepTimerDuration = { selectedDurationMs = it },
                onPlayPause = {},
                onSeek = {},
                onClose = {},
            )
        }

        composeRule.onNodeWithContentDescription("تنظیم تایمر خواب").performClick()
        composeRule.onNodeWithTag("customSleepTimerInput", useUnmergedTree = true).performTextInput("۹۰")
        composeRule.onNodeWithText("شروع تایمر دلخواه").performClick()

        composeRule.runOnIdle {
            assertEquals(5_400_000L, selectedDurationMs)
        }
    }

    @Test
    fun invalidCustomSleepTimerShowsErrorAndDoesNotStartTimer() {
        var selectedDurationMs: Long? = null

        composeRule.setContent {
            NowPlayingScreen(
                episode = Episode(id = "episode-1", title = "قسمت آزمایشی"),
                isPlaying = true,
                positionMs = 0L,
                durationMs = 10 * 60_000L,
                playbackSpeed = 1f,
                onSpeedChange = {},
                skipSilenceEnabled = false,
                onSkipSilenceChange = {},
                onSleepTimerDuration = { selectedDurationMs = it },
                onPlayPause = {},
                onSeek = {},
                onClose = {},
            )
        }

        composeRule.onNodeWithContentDescription("تنظیم تایمر خواب").performClick()
        composeRule.onNodeWithTag("customSleepTimerInput").performTextInput("۰")
        composeRule.onNodeWithText("شروع تایمر دلخواه").performClick()
        composeRule.onNodeWithText("عدد صحیح بین ۱ تا ۱۴۴۰ دقیقه وارد کنید.").assertExists()

        composeRule.runOnIdle {
            assertNull(selectedDurationMs)
        }
    }
}
