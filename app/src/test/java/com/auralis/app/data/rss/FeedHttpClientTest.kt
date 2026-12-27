package com.auralis.app.data.rss

import java.util.concurrent.atomic.AtomicInteger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedHttpClientTest {
    @Test
    fun followsHttpsRedirectsAndReturnsTheFinalFeedBody() {
        val calls = AtomicInteger()
        val validatedUrls = mutableListOf<String>()
        val xml = """<rss version="2.0"><channel><title>Redirected</title><item><title>One</title><enclosure url="https://8.8.8.8/one.mp3" type="audio/mpeg"/></item></channel></rss>"""
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                when (calls.getAndIncrement()) {
                    0 -> Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(302)
                        .message("Found")
                        .header("Location", "https://feeds.example.test/final.xml")
                        .body("".toResponseBody(null))
                        .build()
                    else -> {
                        assertEquals("Auralis/0.5 (Android podcast reader)", request.header("User-Agent"))
                        Response.Builder()
                            .request(request)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(xml.toResponseBody("application/rss+xml".toMediaType()))
                            .build()
                    }
                }
            }
            .build()
        val feedClient = OkHttpFeedHttpClient(
            clientOverride = client,
            validateUrl = { url ->
                FeedUrlPolicy.normalize(url).also(validatedUrls::add)
            },
        )

        val response = feedClient.fetch("https://anchor.example.test/feed.xml", null, null)

        assertEquals(2, calls.get())
        assertEquals("https://feeds.example.test/final.xml", validatedUrls.last())
        assertEquals(200, response.statusCode)
        assertTrue(response.body.orEmpty().contains("Redirected"))
    }

    @Test
    fun reportsNonSuccessfulHttpStatusInsteadOfReturningAnEmptyBody() {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("temporarily unavailable".toResponseBody(null))
                    .build()
            }
            .build()
        val feedClient = OkHttpFeedHttpClient(
            clientOverride = client,
            validateUrl = FeedUrlPolicy::normalize,
        )

        val failure = runCatching {
            feedClient.fetch("https://anchor.example.test/feed.xml", null, null)
        }.exceptionOrNull()

        assertTrue(failure is FeedException.HttpStatus)
        assertEquals(503, (failure as FeedException.HttpStatus).status)
    }
    @Test
    fun detectsUtf16LittleEndianBomWhenContentTypeOmitsCharset() {
        val xml = """<?xml version="1.0" encoding="UTF-16"?><rss version="2.0"><channel><title>UTF-16 Podcast</title><item><title>Episode</title><enclosure url="https://8.8.8.8/episode.mp3" type="audio/mpeg"/></item></channel></rss>"""
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bytes.toResponseBody("application/rss+xml".toMediaType()))
                    .build()
            }
            .build()
        val feedClient = OkHttpFeedHttpClient(
            clientOverride = client,
            validateUrl = FeedUrlPolicy::normalize,
        )

        val body = feedClient.fetch("https://anchor.example.test/feed.xml", null, null).body

        assertEquals("UTF-16 Podcast", FeedParser.parse(body.orEmpty()).title)
    }

    @Test
    fun detectsUtf16BigEndianSignatureWithoutBom() {
        val xml = """<?xml version="1.0" encoding="UTF-16"?><rss version="2.0"><channel><title>Big Endian Podcast</title><item><title>Episode</title><enclosure url="https://8.8.8.8/episode.mp3" type="audio/mpeg"/></item></channel></rss>"""
        val bytes = xml.toByteArray(Charsets.UTF_16BE)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bytes.toResponseBody("application/rss+xml".toMediaType()))
                    .build()
            }
            .build()
        val feedClient = OkHttpFeedHttpClient(
            clientOverride = client,
            validateUrl = FeedUrlPolicy::normalize,
        )

        val body = feedClient.fetch("https://anchor.example.test/feed.xml", null, null).body

        assertEquals("Big Endian Podcast", FeedParser.parse(body.orEmpty()).title)
    }

}
