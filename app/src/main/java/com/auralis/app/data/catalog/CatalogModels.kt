package com.auralis.app.data.catalog

/**
 * A stable, catalog-owned topic. Category IDs are provider data, never derived
 * from display titles for schema v2.
 */
data class CatalogCategory(
    val id: String,
    val title: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val sortOrder: Int = 0,
)

/**
 * A podcast collection. The product UI calls this a "مجموعه" to distinguish it
 * from a music album; the established Kotlin name remains for compatibility.
 */
data class CatalogPodcast(
    val id: String,
    val title: String,
    val description: String,
    val coverUrl: String? = null,
    val isAiGenerated: Boolean = true,
    val episodeCount: Int = 0,
    /** Legacy v0/v1 single-category display field. */
    val category: String = "همه",
    /** Versioned API resource for loading this collection and its episodes. */
    val detailUrl: String? = null,
    /** Stable category IDs supplied by Catalog API v2. */
    val categoryIds: List<String> = emptyList(),
    /** Stable display ordering within category collections. */
    val sortOrder: Int = 0,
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
    /** Immutable media metadata supplied by versioned Catalog APIs. */
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    /** Optional editorial number, independent from the stable episode ID. */
    val episodeNumber: Int? = null,
    /** Explicit order in the collection; source array order is the fallback. */
    val sortOrder: Int = 0,
    /** Publisher-reviewed short editorial summary; absent on older catalog rows. */
    val summary: String? = null,
    /** Human-readable publisher/source label, not the stable source ID. */
    val sourceName: String? = null,
    /** BCP-47 content language tag when supplied by the publisher. */
    val language: String? = null,
)
