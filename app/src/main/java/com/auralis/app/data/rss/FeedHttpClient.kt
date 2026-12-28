package com.auralis.app.data.rss

import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request

object FeedUrlPolicy {
    fun normalize(raw: String): String {
        val uri = runCatching { URI(raw.trim()) }.getOrElse { throw FeedException.InvalidUrl() }
        if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank() ||
            uri.userInfo != null || uri.fragment != null
        ) throw FeedException.InvalidUrl()
        return uri.toASCIIString()
    }

    fun resolvePublic(host: String): List<InetAddress> {
        val addresses = try {
            InetAddress.getAllByName(host).toList()
        } catch (failure: Exception) {
            throw FeedException.NetworkUnavailable(failure)
        }
        return filterPublicAddresses(addresses)
    }

    /**
     * DNS answers may contain both routable and non-routable records.
     * Never connect to a non-public record, but do not reject a host when
     * at least one independently validated public address is available.
     */
    fun filterPublicAddresses(addresses: List<InetAddress>): List<InetAddress> {
        val publicAddresses = addresses.filter(::isPublicAddress).distinct()
        if (publicAddresses.isEmpty()) throw FeedException.UnsafeDestination()
        return publicAddresses
    }

    fun requirePublicHttps(raw: String): String {
        val normalized = normalize(raw)
        val host = URI(normalized).host?.removePrefix("[")?.removeSuffix("]")
            ?: throw FeedException.InvalidUrl()
        resolvePublic(host)
        return normalized
    }

    fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) return false
        val b = address.address.map { it.toInt() and 0xff }
        if (b.size == 4) {
            val a = b[0]
            val second = b[1]
            val third = b[2]
            if (a == 0 || a == 10 || a == 127 || a >= 224) return false
            if (a == 100 && second in 64..127) return false
            if (a == 169 && second == 254) return false
            if (a == 172 && second in 16..31) return false
            if (a == 192 && (second == 168 || second == 0 && third in setOf(0, 2) || second == 88 && third == 99)) return false
            if (a == 198 && (second in 18..19 || second == 51 && third == 100)) return false
            if (a == 203 && second == 0 && third == 113) return false
        } else if (b.size == 16) {
            val isIpv4Mapped = b.take(10).all { it == 0 } && b[10] == 0xff && b[11] == 0xff
            if (isIpv4Mapped) {
                val mappedIpv4 = InetAddress.getByAddress(
                    b.drop(12).map { it.toByte() }.toByteArray(),
                )
                return isPublicAddress(mappedIpv4)
            }
            if ((b[0] and 0xfe) == 0xfc) return false
            if (b[0] == 0xfe && (b[1] and 0xc0) == 0x80) return false
            if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x0d && b[3] == 0xb8) return false
            if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0 && (b[3] and 0x80) == 0) return false
            if (b[0] == 0x20 && b[1] == 0x02) return false
            if ((b[0] and 0xe0) != 0x20 || b.all { it == 0 }) return false
        }
        return true
    }
}

fun interface FeedHttpClient {
    fun fetch(url: String, etag: String?, lastModified: String?): FeedHttpResponse
}

/**
 * OkHttp's Dns hook validates and returns the exact address set used by the socket
 * connection. This avoids a second, unvalidated DNS lookup between policy check and connect.
 */
