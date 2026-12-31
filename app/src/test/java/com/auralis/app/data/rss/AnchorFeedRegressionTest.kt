package com.auralis.app.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnchorFeedRegressionTest {
    @Test
    fun parsesAnchorStyleRssWithItunesMetadataAndAudioEnclosures() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"
                 xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
                 xmlns:content="http://purl.org/rss/1.0/modules/content/"
                 xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <title>Anchor Example Podcast</title>
                <description>Feed description</description>
                <itunes:image href="https://1.1.1.1/cover.jpg"/>
                <item>
                  <guid isPermaLink="false">anchor-episode-1</guid>
                  <title>First Anchor episode</title>
                  <description><![CDATA[Episode notes]]></description>
                  <content:encoded><![CDATA[<p>Long episode notes</p>]]></content:encoded>
                  <pubDate>Sat, 26 Dec 2026 10:00:00 GMT</pubDate>
                  <itunes:duration>12:34</itunes:duration>
                  <enclosure url="https://8.8.8.8/episode-one.mp3" type="audio/mpeg" length="1234"/>
                </item>
                <item>
                  <guid isPermaLink="false">anchor-episode-2</guid>
                  <title>Second Anchor episode</title>
                  <media:content url="https://8.8.4.4/episode-two-audio" medium="audio"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val feed = FeedParser.parse(xml)

        assertEquals("Anchor Example Podcast", feed.title)
        assertEquals("https://1.1.1.1/cover.jpg", feed.imageUrl)
        assertEquals(2, feed.episodes.size)
        assertEquals("anchor-episode-1", feed.episodes[0].remoteId)
        assertEquals("https://8.8.8.8/episode-one.mp3", feed.episodes[0].audioUrl)
        assertEquals(754_000L, feed.episodes[0].durationMs)
        assertEquals("anchor-episode-2", feed.episodes[1].remoteId)
        assertEquals("https://8.8.4.4/episode-two-audio", feed.episodes[1].audioUrl)
    }

    @Test
    fun reportsFeedWithItemsButNoPlayableEnclosure() {
        val xml = """
            <rss version="2.0"><channel>
              <title>Metadata Only Podcast</title>
              <item><guid>one</guid><title>Episode without audio</title></item>
            </channel></rss>
        """.trimIndent()

        val failure = runCatching { FeedParser.parse(xml) }.exceptionOrNull()

        assertTrue(failure is FeedException.NoPlayableEpisodes)
    }

    @Test
    fun reportsAtomFeedWithoutPlayableEntriesSeparatelyFromMalformedXml() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Empty Atom Podcast</title>
              <entry><id>one</id><title>Episode without enclosure</title></entry>
            </feed>
        """.trimIndent()

        val failure = runCatching { FeedParser.parse(xml) }.exceptionOrNull()

        assertTrue(failure is FeedException.NoPlayableEpisodes)
    }
}
