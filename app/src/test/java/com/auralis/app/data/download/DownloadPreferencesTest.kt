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
class DownloadPreferencesTest {
    private lateinit var context: Context
    private lateinit var preferences: DownloadPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("auralis_download_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        preferences = DownloadPreferences(context)
    }

    @Test
    fun freshInstallAllowsMobileDataByDefault() {
        assertFalse(preferences.current.wifiOnly)
        val persisted = context.getSharedPreferences("auralis_download_preferences", Context.MODE_PRIVATE)
        assertFalse(persisted.contains("wifi_only"))
    }

    @Test
    fun concurrencyIsClampedToOneThroughThreeAndPersisted() {
        preferences.setMaxConcurrentDownloads(0)
        assertEquals(1, preferences.current.maxConcurrentDownloads)

        preferences.setMaxConcurrentDownloads(9)
        assertEquals(3, preferences.current.maxConcurrentDownloads)

        val persisted = context.getSharedPreferences("auralis_download_preferences", Context.MODE_PRIVATE)
        assertEquals(3, persisted.getInt("max_concurrent_downloads", 0))
    }

    @Test
    fun networkAndAutoResumePoliciesPersistAcrossPreferenceReads() {
        preferences.setWifiOnly(true)
        preferences.setAutoResume(false)

        val persisted = context.getSharedPreferences("auralis_download_preferences", Context.MODE_PRIVATE)
        assertTrue(persisted.getBoolean("wifi_only", false))
        assertFalse(persisted.getBoolean("auto_resume", true))
        assertTrue(preferences.current.wifiOnly)
        assertFalse(preferences.current.autoResume)
        val reread = DownloadPreferences(context)
        assertTrue(reread.current.wifiOnly)
        assertFalse(reread.current.autoResume)
    }

    @Test
    fun automaticDeletionIsOptInAndRetentionIsBoundedAndPersisted() {
        assertFalse(preferences.current.autoDeleteEnabled)
        assertEquals(7, preferences.current.autoDeleteRetentionDays)

        preferences.setAutoDeleteEnabled(true)
        preferences.setAutoDeleteRetentionDays(0)
        assertTrue(preferences.current.autoDeleteEnabled)
        assertEquals(DownloadPreferences.MIN_AUTO_DELETE_DAYS, preferences.current.autoDeleteRetentionDays)

        preferences.setAutoDeleteRetentionDays(90)
        assertEquals(DownloadPreferences.MAX_AUTO_DELETE_DAYS, preferences.current.autoDeleteRetentionDays)
        val reread = DownloadPreferences(context)
        assertTrue(reread.current.autoDeleteEnabled)
        assertEquals(DownloadPreferences.MAX_AUTO_DELETE_DAYS, reread.current.autoDeleteRetentionDays)
    }

    @Test
    fun minimumFreeSpaceIsBoundedAndPersisted() {
        preferences.setMinimumFreeSpaceBytes(1L)
        assertEquals(
            DownloadPreferences.MIN_FREE_SPACE_BYTES,
            preferences.current.minimumFreeSpaceBytes,
        )

        preferences.setMinimumFreeSpaceBytes(Long.MAX_VALUE)
        assertEquals(
            DownloadPreferences.MAX_FREE_SPACE_BYTES,
            preferences.current.minimumFreeSpaceBytes,
        )
    }
}
