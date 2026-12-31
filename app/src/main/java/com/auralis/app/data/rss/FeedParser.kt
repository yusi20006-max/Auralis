package com.auralis.app.data.rss

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.Locale

object FeedParser {
    fun parse(xml: String): ParsedFeed {
        if (xml.isBlank()) throw FeedException.InvalidDocument()
        return try {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            var root: String? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.DOCDECL) throw FeedException.InvalidDocument()
                if (event == XmlPullParser.START_TAG) {
                    root = tagName(parser)
                    break
                }
                event = parser.next()
            }
            when (root) {
                "rss", "rdf" -> parseRss(parser)
                "feed" -> parseAtom(parser)
                else -> throw FeedException.InvalidDocument()
            }
        } catch (failure: FeedException) {
            throw failure
        } catch (failure: Exception) {
            throw FeedException.InvalidDocument(failure)
        }
    }

    private fun parseRss(parser: XmlPullParser): ParsedFeed {
        var title = ""
        var description = ""
        var image: String? = null
        val episodes = mutableListOf<ParsedFeedEpisode>()
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.DOCDECL) throw FeedException.InvalidDocument()
            if (event == XmlPullParser.START_TAG && tagName(parser) == "channel") {
                val channel = parseRssChannel(parser)
                title = channel.title
                description = channel.description
                image = channel.imageUrl
                episodes += channel.episodes
            }
            event = parser.next()
        }
        if (title.isBlank()) throw FeedException.InvalidDocument()
        if (episodes.isEmpty()) throw FeedException.NoPlayableEpisodes()
        return ParsedFeed(title.trim(), description.trim(), image, episodes.distinctBy { it.remoteId ?: it.audioUrl })
    }

    private data class RssChannel(
        val title: String,
        val description: String,
        val imageUrl: String?,
        val episodes: List<ParsedFeedEpisode>,
    )

    private fun parseRssChannel(parser: XmlPullParser): RssChannel {
        val depth = parser.depth
        var title = ""
        var description = ""
        var image: String? = null
        val episodes = mutableListOf<ParsedFeedEpisode>()
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.DOCDECL) throw FeedException.InvalidDocument()
            if (event == XmlPullParser.START_TAG && parser.depth == depth + 1) {
                when (tagName(parser)) {
                    "title" -> title = readText(parser)
                    "description" -> description = readText(parser)
                    "image" -> {
                        image = parser.getAttributeValue(null, "href") ?: parseRssImage(parser)
                        if (parser.eventType == XmlPullParser.START_TAG) skipElement(parser)
                    }
                    "item" -> parseRssItem(parser)?.let(episodes::add)
                    else -> skipElement(parser)
                }
            }
            event = parser.next()
        }
        return RssChannel(title, description, image, episodes)
    }

    private fun parseRssImage(parser: XmlPullParser): String? {
        val depth = parser.depth
        var url: String? = null
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && tagName(parser) == "url") {
                url = readText(parser)
            } else if (event == XmlPullParser.START_TAG) {
                skipElement(parser)
            }
            event = parser.next()
        }
        return url
    }

    private fun parseRssItem(parser: XmlPullParser): ParsedFeedEpisode? {
        val depth = parser.depth
        var title = ""
        var description = ""
        var guid: String? = null
        var link: String? = null
        var audio: String? = null
        var duration = 0L
        var image: String? = null
        var published: String? = null
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && parser.depth == depth + 1) {
                when (tagName(parser)) {
                    "title" -> title = readText(parser)
                    "description", "encoded" -> description = readText(parser)
                    "guid" -> guid = readText(parser)
                    "link" -> link = readText(parser)
                    "pubdate" -> published = readText(parser)
                    "enclosure", "content" -> {
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        val medium = parser.getAttributeValue(null, "medium").orEmpty()
                        val href = parser.getAttributeValue(null, "url")
                            ?: parser.getAttributeValue(null, "href")
                        if (href != null && (
                                tagName(parser) == "enclosure" ||
                                    medium.equals("audio", ignoreCase = true) ||
                                    isAudioMediaUrl(href, type)
                            )
                        ) audio = href
                        skipElement(parser)
                    }
                    "duration" -> duration = parseDuration(readText(parser))
                    "image" -> {
                        image = parser.getAttributeValue(null, "href") ?: readText(parser)
                        if (parser.eventType == XmlPullParser.START_TAG) skipElement(parser)
                    }
                    else -> skipElement(parser)
                }
            }
            event = parser.next()
        }
        val stableId = guid?.takeIf { it.isNotBlank() } ?: audio ?: link
        if (title.isBlank() || audio.isNullOrBlank()) return null
        return ParsedFeedEpisode(stableId, title.trim(), description.trim(), audio, duration, image, published)
    }

    private fun parseAtom(parser: XmlPullParser): ParsedFeed {
        val depth = parser.depth
        var title = ""
        var description = ""
        var image: String? = null
        val episodes = mutableListOf<ParsedFeedEpisode>()
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.DOCDECL) throw FeedException.InvalidDocument()
            if (event == XmlPullParser.START_TAG && parser.depth == depth + 1) {
                when (tagName(parser)) {
                    "title" -> title = readText(parser)
                    "subtitle" -> description = readText(parser)
                    "logo", "icon" -> image = readText(parser)
                    "entry" -> parseAtomEntry(parser)?.let(episodes::add)
                    else -> skipElement(parser)
                }
            }
            event = parser.next()
        }
        if (title.isBlank()) throw FeedException.InvalidDocument()
        if (episodes.isEmpty()) throw FeedException.NoPlayableEpisodes()
        return ParsedFeed(title.trim(), description.trim(), image, episodes.distinctBy { it.remoteId ?: it.audioUrl })
    }

    private fun parseAtomEntry(parser: XmlPullParser): ParsedFeedEpisode? {
        val depth = parser.depth
        var id: String? = null
        var title = ""
        var summary = ""
        var content = ""
        var audio: String? = null
        var alternate: String? = null
        var image: String? = null
        var published: String? = null
        var updated: String? = null
        var duration = 0L
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && parser.depth == depth + 1) {
                when (tagName(parser)) {
                    "id" -> id = readText(parser)
                    "title" -> title = readText(parser)
                    "summary" -> summary = readText(parser)
                    "content" -> {
                        val type = parser.getAttributeValue(null, "type").orEmpty()
                        if (type == "audio" || type.startsWith("audio/")) {
                            audio = parser.getAttributeValue(null, "src") ?: audio
                            skipElement(parser)
                        } else content = readText(parser)
                    }
                    "published" -> published = readText(parser)
                    "updated" -> updated = readText(parser)
                    "link" -> {
                        val href = parser.getAttributeValue(null, "href")
                        val rel = parser.getAttributeValue(null, "rel") ?: "alternate"
                        val type = parser.getAttributeValue(null, "type") ?: ""
                        if (rel == "enclosure" || type.startsWith("audio/")) audio = href ?: audio
                        else if (rel == "alternate") alternate = href ?: alternate
                        skipElement(parser)
                    }
                    "duration" -> duration = parseDuration(readText(parser))
                    else -> skipElement(parser)
                }
            }
            event = parser.next()
        }
        val stableId = id?.takeIf { it.isNotBlank() } ?: audio ?: alternate
        if (title.isBlank() || audio.isNullOrBlank()) return null
        return ParsedFeedEpisode(stableId, title.trim(), (content.ifBlank { summary }).trim(),
            audio, duration, image, published ?: updated)
    }

    private fun tagName(parser: XmlPullParser): String =
        parser.name.substringAfter(':').lowercase(Locale.ROOT)

    private fun isAudioMediaUrl(url: String, contentType: String): Boolean {
        if (contentType.startsWith("audio/", ignoreCase = true)) return true
        val path = runCatching { java.net.URI(url).path.orEmpty() }.getOrDefault("")
        return path.substringAfterLast('.', "").lowercase(Locale.ROOT) in
            setOf("mp3", "m4a", "m4b", "aac", "ogg", "opus", "wav", "flac")
    }

    private fun readText(parser: XmlPullParser): String {
        val depth = parser.depth
        val result = StringBuilder()
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth) &&
            event != XmlPullParser.END_DOCUMENT
        ) {
            if (event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT ||
                event == XmlPullParser.ENTITY_REF
            ) result.append(parser.text)
            event = parser.next()
        }
        return result.toString()
    }

    private fun skipElement(parser: XmlPullParser) {
        if (parser.eventType != XmlPullParser.START_TAG) return
        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth) &&
            event != XmlPullParser.END_DOCUMENT
        ) event = parser.next()
    }

    private fun parseDuration(raw: String): Long {
        val value = raw.trim()
        if (value.isEmpty()) return 0L
        value.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1000L }
        val parts = value.split(":")
        if (parts.size !in 2..3) return 0L
        return runCatching {
            val seconds = if (parts.size == 2) {
                parts[0].toLong() * 60 + parts[1].toLong()
            } else {
                parts[0].toLong() * 3600 + parts[1].toLong() * 60 + parts[2].toLong()
            }
            seconds.coerceAtLeast(0L) * 1000L
        }.getOrDefault(0L)
    }
}
