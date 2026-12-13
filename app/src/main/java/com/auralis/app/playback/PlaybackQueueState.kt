package com.auralis.app.playback

/**
 * Pure queue state for episode IDs. The currently playing episode is kept outside this list;
 * [upcomingEpisodeIds] contains only items that will play after the current item.
 *
 * The queue deliberately stores stable Episode IDs, never URIs or DownloadTask identities.
 */
data class PlaybackQueueState(
    val upcomingEpisodeIds: List<String> = emptyList(),
) {
    fun enqueue(episodeId: String, currentEpisodeId: String?): PlaybackQueueState {
        if (episodeId.isBlank() || episodeId == currentEpisodeId || episodeId in upcomingEpisodeIds) {
            return this
        }
        return copy(upcomingEpisodeIds = upcomingEpisodeIds + episodeId)
    }

    fun playNext(episodeId: String, currentEpisodeId: String?): PlaybackQueueState {
        if (episodeId.isBlank() || episodeId == currentEpisodeId) return this
        val withoutDuplicate = upcomingEpisodeIds.filterNot { it == episodeId }
        return copy(upcomingEpisodeIds = listOf(episodeId) + withoutDuplicate)
    }

    fun removeAt(index: Int): PlaybackQueueState {
        if (index !in upcomingEpisodeIds.indices) return this
        return copy(upcomingEpisodeIds = upcomingEpisodeIds.toMutableList().also { it.removeAt(index) })
    }

    fun move(fromIndex: Int, toIndex: Int): PlaybackQueueState {
        if (fromIndex !in upcomingEpisodeIds.indices || toIndex !in upcomingEpisodeIds.indices) return this
        if (fromIndex == toIndex) return this
        val reordered = upcomingEpisodeIds.toMutableList()
        val item = reordered.removeAt(fromIndex)
        reordered.add(toIndex, item)
        return copy(upcomingEpisodeIds = reordered)
    }

    fun advance(): Pair<String?, PlaybackQueueState> {
        val next = upcomingEpisodeIds.firstOrNull()
        return next to copy(upcomingEpisodeIds = upcomingEpisodeIds.drop(1))
    }

    fun normalize(currentEpisodeId: String?): PlaybackQueueState {
        val seen = mutableSetOf<String>()
        val normalized = upcomingEpisodeIds.filter { id ->
            id.isNotBlank() && id != currentEpisodeId && seen.add(id)
        }
        return if (normalized == upcomingEpisodeIds) this else copy(upcomingEpisodeIds = normalized)
    }

    companion object {
        fun fromPersisted(ids: List<String>, currentEpisodeId: String?): PlaybackQueueState =
            PlaybackQueueState(ids).normalize(currentEpisodeId)
    }
}

/**
 * Durable view of the active playlist. The current item is stored separately from upcoming IDs,
 * so service restoration never accidentally replays an item that has already advanced.
 */
data class PlaybackQueueSnapshot(
    val currentEpisodeId: String?,
    val upcomingEpisodeIds: List<String>,
) {
    fun normalized(): PlaybackQueueSnapshot {
        val current = currentEpisodeId?.takeIf(String::isNotBlank)
            ?: return PlaybackQueueSnapshot(null, emptyList())
        val upcoming = PlaybackQueueState(upcomingEpisodeIds)
            .normalize(current)
            .upcomingEpisodeIds
        return PlaybackQueueSnapshot(current, upcoming)
    }

    companion object {
        fun fromPlaylist(mediaIds: List<String?>, currentIndex: Int): PlaybackQueueSnapshot {
            val currentId = mediaIds.getOrNull(currentIndex)
            if (currentIndex !in mediaIds.indices || currentId.isNullOrBlank()) {
                return PlaybackQueueSnapshot(null, emptyList())
            }
            return PlaybackQueueSnapshot(
                currentEpisodeId = currentId,
                upcomingEpisodeIds = mediaIds.drop(currentIndex + 1).filterNotNull(),
            ).normalized()
        }
    }
}
