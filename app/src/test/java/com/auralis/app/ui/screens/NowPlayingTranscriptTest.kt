package com.auralis.app.ui.screens

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.auralis.app.data.Episode
import com.auralis.app.data.db.EpisodeTranscriptEntity
import com.auralis.app.data.db.EpisodeTranscriptLineEntity
import com.auralis.app.data.db.EpisodeTranscriptWithLines
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class NowPlayingTranscriptTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun transcriptPanelShowsPublisherMetadataAndSeekingLineCallsSeek() {
        var seekTarget: Long? = null
        val transcript = EpisodeTranscriptWithLines(
            transcript = EpisodeTranscriptEntity(
                episodeId = "episode-1",
                formatVersion = 1,
                source = "ناشر رسمی",
                language = "fa",
                isVerified = true,
                updatedAtEpochMs = 1L,
            ),
            lines = listOf(
                EpisodeTranscriptLineEntity("episode-1", 0, 1_000L, 2_000L, "خط نخست"),
                EpisodeTranscriptLineEntity("episode-1", 1, 2_000L, null, "خط دوم"),
            ),
        )

        composeRule.setContent {
            NowPlayingScreen(
                episode = Episode(id = "episode-1", title = "قسمت آزمایشی"),
                isPlaying = true,
                positionMs = 1_500L,
                durationMs = 10_000L,
                playbackSpeed = 1f,
                onSpeedChange = {},
                skipSilenceEnabled = false,
                onSkipSilenceChange = {},
                onPlayPause = {},
                onSeek = { seekTarget = it },
                onClose = {},
                transcript = transcript,
            )
        }

        composeRule.onNodeWithText("متن پیاده‌سازی‌شده").performClick()
        composeRule.onNodeWithText("ناشر رسمی • fa • نسخه 1").assertExists()
        composeRule.onNodeWithText("تأییدشده توسط مالک/ناشر").assertExists()
        composeRule.onNodeWithText("خط نخست").performClick()
        composeRule.runOnIdle { assertEquals(1_000L, seekTarget) }
    }
}
