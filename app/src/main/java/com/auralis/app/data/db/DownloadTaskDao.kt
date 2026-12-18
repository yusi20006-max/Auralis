package com.auralis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {
    @Query(
        "SELECT * FROM download_tasks " +
            "ORDER BY priority DESC, createdAtEpochMs ASC, sourceId ASC, remoteId ASC",
    )
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query(
        "SELECT * FROM download_tasks WHERE status = :status " +
            "ORDER BY priority DESC, createdAtEpochMs ASC",
    )
    fun observeByStatus(status: String): Flow<List<DownloadTaskEntity>>

    @Query(
        "SELECT * FROM download_tasks " +
            "ORDER BY priority DESC, createdAtEpochMs ASC, sourceId ASC, remoteId ASC",
    )
    suspend fun getAll(): List<DownloadTaskEntity>

    @Query(
        "SELECT * FROM download_tasks WHERE sourceId = :sourceId AND remoteId = :remoteId LIMIT 1",
    )
    suspend fun getByIdentity(sourceId: String, remoteId: String): DownloadTaskEntity?

    @Transaction
    suspend fun upsert(task: DownloadTaskEntity) {
        if (getByIdentity(task.sourceId, task.remoteId) == null) {
            insert(task)
        } else {
            update(task)
        }
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: DownloadTaskEntity)

    @Update
    suspend fun update(task: DownloadTaskEntity): Int

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            bytesDownloaded = :bytesDownloaded,
            totalBytes = :totalBytes,
            errorMessage = :errorMessage,
            retryAfterEpochMillis = :retryAfterEpochMillis,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE sourceId = :sourceId AND remoteId = :remoteId
        """,
    )
    suspend fun updateState(
        sourceId: String,
        remoteId: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long?,
        errorMessage: String?,
        retryAfterEpochMillis: Long?,
        updatedAtEpochMs: Long,
    )

    @Query(
        """
        UPDATE download_tasks
        SET bytesDownloaded = :bytesDownloaded,
            totalBytes = :totalBytes,
            updatedAtEpochMs = :updatedAtEpochMs
        WHERE sourceId = :sourceId AND remoteId = :remoteId
          AND status = 'downloading'
        """,
    )
    suspend fun updateProgress(
        sourceId: String,
        remoteId: String,
        bytesDownloaded: Long,
        totalBytes: Long?,
        updatedAtEpochMs: Long,
    )

    @Query(
        "UPDATE download_tasks SET priority = :priority, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE sourceId = :sourceId AND remoteId = :remoteId",
    )
    suspend fun updatePriority(
        sourceId: String,
        remoteId: String,
        priority: Int,
        updatedAtEpochMs: Long,
    )

    @Query("DELETE FROM download_tasks WHERE sourceId = :sourceId AND remoteId = :remoteId")
    suspend fun delete(sourceId: String, remoteId: String)

    @Query("DELETE FROM download_tasks WHERE isAutomatic = 1 AND status IN ('queued', 'interrupted')")
    suspend fun deletePendingAutomatic()

    @Query("DELETE FROM download_tasks WHERE sourceId = :sourceId AND isAutomatic = 1 AND status IN ('queued', 'interrupted')")
    suspend fun deletePendingAutomaticForSource(sourceId: String)

    @Query("DELETE FROM download_tasks")
    suspend fun deleteAll()
}
