package com.auralis.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PlaybackPreferencesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Same file name PlaybackPreferences uses; start every test from a clean store.
        context.getSharedPreferences("auralis_playback", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun skipSilenceDefaultsToEnabledForExistingInstallations() {
        assertEquals(true, PlaybackPreferences(context).skipSilenceEnabled.value)
    }

    @Test
    fun skipSilencePreferenceSurvivesRecreation() {
        PlaybackPreferences(context).setSkipSilenceEnabled(false)
        assertEquals(false, PlaybackPreferences(context).skipSilenceEnabled.value)
        PlaybackPreferences(context).setSkipSilenceEnabled(true)
        assertEquals(true, PlaybackPreferences(context).skipSilenceEnabled.value)
    }

    @Test
    fun voiceBoostDefaultsToDisabledForSafePlayback() {
        assertEquals(false, PlaybackPreferences(context).voiceBoostEnabled.value)
    }

    @Test
    fun voiceBoostPreferenceSurvivesRecreation() {
        PlaybackPreferences(context).setVoiceBoostEnabled(true)
        assertEquals(true, PlaybackPreferences(context).voiceBoostEnabled.value)
        assertEquals(true, PlaybackPreferences(context).voiceBoostEnabled.value)
        PlaybackPreferences(context).setVoiceBoostEnabled(false)
        assertEquals(false, PlaybackPreferences(context).voiceBoostEnabled.value)
    }

    @Test
    fun defaultSpeedIsOne() {
        assertEquals(1.0f, PlaybackPreferences(context).speed.value, 0.0001f)
    }

    @Test
    fun speedSurvivesRecreation() {
        PlaybackPreferences(context).setSpeed(1.5f)
        // A brand-new instance simulates the app being reopened.
        assertEquals(1.5f, PlaybackPreferences(context).speed.value, 0.0001f)
    }

    @Test
    fun setSpeedClampsToSupportedRange() {
        val prefs = PlaybackPreferences(context)
        prefs.setSpeed(0.1f)
        assertEquals(0.5f, prefs.speed.value, 0.0001f)
        prefs.setSpeed(9f)
        assertEquals(2.0f, prefs.speed.value, 0.0001f)
        // The clamped value is what gets persisted, not the raw input.
        assertEquals(2.0f, PlaybackPreferences(context).speed.value, 0.0001f)
    }

    @Test
    fun outOfRangeStoredValueFallsBackToNormalSpeed() {
        context.getSharedPreferences("auralis_playback", Context.MODE_PRIVATE)
            .edit().putFloat("playback_speed", 5f).commit()
        assertEquals(1.0f, PlaybackPreferences(context).speed.value, 0.0001f)
    }

    @Test
    fun podcastSpeedsAreIndependentAndFallBackToGlobalSpeed() {
        val prefs = PlaybackPreferences(context)
        prefs.setSpeed(1.25f)
        prefs.setSpeedForPodcast("show-a", 1.5f)
        assertEquals(1.5f, prefs.speedForPodcast("show-a"), 0.0001f)
        assertEquals(1.25f, prefs.speedForPodcast("show-b"), 0.0001f)
        prefs.setSpeedForPodcast("show-b", 0.75f)
        assertEquals(1.5f, prefs.speedForPodcast("show-a"), 0.0001f)
        assertEquals(0.75f, prefs.speedForPodcast("show-b"), 0.0001f)
    }

    @Test
    fun podcastSpeedSurvivesPreferencesRecreation() {
        PlaybackPreferences(context).setSpeedForPodcast("show-a", 1.75f)
        val reopened = PlaybackPreferences(context)
        assertEquals(1.75f, reopened.speedForPodcast("show-a"), 0.0001f)
        assertEquals(1.0f, reopened.speedForPodcast("show-b"), 0.0001f)
    }

    @Test
    fun seekIntervalsDefaultToFifteenSecondsAndSurviveRecreation() {
        val prefs = PlaybackPreferences(context)
        assertEquals(15, prefs.seekBackSeconds.value)
        assertEquals(15, prefs.seekForwardSeconds.value)
        prefs.setSeekIntervals(5, 30)
        val reopened = PlaybackPreferences(context)
        assertEquals(5, reopened.seekBackSeconds.value)
        assertEquals(30, reopened.seekForwardSeconds.value)
    }

    @Test
    fun invalidSeekIntervalsFallBackToFifteenSeconds() {
        context.getSharedPreferences("auralis_playback", Context.MODE_PRIVATE).edit()
            .putInt("seek_back_seconds", 0)
            .putInt("seek_forward_seconds", 999)
            .commit()
        val prefs = PlaybackPreferences(context)
        assertEquals(15, prefs.seekBackSeconds.value)
        assertEquals(15, prefs.seekForwardSeconds.value)
    }

    @Test
    fun invalidPodcastSpeedFallsBackToOneX() {
        context.getSharedPreferences("auralis_playback", Context.MODE_PRIVATE)
            .edit().putFloat("podcast_speed_show-a", Float.NaN).commit()
        assertEquals(1.0f, PlaybackPreferences(context).speedForPodcast("show-a"), 0.0001f)
    }
}
