package com.auralis.app.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedUrlPolicyTest {
    @Test
    fun rejectsLoopbackAndPrivateDestinations() {
        listOf("https://127.0.0.1/feed.xml", "https://10.0.0.1/feed.xml",
            "https://192.168.1.1/feed.xml", "https://[::1]/feed.xml").forEach { url ->
            assertTrue("Expected rejection for $url", runCatching {
                FeedUrlPolicy.requirePublicHttps(url)
            }.isFailure)
        }
    }

    @Test
    fun rejectsPlainHttpAndCredentialedUrlsBeforeDnsLookup() {
        assertTrue(runCatching { FeedUrlPolicy.requirePublicHttps("http://example.com/feed.xml") }.isFailure)
        assertTrue(runCatching { FeedUrlPolicy.requirePublicHttps("https://user:pass@example.com/feed.xml") }.isFailure)
    }

    @Test
    fun normalizesValidHttpsUrl() {
        assertEquals("https://example.com/feed.xml", FeedUrlPolicy.normalize("https://example.com/feed.xml"))
    }
}
