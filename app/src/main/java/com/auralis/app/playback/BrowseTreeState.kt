package com.auralis.app.playback

import com.auralis.app.data.db.EpisodeEntity

/**
 * Snapshot of the Android Auto browse folders derived from the episode
 * table. PlaybackService compares consecutive snapshots and calls
 * `notifyChildrenChanged` only for folders whose visible content changed,
 * so connected controllers (Android Auto, system UI) refresh browse lists
 * without polling.
 */
internal data class BrowseTreeState(
    val libraryCount: Int,
    val downloadsCount: Int,
    val recentCount: Int,
    val signature: String,
) {
    companion object {
        fun from(episodes: List<EpisodeEntity>): BrowseTreeState {
            val library = episodes.filter { it.isInLibrary && (it.localUri != null || it.audioUrl != null) }
            val downloads = episodes.filter { it.localUri != null }
            val recent = episodes.filter {
                it.lastPlayedAt != null &&
                    (it.localUri != null || it.audioUrl != null) &&
                    (it.isInLibrary || it.localUri != null)
            }.take(50)
            fun sig(list: List<EpisodeEntity>): String =
                list.joinToString("|") { "${it.id}:${it.title}:${it.localUri}:${it.lastPlayedAt}" }
            return BrowseTreeState(
                libraryCount = library.size,
                downloadsCount = downloads.size,
                recentCount = recent.size,
                signature = sig(library) + "#" + sig(downloads) + "#" + sig(recent),
            )
        }
    }
}
