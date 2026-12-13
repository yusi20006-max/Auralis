package com.auralis.app.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ensures no queue task starts its transfer until foreground promotion has completed.
 * Concurrent callers share the same success or failure result.
 */
internal class DownloadForegroundGate(
    private val promote: suspend () -> Unit,
) {
    private val lock = Mutex()
    private val result = CompletableDeferred<Unit>()

    suspend fun ensureStarted() {
        lock.withLock {
            if (!result.isCompleted) {
                try {
                    promote()
                    result.complete(Unit)
                } catch (cancelled: CancellationException) {
                    result.completeExceptionally(cancelled)
                    throw cancelled
                } catch (failure: Exception) {
                    val wrapped = DownloadForegroundStartException(failure)
                    result.completeExceptionally(wrapped)
                    throw wrapped
                }
            }
        }
        result.await()
    }
}

internal class DownloadForegroundStartException(cause: Exception) :
    Exception("Unable to promote download worker to foreground", cause)
