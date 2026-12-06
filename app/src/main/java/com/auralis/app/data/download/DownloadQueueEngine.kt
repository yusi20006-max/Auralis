package com.auralis.app.data.download

import com.auralis.app.data.db.DownloadTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.onAwait
import kotlinx.coroutines.selects.onJoin
import kotlinx.coroutines.selects.select

/**
 * A single WorkManager invocation drains the durable queue. Only this engine
 * chooses how many identities may be active; lowering the limit never cancels
 * transfers that already own a slot.
 */
internal class DownloadQueueEngine(
    private val settings: StateFlow<DownloadSettings>,
    private val loadPending: suspend (DownloadSettings) -> List<DownloadTaskEntity>,
    private val canStart: suspend (DownloadTaskEntity, DownloadSettings) -> Boolean,
    private val execute: suspend (DownloadTaskEntity) -> Unit,
    private val hasRetryablePending: suspend (DownloadSettings) -> Boolean,
) {
    suspend fun run(): Boolean = coroutineScope {
        val active = linkedMapOf<DownloadIdentity, kotlinx.coroutines.Deferred<Unit>>()
        val attempted = mutableSetOf<DownloadIdentity>()

        while (true) {
            val current = settings.value
            val pending = loadPending(current)
                .filterNot { it.identity() in attempted }
                .toMutableList()

            while (pending.isNotEmpty()) {
                val launchSettings = settings.value
                if (active.size >= launchSettings.maxConcurrentDownloads) break
                val task = pending.removeAt(0)
                if (task.status == com.auralis.app.data.db.DownloadTaskStatus.INTERRUPTED &&
                    !launchSettings.autoResume
                ) {
                    continue
                }
                val identity = task.identity()
                attempted += identity
                if (canStart(task, launchSettings)) {
                    active[identity] = async(Dispatchers.IO) { execute(task) }
                }
            }

            if (active.isEmpty()) break

            val settingsChanged = async { settings.drop(1).first() }
            val completedIdentity = select<DownloadIdentity?> {
                active.forEach { (identity, job) ->
                    job.onJoin { identity }
                }
                settingsChanged.onAwait { null }
            }
            settingsChanged.cancel()
            if (completedIdentity != null) {
                active.remove(completedIdentity)?.await()
            }
        }

        hasRetryablePending(settings.value)
    }
}
