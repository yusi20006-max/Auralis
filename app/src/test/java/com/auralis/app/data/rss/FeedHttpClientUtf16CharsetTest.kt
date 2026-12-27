package com.auralis.app.data.rss

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedHttpClientUtf16CharsetTest {
    @Test
    fun keepsLittleEndianByteOrderWhenContentTypeUsesGenericUtf16() {
        val xml = """<?xml version="1.0" encoding="UTF-16"?><rss version="2.0"><channel><title>Declared UTF-16 Podcast</title><item><title>Episode</title><enclosure url="https://8.8.8.8/episode.mp3" type="audio/mpeg"/></item></channel></rss>"""
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bytes.toResponseBody("application/rss+xml; charset=UTF-16".toMediaType()))
                    .build()
            }
            .build()
        val feedClient = OkHttpFeedHttpClient(
            clientOverride = client,
            validateUrl = FeedUrlPolicy::normalize,
        )

        val body = feedClient.fetch("https://anchor.example.test/feed.xml", null, null).body

        assertEquals("Declared UTF-16 Podcast", FeedParser.parse(body.orEmpty()).title)
    }
}
