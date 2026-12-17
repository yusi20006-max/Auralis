package com.auralis.app.data.download

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DownloadSettings(
    val maxConcurrentDownloads: Int = 1,
    val wifiOnly: Boolean = false,
    val autoResume: Boolean = true,
    val minimumFreeSpaceBytes: Long = 128L * 1024L * 1024L,
    val autoDeleteEnabled: Boolean = false,
    val autoDeleteRetentionDays: Int = 7,
)

/** User-owned download policy persisted across app restarts. */
class DownloadPreferences internal constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<DownloadSettings> = _settings.asStateFlow()
    val current: DownloadSettings get() = _settings.value

    fun setMaxConcurrentDownloads(value: Int) = update(
        current.copy(maxConcurrentDownloads = value.coerceIn(MIN_CONCURRENCY, MAX_CONCURRENCY)),
    )

    fun setWifiOnly(value: Boolean) = update(current.copy(wifiOnly = value))

    fun setAutoResume(value: Boolean) = update(current.copy(autoResume = value))

    fun setAutoDeleteEnabled(value: Boolean) = update(current.copy(autoDeleteEnabled = value))

    fun setAutoDeleteRetentionDays(value: Int) = update(
        current.copy(autoDeleteRetentionDays = value.coerceIn(MIN_AUTO_DELETE_DAYS, MAX_AUTO_DELETE_DAYS)),
    )

    fun setMinimumFreeSpaceBytes(value: Long) = update(
        current.copy(minimumFreeSpaceBytes = value.coerceIn(MIN_FREE_SPACE_BYTES, MAX_FREE_SPACE_BYTES)),
    )

    private fun update(settings: DownloadSettings) {
        _settings.value = settings
        prefs.edit()
            .putInt(KEY_CONCURRENCY, settings.maxConcurrentDownloads)
            .putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            .putBoolean(KEY_AUTO_RESUME, settings.autoResume)
            .putLong(KEY_MIN_FREE_SPACE, settings.minimumFreeSpaceBytes)
            .putBoolean(KEY_AUTO_DELETE_ENABLED, settings.autoDeleteEnabled)
            .putInt(KEY_AUTO_DELETE_RETENTION_DAYS, settings.autoDeleteRetentionDays)
            .apply()
    }

    private fun readSettings() = DownloadSettings(
        maxConcurrentDownloads = prefs.getInt(KEY_CONCURRENCY, 1).coerceIn(MIN_CONCURRENCY, MAX_CONCURRENCY),
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false),
        autoResume = prefs.getBoolean(KEY_AUTO_RESUME, true),
        minimumFreeSpaceBytes = prefs.getLong(KEY_MIN_FREE_SPACE, DEFAULT_MIN_FREE_SPACE)
            .coerceIn(MIN_FREE_SPACE_BYTES, MAX_FREE_SPACE_BYTES),
        autoDeleteEnabled = prefs.getBoolean(KEY_AUTO_DELETE_ENABLED, false),
        autoDeleteRetentionDays = prefs.getInt(KEY_AUTO_DELETE_RETENTION_DAYS, 7)
            .coerceIn(MIN_AUTO_DELETE_DAYS, MAX_AUTO_DELETE_DAYS),
    )

    companion object {
        private const val PREFS_NAME = "auralis_download_preferences"
        private const val KEY_CONCURRENCY = "max_concurrent_downloads"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_AUTO_RESUME = "auto_resume"
        private const val KEY_MIN_FREE_SPACE = "minimum_free_space_bytes"
        private const val KEY_AUTO_DELETE_ENABLED = "auto_delete_enabled"
        private const val KEY_AUTO_DELETE_RETENTION_DAYS = "auto_delete_retention_days"

        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 3
        const val MIN_FREE_SPACE_BYTES = 64L * 1024L * 1024L
        const val MAX_FREE_SPACE_BYTES = 4L * 1024L * 1024L * 1024L
        const val DEFAULT_MIN_FREE_SPACE = 128L * 1024L * 1024L
        const val MIN_AUTO_DELETE_DAYS = 1
        const val MAX_AUTO_DELETE_DAYS = 30

        @Volatile
        private var instance: DownloadPreferences? = null

        fun get(context: Context): DownloadPreferences =
            instance ?: synchronized(this) {
                instance ?: DownloadPreferences(context).also { instance = it }
            }
    }
}
