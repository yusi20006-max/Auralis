package com.auralis.app.data.rss

import android.content.Context
import com.auralis.app.data.Episode
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeDao
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.db.FeedSubscriptionDao
import com.auralis.app.data.db.FeedSubscriptionEntity
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class FeedSubscriptionRepository(
    private val subscriptions: FeedSubscriptionDao,
    private val episodes: EpisodeDao,
    private val http: FeedHttpClient = OkHttpFeedHttpClient(),
) {
    constructor(context: Context) : this(
        AuralisDatabase.get(context).feedSubscriptionDao(),
        AuralisDatabase.get(context).episodeDao(),
    )

    fun observeSubscriptions(): Flow<List<FeedSubscriptionEntity>> = subscriptions.observeAll()

    fun observeEpisodes(feedId: String): Flow<List<Episode>> =
        episodes.observeAll().map { rows ->
            rows.filter { it.sourceId == sourceId(feedId) }.map { it.toEpisode() }
        }

    suspend fun addFeed(rawUrl: String): FeedSubscriptionEntity = withContext(Dispatchers.IO) {
        val url = FeedUrlPolicy.requirePublicHttps(rawUrl)
        val existing = subscriptions.getByUrl(url)
        if (existing != null) {
            refresh(existing.id)
            return@withContext subscriptions.getById(existing.id) ?: existing
        }
        val response = http.fetch(url, null, null)
        if (response.statusCode !in 200..299) throw FeedException.HttpStatus(response.statusCode)
        val parsed = FeedParser.parse(response.body ?: throw FeedException.InvalidDocument())
        val playableItems = validatedEpisodes(parsed.episodes)
        if (playableItems.isEmpty()) throw FeedException.NoPlayableEpisodes()
        val now = System.currentTimeMillis()
        val entity = FeedSubscriptionEntity(
            id = UUID.randomUUID().toString(),
            url = url,
            title = parsed.title,
            description = parsed.description,
            artworkUrl = parsed.imageUrl?.let(::safeMediaUrl),
            etag = response.etag,
            lastModified = response.lastModified,
            lastFetchedAt = now,
            lastError = null,
            createdAt = now,
        )
        subscriptions.insert(entity)
        persistEpisodes(entity, playableItems)
        entity
    }

    suspend fun refresh(feedId: String): FeedSubscriptionEntity = withContext(Dispatchers.IO) {
        val current = subscriptions.getById(feedId) ?: error("Subscription not found")
        try {
            val response = http.fetch(current.url, current.etag, current.lastModified)
            if (response.statusCode == 304) {
                val updated = current.copy(lastFetchedAt = System.currentTimeMillis(), lastError = null)
                subscriptions.update(updated)
                return@withContext updated
            }
            if (response.statusCode !in 200..299) throw FeedException.HttpStatus(response.statusCode)
            val parsed = FeedParser.parse(response.body ?: throw FeedException.InvalidDocument())
            val playableItems = validatedEpisodes(parsed.episodes)
            if (playableItems.isEmpty()) throw FeedException.NoPlayableEpisodes()
            persistEpisodes(current, playableItems)
            val updated = current.copy(
                title = parsed.title,
                description = parsed.description,
                artworkUrl = parsed.imageUrl?.let(::safeMediaUrl) ?: current.artworkUrl,
                etag = response.etag,
                lastModified = response.lastModified,
                lastFetchedAt = System.currentTimeMillis(),
                lastError = null,
            )
            subscriptions.update(updated)
            updated
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            subscriptions.update(current.copy(lastError = failure.message ?: "Refresh failed"))
            throw failure
        }
    }

    suspend fun removeSubscription(feedId: String) = withContext(Dispatchers.IO) {
        // Keep episode rows: listening history and downloaded files are independent of the feed.
        subscriptions.delete(feedId)
    }

    private fun validatedEpisodes(items: List<ParsedFeedEpisode>): List<Pair<ParsedFeedEpisode, String>> =
        items.mapNotNull { item ->
            val rawUrl = item.audioUrl ?: return@mapNotNull null
            val audioUrl = try {
                FeedUrlPolicy.requirePublicHttps(rawUrl)
            } catch (failure: FeedException.NetworkUnavailable) {
                throw failure
            } catch (_: FeedException) {
                return@mapNotNull null
            }
            item to audioUrl
        }

    private suspend fun persistEpisodes(
        feed: FeedSubscriptionEntity,
        items: List<Pair<ParsedFeedEpisode, String>>,
    ) {
        val source = sourceId(feed.id)
        items.forEach { (item, audioUrl) ->
            val remoteId = item.remoteId?.takeIf { it.isNotBlank() } ?: audioUrl
            val existing = episodes.getBySourceAndRemoteId(source, remoteId)
            val episodeId = existing?.id ?: "rss-" + sha256(feed.id + "|" + remoteId).take(32)
            episodes.upsert(
                EpisodeEntity(
                    id = episodeId,
                    title = item.title.ifBlank { "اپیزود بدون عنوان" },
                    podcastName = feed.title,
                    description = item.description,
                    durationMs = item.durationMs,
                    artworkUri = item.imageUrl?.let(::safeMediaUrl) ?: feed.artworkUrl,
                    localUri = existing?.localUri,
                    remoteId = remoteId,
                    audioUrl = audioUrl,
                    isAiGenerated = false,
                    lastPositionMs = existing?.lastPositionMs ?: 0L,
                    lastPlayedAt = existing?.lastPlayedAt,
                    sourceId = source,
                    podcastId = source,
                    isInLibrary = existing?.isInLibrary ?: false,
                    chaptersJson = existing?.chaptersJson,
                ),
            )
        }
    }

    private fun safeMediaUrl(raw: String): String? =
        runCatching { FeedUrlPolicy.requirePublicHttps(raw) }.getOrNull()

    private fun sourceId(feedId: String) = "rss:$feedId"

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
