package com.auralis.app.data.catalog

/**
 * Phase 3 — hosted catalog models (offline-first: stream or download later).
 */
data class CatalogPodcast(
    val id: String,
    val title: String,
    val description: String,
    val coverUrl: String? = null,
    val isAiGenerated: Boolean = true,
    val episodeCount: Int = 0,
    /** Used by Explore filter chips (e.g. فلسفه، علم). */
    val category: String = "همه",
    /** Versioned API v1 resource for loading this podcast and its episodes. */
    val detailUrl: String? = null,
)

data class CatalogEpisode(
    val id: String,
    val podcastId: String,
    val title: String,
    val description: String = "",
    val audioUrl: String,
    val durationMs: Long = 0L,
    val publishedAtEpochMs: Long = 0L,
    val isAiGenerated: Boolean = true,
    /** Immutable media metadata supplied by Catalog API v1. */
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
)
