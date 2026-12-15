package com.auralis.app.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpmlCodecTest {
    @Test
    fun parsesNestedRssAndAtomOutlines() {
        val document = OpmlCodec.parse(
            """
            <?xml version="1.0"?>
            <opml version="2.0">
              <head><title>Subscriptions</title></head>
              <body>
                <outline text="News">
                  <outline text="Daily" type="rss" xmlUrl="https://1.1.1.1/daily.xml" />
                </outline>
                <outline text="Science" title="Science" type="atom" xmlUrl="https://8.8.8.8/science.xml" />
              </body>
            </opml>
            """.trimIndent(),
        )

        assertEquals(2, document.feeds.size)
        assertEquals("Daily", document.feeds[0].title)
        assertEquals("https://1.1.1.1/daily.xml", document.feeds[0].xmlUrl)
        assertEquals("Science", document.feeds[1].title)
        assertEquals(0, document.unsupportedOutlineCount)
    }

    @Test
    fun acceptsAnEmptyOpmlDocument() {
        val document = OpmlCodec.parse("<opml version=\"2.0\"><head/><body/></opml>")
        assertTrue(document.feeds.isEmpty())
        assertEquals(0, document.unsupportedOutlineCount)
    }

    @Test
    fun reportsUnsupportedOutlineTypes() {
        val document = OpmlCodec.parse(
            """<opml><body><outline type="link" text="Web link" xmlUrl="https://example.com"/></body></opml>""",
        )
        assertTrue(document.feeds.isEmpty())
        assertEquals(1, document.unsupportedOutlineCount)
    }

    @Test
    fun rejectsMalformedXmlAndDoctype() {
        assertTrue(runCatching { OpmlCodec.parse("<opml><body>") }.isFailure)
        val doctype = """<!DOCTYPE opml [<!ENTITY x SYSTEM "file:///etc/passwd">]><opml><body/></opml>"""
        assertTrue(runCatching { OpmlCodec.parse(doctype) }.isFailure)
    }

    @Test
    fun enforcesByteAndOutlineLimits() {
        val oversized = "<opml><body>" + " ".repeat(OpmlCodec.MAX_OPML_BYTES) + "</body></opml>"
        assertTrue(runCatching { OpmlCodec.parse(oversized) }.exceptionOrNull() is OpmlException.TooLarge)

        val tooMany = buildString {
            append("<opml><body>")
            repeat(OpmlCodec.MAX_OUTLINES + 1) {
                append("<outline type=\"rss\" xmlUrl=\"https://1.1.1.1/$it.xml\"/>")
            }
            append("</body></opml>")
        }
        assertTrue(runCatching { OpmlCodec.parse(tooMany) }.exceptionOrNull() is OpmlException.TooManyOutlines)
    }

    @Test
    fun importPlanningRejectsUnsafeAndNonHttpsUrlsAndMarksDuplicates() {
        val document = OpmlDocument(
            feeds = listOf(
                OpmlFeed("Public", "https://1.1.1.1/public.xml"),
                OpmlFeed("Private", "https://127.0.0.1/private.xml"),
                OpmlFeed("Plain HTTP", "http://1.1.1.1/plain.xml"),
                OpmlFeed("Duplicate", "https://1.1.1.1/public.xml"),
                OpmlFeed("Already added", "https://8.8.8.8/existing.xml"),
            ),
            unsupportedOutlineCount = 0,
        )

        val planned = OpmlCodec.planImport(document, listOf("https://8.8.8.8/existing.xml"))

        assertEquals(OpmlImportStatus.VALID, planned[0].status)
        assertEquals(OpmlImportStatus.INVALID, planned[1].status)
        assertEquals(OpmlImportStatus.INVALID, planned[2].status)
        assertEquals(OpmlImportStatus.DUPLICATE, planned[3].status)
        assertEquals(OpmlImportStatus.DUPLICATE, planned[4].status)
    }

    @Test
    fun exportImportRoundTripPreservesTitlesAndUrls() {
        val feeds = listOf(
            OpmlFeed("News & Ideas", "https://1.1.1.1/news.xml"),
            OpmlFeed("Science <Daily>", "https://8.8.8.8/science.xml"),
        )

        val exported = OpmlCodec.export(feeds)
        val imported = OpmlCodec.parse(exported)

        assertEquals(feeds, imported.feeds)
    }
}
