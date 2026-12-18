package com.auralis.app.data.download

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoDownloadPreferencesTest {
    private lateinit var context: Context
    private lateinit var preferences: AutoDownloadPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("auralis_auto_download_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
        preferences = AutoDownloadPreferences(context)
    }

    @Test
    fun automaticDownloadsAreDisabledOnFreshInstall() {
        assertFalse(preferences.enabled)
        assertTrue(preferences.wifiOnly)
        assertTrue(preferences.chargingOnly)
        assertTrue(preferences.selectedFeedIds.isEmpty())
        assertEquals(5, preferences.maxEpisodesPerRun)
        assertEquals(10, preferences.maxQueuedEpisodes)
        assertEquals(1024L * 1024L * 1024L, preferences.maxStorageBytes)
    }

    @Test
    fun feedSelectionAndLimitsPersistAndAreBounded() {
        preferences.setFeedSelected("feed-a", true)
        preferences.setFeedSelected("feed-b", true)
        preferences.setFeedSelected("feed-a", false)
        preferences.setEnabled(true)
        preferences.setWifiOnly(false)
        preferences.setChargingOnly(false)
        preferences.setMaxEpisodesPerRun(100)
        preferences.setMaxQueuedEpisodes(0)
        preferences.setMaxStorageBytes(Long.MAX_VALUE)

        val reread = AutoDownloadPreferences(context)
        assertTrue(reread.enabled)
        assertFalse(reread.wifiOnly)
        assertFalse(reread.chargingOnly)
        assertEquals(setOf("feed-b"), reread.selectedFeedIds)
        assertEquals(20, reread.maxEpisodesPerRun)
        assertEquals(1, reread.maxQueuedEpisodes)
        assertEquals(AutoDownloadPreferences.MAX_STORAGE, reread.maxStorageBytes)
    }
}
