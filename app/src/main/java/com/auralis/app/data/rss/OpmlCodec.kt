package com.auralis.app.data.rss

import java.io.StringReader
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class OpmlFeed(
    val title: String,
    val xmlUrl: String,
)

data class OpmlDocument(
    val feeds: List<OpmlFeed>,
    val unsupportedOutlineCount: Int,
)

enum class OpmlImportStatus {
    VALID,
    DUPLICATE,
    INVALID,
}

data class OpmlImportEntry(
    val title: String,
    val url: String,
    val normalizedUrl: String?,
    val status: OpmlImportStatus,
    val reason: String? = null,
)

sealed class OpmlException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidDocument(cause: Throwable? = null) : OpmlException("فایل OPML معتبر نیست.", cause)
    class TooLarge : OpmlException("حجم فایل OPML از حد مجاز ۱ مگابایت بیشتر است.")
    class TooManyOutlines : OpmlException("تعداد Outlineهای فایل OPML از ۵۰۰ مورد بیشتر است.")
    class TooDeep : OpmlException("ساختار تو در توی فایل OPML بیش از حد مجاز است.")
}

/**
 * A bounded OPML 2.0 reader/writer. It never opens feed URLs; URL validation is
 * a separate planning step and subscription creation remains an explicit UI action.
 */
object OpmlCodec {
    const val MAX_OPML_BYTES = 1024 * 1024
    const val MAX_OUTLINES = 500
    private const val MAX_DEPTH = 32

    fun parse(xml: String): OpmlDocument {
        if (xml.isBlank()) throw OpmlException.InvalidDocument()
        if (xml.toByteArray(Charsets.UTF_8).size > MAX_OPML_BYTES) throw OpmlException.TooLarge()
        // Some XmlPullParser implementations suppress DOCDECL events when document
        // processing is disabled. Reject declarations before handing input to parser.
        if (xml.contains("<!DOCTYPE", ignoreCase = true) ||
            xml.contains("<!ENTITY", ignoreCase = true)
        ) throw OpmlException.InvalidDocument()

        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            parser.setInput(StringReader(xml))

            var rootSeen = false
            var rootClosed = false
            var rootDepth = -1
            var outlineCount = 0
            var unsupported = 0
            val feeds = mutableListOf<OpmlFeed>()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.DOCDECL) throw OpmlException.InvalidDocument()
                if (event == XmlPullParser.START_TAG) {
                    if (rootClosed) throw OpmlException.InvalidDocument()
                    if (parser.depth > MAX_DEPTH) throw OpmlException.TooDeep()
                    if (!rootSeen) {
                        if (!parser.name.equals("opml", ignoreCase = true)) {
                            throw OpmlException.InvalidDocument()
                        }
                        rootSeen = true
                        rootDepth = parser.depth
                    } else if (parser.name.equals("outline", ignoreCase = true)) {
                        outlineCount += 1
                        if (outlineCount > MAX_OUTLINES) throw OpmlException.TooManyOutlines()

                        val xmlUrl = parser.getAttributeValue(null, "xmlUrl")
                            ?: parser.getAttributeValue(null, "xmlurl")
                        val type = parser.getAttributeValue(null, "type").orEmpty().trim().lowercase()
                        if (!xmlUrl.isNullOrBlank()) {
                            if (type.isBlank() || type in SUPPORTED_TYPES) {
                                val title = parser.getAttributeValue(null, "title")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: parser.getAttributeValue(null, "text")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: xmlUrl
                                feeds += OpmlFeed(title.trim(), xmlUrl.trim())
                            } else {
                                unsupported += 1
                            }
                        } else if (type.isNotBlank() && type !in SUPPORTED_TYPES) {
                            unsupported += 1
                        }
                    }
                } else if (event == XmlPullParser.END_TAG &&
                    rootSeen && parser.depth == rootDepth &&
                    parser.name.equals("opml", ignoreCase = true)
                ) {
                    rootClosed = true
                }
                event = parser.next()
            }
            if (!rootSeen || !rootClosed) throw OpmlException.InvalidDocument()
            return OpmlDocument(feeds, unsupported)
        } catch (failure: OpmlException) {
            throw failure
        } catch (failure: Exception) {
            throw OpmlException.InvalidDocument(failure)
        }
    }

    fun planImport(document: OpmlDocument, existingUrls: Collection<String>): List<OpmlImportEntry> {
        val existing = existingUrls.mapNotNull { runCatching { FeedUrlPolicy.normalize(it) }.getOrNull() }.toSet()
        val seen = mutableSetOf<String>()

        return document.feeds.map { feed ->
            val normalized = try {
                FeedUrlPolicy.requirePublicHttps(feed.xmlUrl)
            } catch (failure: Exception) {
                return@map OpmlImportEntry(
                    title = feed.title,
                    url = feed.xmlUrl,
                    normalizedUrl = null,
                    status = OpmlImportStatus.INVALID,
                    reason = failure.message ?: "نشانی فید معتبر یا عمومی نیست.",
                )
            }

            when {
                normalized in existing -> OpmlImportEntry(
                    feed.title, feed.xmlUrl, normalized, OpmlImportStatus.DUPLICATE, "این اشتراک از قبل وجود دارد.",
                )
                !seen.add(normalized) -> OpmlImportEntry(
                    feed.title, feed.xmlUrl, normalized, OpmlImportStatus.DUPLICATE, "این نشانی در فایل تکرار شده است.",
                )
                else -> OpmlImportEntry(feed.title, feed.xmlUrl, normalized, OpmlImportStatus.VALID)
            }
        }
    }

    fun export(feeds: List<OpmlFeed>): String {
        if (feeds.size > MAX_OUTLINES) throw OpmlException.TooManyOutlines()
        val body = feeds.joinToString("\n") { feed ->
            val url = runCatching { FeedUrlPolicy.normalize(feed.xmlUrl) }
                .getOrElse { throw OpmlException.InvalidDocument(it) }
            val title = feed.title.ifBlank { url }
            "    <outline type=\"rss\" text=\"${escape(title)}\" title=\"${escape(title)}\" xmlUrl=\"${escape(url)}\" />"
        }
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<opml version=\"2.0\">\n")
            append("  <head><title>Auralis subscriptions</title></head>\n")
            append("  <body>\n")
            if (body.isNotEmpty()) append(body).append('\n')
            append("  </body>\n")
            append("</opml>\n")
        }
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private val SUPPORTED_TYPES = setOf("rss", "atom", "feed")
}