class OkHttpFeedHttpClient(
    private val connectTimeoutMs: Long = 15_000,
    private val readTimeoutMs: Long = 30_000,
    private val clientOverride: OkHttpClient? = null,
    private val validateUrl: (String) -> String = FeedUrlPolicy::requirePublicHttps,
) : FeedHttpClient {
    private val client = clientOverride ?: OkHttpClient.Builder()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val addresses = InetAddress.getAllByName(hostname).toList()
                return try {
                    FeedUrlPolicy.filterPublicAddresses(addresses)
                } catch (_: FeedException.UnsafeDestination) {
                    throw UnknownHostException("Non-public destination")
                }
            }
        })
        .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override fun fetch(url: String, etag: String?, lastModified: String?): FeedHttpResponse {
        var current = validateUrl(url)
        for (redirect in 0..MAX_REDIRECTS) {
            current = validateUrl(current)
            val builder = Request.Builder()
                .url(current)
                .header("Accept", "application/atom+xml, application/rss+xml, application/xml, text/xml;q=0.9, */*;q=0.1")
                .header("User-Agent", "Auralis/0.5 (Android podcast reader)")
            if (!etag.isNullOrBlank()) builder.header("If-None-Match", etag)
            if (!lastModified.isNullOrBlank()) builder.header("If-Modified-Since", lastModified)

            val response = try {
                client.newCall(builder.get().build()).execute()
            } catch (failure: UnknownHostException) {
                if (failure.message == "Non-public destination") throw FeedException.UnsafeDestination()
                throw FeedException.NetworkUnavailable(failure)
            } catch (failure: IOException) {
                throw FeedException.NetworkUnavailable(failure)
            }
            try {
                val responseEtag = response.header("ETag")
                val responseModified = response.header("Last-Modified")
                if (response.code == 304) {
                    return FeedHttpResponse(304, null, responseEtag ?: etag, responseModified ?: lastModified)
                }
                if (response.code in REDIRECT_CODES) {
                    if (redirect == MAX_REDIRECTS) throw FeedException.HttpStatus(response.code)
                    val location = response.header("Location") ?: throw FeedException.HttpStatus(response.code)
                    current = validateUrl(URI(current).resolve(location).toString())
                    continue
                }
                if (!response.isSuccessful) throw FeedException.HttpStatus(response.code)
                val body = response.body ?: throw FeedException.InvalidDocument()
                if (body.contentLength() > MAX_FEED_BYTES) throw FeedException.TooLarge()
                val output = java.io.ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_FEED_BYTES) throw FeedException.TooLarge()
                        output.write(buffer, 0, count)
                    }
                }
                return FeedHttpResponse(
                    response.code,
                    decodeFeedXml(output.toByteArray(), body.contentType()?.charset()),
                    responseEtag,
                    responseModified,
                )
            } finally {
                response.close()
            }
        }
        throw FeedException.HttpStatus(310)
    }

    companion object {
        private const val MAX_FEED_BYTES = 2 * 1024 * 1024
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}


private fun decodeFeedXml(bytes: ByteArray, contentTypeCharset: java.nio.charset.Charset?): String {
    if (bytes.isEmpty()) return ""

    val utf8Bom = bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
    val utf16BeBom = bytes.size >= 2 &&
        bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
    val utf16LeBom = bytes.size >= 2 &&
        bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()
    val utf16BeSignature = bytes.size >= 4 &&
        bytes[0] == 0.toByte() && bytes[1] == 0x3C.toByte() &&
        bytes[2] == 0.toByte() && bytes[3] == 0x3F.toByte()
    val utf16LeSignature = bytes.size >= 4 &&
        bytes[0] == 0x3C.toByte() && bytes[1] == 0.toByte() &&
        bytes[2] == 0x3F.toByte() && bytes[3] == 0.toByte()

    val bomLength = when {
        utf8Bom -> 3
        utf16BeBom || utf16LeBom -> 2
        else -> 0
    }
    val detectedCharset = when {
        utf8Bom -> Charsets.UTF_8
        utf16BeBom || utf16BeSignature -> Charsets.UTF_16BE
        utf16LeBom || utf16LeSignature -> Charsets.UTF_16LE
        else -> null
    }
    val probeCharset = detectedCharset ?: contentTypeCharset ?: Charsets.ISO_8859_1
    val prefixEnd = minOf(bytes.size, bomLength + 512)
    val prefix = bytes.copyOfRange(bomLength, prefixEnd).toString(probeCharset)
    val declared = Regex("""<\?xml[^>]*encoding\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        .find(prefix)?.groupValues?.getOrNull(1)
        ?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() }
    val charset = when {
        contentTypeCharset?.name()?.equals("UTF-16", ignoreCase = true) == true &&
            detectedCharset != null -> detectedCharset
        contentTypeCharset != null -> contentTypeCharset
        detectedCharset != null -> detectedCharset
        else -> declared ?: Charsets.UTF_8
    }
    return bytes.copyOfRange(bomLength, bytes.size).toString(charset)
}
