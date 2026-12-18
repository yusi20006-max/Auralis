package com.auralis.app.data.download

import android.content.Context

/** Opt-in policy for RSS/Atom automatic downloads. Manual downloads never consult this policy. */
class AutoDownloadPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, false)
    val wifiOnly: Boolean get() = prefs.getBoolean(KEY_WIFI_ONLY, true)
    val chargingOnly: Boolean get() = prefs.getBoolean(KEY_CHARGING_ONLY, true)
    val selectedFeedIds: Set<String> get() = prefs.getStringSet(KEY_FEEDS, emptySet()).orEmpty().toSet()
    val maxEpisodesPerRun: Int get() = prefs.getInt(KEY_MAX_EPISODES, DEFAULT_MAX_EPISODES).coerceIn(1, 20)
    val maxQueuedEpisodes: Int get() = prefs.getInt(KEY_MAX_QUEUED, DEFAULT_MAX_QUEUED).coerceIn(1, 50)
    val maxStorageBytes: Long get() = prefs.getLong(KEY_MAX_STORAGE, DEFAULT_MAX_STORAGE).coerceIn(MIN_STORAGE, MAX_STORAGE)

    fun setEnabled(value: Boolean) { prefs.edit().putBoolean(KEY_ENABLED, value).apply() }
    fun setWifiOnly(value: Boolean) { prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply() }
    fun setChargingOnly(value: Boolean) { prefs.edit().putBoolean(KEY_CHARGING_ONLY, value).apply() }

    fun setFeedSelected(feedId: String, selected: Boolean) {
        val next = selectedFeedIds.toMutableSet()
        if (selected) next.add(feedId) else next.remove(feedId)
        prefs.edit().putStringSet(KEY_FEEDS, next).apply()
    }

    fun setMaxEpisodesPerRun(value: Int) {
        prefs.edit().putInt(KEY_MAX_EPISODES, value.coerceIn(1, 20)).apply()
    }

    fun setMaxQueuedEpisodes(value: Int) {
        prefs.edit().putInt(KEY_MAX_QUEUED, value.coerceIn(1, 50)).apply()
    }

    fun setMaxStorageBytes(value: Long) {
        prefs.edit().putLong(KEY_MAX_STORAGE, value.coerceIn(MIN_STORAGE, MAX_STORAGE)).apply()
    }

    companion object {
        private const val PREFS_NAME = "auralis_auto_download_preferences"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_CHARGING_ONLY = "charging_only"
        private const val KEY_FEEDS = "selected_feed_ids"
        private const val KEY_MAX_EPISODES = "max_episodes_per_run"
        private const val KEY_MAX_QUEUED = "max_queued_episodes"
        private const val KEY_MAX_STORAGE = "max_storage_bytes"
        const val DEFAULT_MAX_EPISODES = 5
        const val DEFAULT_MAX_QUEUED = 10
        const val DEFAULT_MAX_STORAGE = 1024L * 1024L * 1024L
        const val MIN_STORAGE = 128L * 1024L * 1024L
        const val MAX_STORAGE = 10L * 1024L * 1024L * 1024L
    }
}
