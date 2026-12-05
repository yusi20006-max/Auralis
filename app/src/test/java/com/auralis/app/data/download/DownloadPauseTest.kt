package com.auralis.app.data.download

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadPauseTest {
    @Test
    fun pausePreservesValidatedPartialAndNextAttemptResumesWithRange() {
        val payload = ByteArray(256) { index -> (index % 127).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "pause-${System.nanoTime()}")
        val partial = store.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = store.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = store.fileForIdentity(identity.sourceId, identity.remoteId)

        RangeAudioServer(payload).use { server ->
            try {
                assertThrows(DownloadPausedException::class.java) {
                    store.download(identity, server.url, payload.size.toLong(), sha256(payload)) { progress ->
                        if (progress > 0f) store.pause(identity)
                    }
                }

                assertEquals(128L, partial.length())
                assertTrue(metadata.isFile)
                assertFalse(target.exists())

                val uri = store.download(identity, server.url, payload.size.toLong(), sha256(payload))
                assertNotNull(uri)
                assertEquals("bytes=128-", server.secondRangeHeader)
                assertEquals("\"v1\"", server.secondIfRangeHeader)
                assertArrayEquals(payload, target.readBytes())
                assertFalse(partial.exists())
                assertFalse(metadata.exists())
            } finally {
                store.deleteExact(identity)
            }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }

    private class RangeAudioServer(private val payload: ByteArray) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/episode.mp3"
        @Volatile var secondRangeHeader: String? = null
            private set
        @Volatile var secondIfRangeHeader: String? = null
            private set

        private val worker = thread(isDaemon = true, name = "download-pause-resume-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) Unit
                    socket.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 200 OK\r\n" +
                                "Content-Type: audio/mpeg\r\n" +
                                "ETag: \"v1\"\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                        )
                        write(payload, 0, 128)
                        flush()
                    }
                }

                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    reader.readLine()
                    val headers = mutableMapOf<String, String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val separator = line.indexOf(':')
                        if (separator > 0) {
                            headers[line.substring(0, separator).trim().lowercase()] =
                                line.substring(separator + 1).trim()
                        }
                    }
                    secondRangeHeader = headers["range"]
                    secondIfRangeHeader = headers["if-range"]
                    val body = payload.copyOfRange(128, payload.size)
                    socket.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 206 Partial Content\r\n" +
                                "Content-Type: audio/mpeg\r\n" +
                                "ETag: \"v1\"\r\n" +
                                "Content-Range: bytes 128-${payload.lastIndex}/${payload.size}\r\n" +
                                "Content-Length: ${body.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                        )
                        write(body)
                        flush()
                    }
                }
            } catch (_: Exception) {
                // Client closure after pause is expected.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(2_000)
        }
    }
}
