package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedSubscriptionDao {
    @Query("SELECT * FROM feed_subscriptions ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FeedSubscriptionEntity>>

    @Query("SELECT * FROM feed_subscriptions ORDER BY id ASC")
    suspend fun getAllForBackup(): List<FeedSubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(feeds: List<FeedSubscriptionEntity>)

    @Query("DELETE FROM feed_subscriptions")
    suspend fun deleteAll()

    @Query("SELECT * FROM feed_subscriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FeedSubscriptionEntity?

    @Query("SELECT * FROM feed_subscriptions WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): FeedSubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(feed: FeedSubscriptionEntity)

    @Update
    suspend fun update(feed: FeedSubscriptionEntity): Int

    @Query("DELETE FROM feed_subscriptions WHERE id = :id")
    suspend fun delete(id: String): Int
}
