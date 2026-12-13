package com.auralis.app.data.download

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DownloadForegroundGateTest {
    @Test
    fun concurrentTasksWaitForOneSuccessfulForegroundPromotion() = runBlocking {
        val promotions = AtomicInteger()
        val gate = DownloadForegroundGate {
            promotions.incrementAndGet()
            delay(25)
        }

        (1..3).map {
            async { gate.ensureStarted() }
        }.awaitAll()

        assertEquals(1, promotions.get())
    }

    @Test
    fun foregroundPromotionFailureIsSharedAndPropagatedToEveryTask() = runBlocking {
        val promotions = AtomicInteger()
        val gate = DownloadForegroundGate {
            promotions.incrementAndGet()
            delay(25)
            throw IllegalStateException("foreground service start rejected")
        }

        val failures = (1..3).map {
            async {
                runCatching { gate.ensureStarted() }.exceptionOrNull()
            }
        }.awaitAll()

        assertEquals(1, promotions.get())
        assertTrue(failures.all { it is DownloadForegroundStartException })
    }
}
