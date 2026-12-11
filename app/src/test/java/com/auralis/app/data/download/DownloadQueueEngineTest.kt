package com.auralis.app.data.download

import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.DownloadTaskStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueueEngineTest {
    @Test
    fun blockedQueuedTaskRemainsRetryableWithoutStartingTransfer() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(wifiOnly = true))
        val queued = task("waiting-for-wifi")
        val executed = AtomicInteger()
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { listOf(queued) },
            canStart = { _, current -> !current.wifiOnly },
            execute = { executed.incrementAndGet() },
            hasRetryablePending = { true },
        )

        assertEquals(true, engine.run())
        assertEquals(0, executed.get())
    }

    @Test
    fun respectsConfiguredConcurrencyOneTwoAndThree() = runBlocking {
        for (limit in 1..3) {
            val settings = MutableStateFlow(DownloadSettings(maxConcurrentDownloads = limit))
            val active = AtomicInteger()
            val peak = AtomicInteger()
            val tasks = (1..6).map { task("limit-$limit-$it") }
            val engine = DownloadQueueEngine(
                settings = settings,
                loadPending = { tasks },
                canStart = { _, _ -> true },
                execute = {
                    val count = active.incrementAndGet()
                    peak.updateAndGet { old -> maxOf(old, count) }
                    delay(35)
                    active.decrementAndGet()
                },
                hasRetryablePending = { false },
            )

            assertEquals(false, engine.run())
            assertEquals(limit, peak.get())
            assertEquals(0, active.get())
        }
    }

    @Test
    fun increasingConcurrencyWhileOneTaskRunsStartsAnotherWithoutCancellingFirst() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(maxConcurrentDownloads = 1))
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val active = AtomicInteger()
        val tasks = listOf(task("dynamic-1"), task("dynamic-2"), task("dynamic-3"))
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { tasks },
            canStart = { _, _ -> true },
            execute = { item ->
                active.incrementAndGet()
                try {
                    when (item.remoteId) {
                        "dynamic-1" -> {
                            firstStarted.complete(Unit)
                            release.await()
                        }
                        "dynamic-2" -> {
                            secondStarted.complete(Unit)
                            release.await()
                        }
                        else -> delay(10)
                    }
                } finally {
                    active.decrementAndGet()
                }
            },
            hasRetryablePending = { false },
        )

        val work = async { engine.run() }
        firstStarted.await()
        assertEquals(1, active.get())

        settings.value = settings.value.copy(maxConcurrentDownloads = 2)
        secondStarted.await()
        assertTrue("raising the limit must start a second task while the first remains active", active.get() >= 2)

        release.complete(Unit)
        assertEquals(false, work.await())
        assertEquals(0, active.get())
    }

    @Test
    fun autoResumeOffDoesNotRunInterruptedItems() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(autoResume = false))
        val queued = task("queued-item")
        val interrupted = task("interrupted-item").copy(status = DownloadTaskStatus.INTERRUPTED)
        val executed = mutableListOf<String>()
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { listOf(queued, interrupted).filter {
                it.status == DownloadTaskStatus.QUEUED ||
                    (settings.value.autoResume && it.status == DownloadTaskStatus.INTERRUPTED)
            } },
            canStart = { _, _ -> true },
            execute = { executed += it.remoteId },
            hasRetryablePending = { false },
        )

        assertEquals(false, engine.run())
        assertEquals(listOf("queued-item"), executed)
    }

    @Test
    fun networkPolicyChangeNotifiesSchedulerAboutActiveIdentities() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(maxConcurrentDownloads = 1, wifiOnly = false))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val interrupted = CompletableDeferred<Set<com.auralis.app.data.download.DownloadIdentity>>()
        val item = task("wifi-policy")
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { listOf(item) },
            canStart = { _, _ -> true },
            execute = {
                started.complete(Unit)
                release.await()
            },
            hasRetryablePending = { false },
            onSettingsChanged = { next, active ->
                if (next.wifiOnly) {
                    interrupted.complete(active)
                    release.complete(Unit)
                }
            },
        )

        val work = async { engine.run() }
        started.await()
        settings.value = settings.value.copy(wifiOnly = true)

        assertEquals(setOf(item.identity()), interrupted.await())
        assertEquals(false, work.await())
    }

    @Test
    fun loweringConcurrencyDoesNotCancelAlreadyActiveTasks() = runBlocking {
        val settings = MutableStateFlow(DownloadSettings(maxConcurrentDownloads = 2))
        val bothStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val active = AtomicInteger()
        val tasks = listOf(task("lower-1"), task("lower-2"), task("lower-3"))
        val started = AtomicInteger()
        val engine = DownloadQueueEngine(
            settings = settings,
            loadPending = { tasks },
            canStart = { _, _ -> true },
            execute = { item ->
                active.incrementAndGet()
                try {
                    if (started.incrementAndGet() == 2) bothStarted.complete(Unit)
                    if (item.remoteId != "lower-3") release.await()
                } finally {
                    active.decrementAndGet()
                }
            },
            hasRetryablePending = { false },
        )

        val work = async { engine.run() }
        bothStarted.await()
        settings.value = settings.value.copy(maxConcurrentDownloads = 1)
        delay(30)
        assertEquals("both active transfers continue after lowering the limit", 2, active.get())

        release.complete(Unit)
        assertEquals(false, work.await())
        assertEquals(0, active.get())
    }

    private fun task(remoteId: String) = DownloadTaskEntity(
        sourceId = "catalog:auralis",
        remoteId = remoteId,
        title = remoteId,
        podcastName = "Test",
        description = "",
        durationMs = 1_000L,
        artworkUri = null,
        audioUrl = "https://example.com/$remoteId.mp3",
        expectedSizeBytes = null,
        expectedSha256 = null,
        status = DownloadTaskStatus.QUEUED,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )
}
