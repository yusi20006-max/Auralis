package com.auralis.app.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedParserTest {
    @Test
    fun parsesRssItemsAndEnclosures() {
        val xml = """
            <rss version="2.0"><channel>
              <title>Test Podcast</title><description>About the show</description>
              <image><url>https://example.com/cover.jpg</url></image>
              <item><guid>episode-1</guid><title>First episode</title>
                <description><![CDATA[Episode notes]]></description>
                <enclosure url="https://example.com/one.mp3" type="audio/mpeg"/>
                <itunes:duration xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">01:02</itunes:duration>
              </item>
            </channel></rss>
        """.trimIndent()
        val feed = FeedParser.parse(xml)
        assertEquals("Test Podcast", feed.title)
        assertEquals("https://example.com/cover.jpg", feed.imageUrl)
        assertEquals("episode-1", feed.episodes.single().remoteId)
        assertEquals("https://example.com/one.mp3", feed.episodes.single().audioUrl)
        assertEquals(62_000L, feed.episodes.single().durationMs)
    }

    @Test
    fun parsesAtomEntriesAndEnclosureLinks() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Atom Podcast</title><subtitle>Feed summary</subtitle>
              <entry><id>tag:example.com,2026:1</id><title>Episode one</title>
                <summary>Notes</summary><link rel="enclosure" type="audio/mpeg" href="https://example.com/one.mp3"/>
                <updated>2026-12-15T00:00:00Z</updated>
              </entry>
            </feed>
        """.trimIndent()
        val feed = FeedParser.parse(xml)
        assertEquals("Atom Podcast", feed.title)
        assertEquals("tag:example.com,2026:1", feed.episodes.single().remoteId)
        assertEquals("https://example.com/one.mp3", feed.episodes.single().audioUrl)
    }

    @Test
    fun rejectsDocumentTypes() {
        val xml = """<!DOCTYPE rss [<!ENTITY x SYSTEM "file:///etc/passwd">]><rss><channel><title>x</title></channel></rss>"""
        assertTrue(runCatching { FeedParser.parse(xml) }.isFailure)
    }
}
