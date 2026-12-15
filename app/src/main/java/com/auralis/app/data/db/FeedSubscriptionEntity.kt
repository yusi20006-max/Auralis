package com.auralis.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "feed_subscriptions",
    indices = [Index(value = ["url"], unique = true)],
)
data class FeedSubscriptionEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val description: String,
    val artworkUrl: String?,
    val etag: String?,
    val lastModified: String?,
    val lastFetchedAt: Long?,
    val lastError: String?,
    val createdAt: Long,
)
