package com.auralis.app.data

/**
 * Selects resumable episodes without coupling playback history to Library or Downloads membership.
 *
 * A completed episode is excluded until playback starts again and clears lastCompletedAt.
 * Unknown durations remain eligible when a valid saved position exists.
 */
internal object ContinueListeningPolicy {
    fun select(episodes: List<Episode>, limit: Int = 10): List<Episode> {
        if (limit <= 0) return emptyList()

        return episodes.asSequence()
            .filter { episode ->
                episode.lastPlayedAt != null &&
                    episode.lastPositionMs > 0L &&
                    episode.lastCompletedAt == null &&
                    (episode.durationMs <= 0L || episode.lastPositionMs < episode.durationMs) &&
                    (episode.localUri != null || !episode.audioUrl.isNullOrBlank())
            }
            .distinctBy(Episode::id)
            .sortedWith(
                compareByDescending<Episode> { it.lastPlayedAt }
                    .thenBy { it.title.lowercase() },
            )
            .take(limit)
            .toList()
    }
}
