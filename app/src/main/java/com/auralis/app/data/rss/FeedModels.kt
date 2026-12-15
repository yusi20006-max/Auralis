package com.auralis.app.data.rss

data class ParsedFeed(
    val title: String,
    val description: String,
    val imageUrl: String?,
    val episodes: List<ParsedFeedEpisode>,
)

data class ParsedFeedEpisode(
    val remoteId: String?,
    val title: String,
    val description: String,
    val audioUrl: String?,
    val durationMs: Long,
    val imageUrl: String?,
    val publishedAt: String?,
)

data class FeedHttpResponse(
    val statusCode: Int,
    val body: String?,
    val etag: String?,
    val lastModified: String?,
)

sealed class FeedException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl : FeedException("Only public HTTPS feed URLs are supported.")
    class HttpStatus(val status: Int) : FeedException("Feed server returned HTTP $status.")
    class TooLarge : FeedException("Feed response exceeds the 2 MiB limit.")
    class InvalidDocument(cause: Throwable? = null) : FeedException("Feed is not valid RSS or Atom.", cause)
    class UnsafeDestination : FeedException("Feed URL resolves to a non-public network address.")
}
