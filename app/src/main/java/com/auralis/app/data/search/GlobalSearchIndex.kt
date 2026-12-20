package com.auralis.app.data.search

import com.auralis.app.data.Episode
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.DownloadTaskEntity
import java.util.Locale

data class GlobalSearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceLabels: List<String>,
    val episode: Episode? = null,
    val podcast: CatalogPodcast? = null,
    val catalogEpisode: CatalogEpisode? = null,
) {
    val isActionable: Boolean get() = episode != null || podcast != null || catalogEpisode != null
}

object GlobalSearchIndex {
    fun normalize(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace('ۀ', 'ه')
        .replace('\u0640', ' ')
        .replace('\u200c', ' ')
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun search(
        query: String,
        catalogPodcasts: List<CatalogPodcast>,
        catalogEpisodes: List<CatalogEpisode>,
        playableEpisodes: List<Episode>,
        downloadTasks: List<DownloadTaskEntity>,
    ): List<GlobalSearchResult> {
        val normalizedQuery = normalize(query)
        if (normalizedQuery.isBlank()) return emptyList()
        fun matches(vararg values: String?): Boolean =
            values.any { !it.isNullOrBlank() && normalize(it).contains(normalizedQuery) }

        val results = linkedMapOf<String, GlobalSearchResult>()
        fun add(result: GlobalSearchResult) {
            val current = results[result.id]
            results[result.id] = if (current == null) result else current.copy(
                sourceLabels = (current.sourceLabels + result.sourceLabels).distinct(),
                episode = current.episode ?: result.episode,
                podcast = current.podcast ?: result.podcast,
                catalogEpisode = current.catalogEpisode ?: result.catalogEpisode,
            )
        }

        catalogPodcasts.forEach { podcast ->
            if (matches(podcast.title, podcast.description)) {
                add(GlobalSearchResult(
                    id = "podcast:" + podcast.id,
                    title = podcast.title,
                    subtitle = podcast.description,
                    sourceLabels = listOf("کاتالوگ"),
                    podcast = podcast,
                ))
            }
        }
        catalogEpisodes.forEach { episode ->
            val podcast = catalogPodcasts.firstOrNull { it.id == episode.podcastId }
            if (matches(episode.title, episode.description, podcast?.title)) {
                add(GlobalSearchResult(
                    id = "remote:" + CatalogConfig.SOURCE_ID + ":" + episode.id,
                    title = episode.title,
                    subtitle = podcast?.title ?: "قسمت کاتالوگ",
                    sourceLabels = listOf("کاتالوگ"),
                    podcast = podcast,
                    catalogEpisode = episode,
                ))
            }
        }
        playableEpisodes.forEach { episode ->
            if (matches(episode.title, episode.podcastName, episode.description)) {
                val id = remoteKey(episode.sourceId, episode.remoteId) ?: "local:" + episode.id
                add(GlobalSearchResult(
                    id = id,
                    title = episode.title,
                    subtitle = episode.podcastName,
                    sourceLabels = listOf(if (episode.isInLibrary) "کتابخانه" else "فایل محلی"),
                    episode = episode,
                ))
            }
        }
        downloadTasks.filterNot { it.sourceId.startsWith("rss:") }.forEach { task ->
            if (matches(task.title, task.podcastName, task.description)) {
                val id = "remote:" + task.sourceId + ":" + task.remoteId
                add(GlobalSearchResult(
                    id = id,
                    title = task.title,
                    subtitle = task.podcastName,
                    sourceLabels = listOf("دانلودها"),
                    episode = playableEpisodes.firstOrNull {
                        it.sourceId == task.sourceId && it.remoteId == task.remoteId
                    },
                ))
            }
        }
        return results.values.toList()
    }

    private fun remoteKey(sourceId: String?, remoteId: String?): String? {
        if (sourceId.isNullOrBlank() || remoteId.isNullOrBlank()) return null
        return "remote:" + sourceId + ":" + remoteId
    }
}
