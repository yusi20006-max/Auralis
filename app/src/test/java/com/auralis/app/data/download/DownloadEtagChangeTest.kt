package com.auralis.app.data.download

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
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
class DownloadEtagChangeTest {
    @Test
    fun changedEtagOnPartialResponseRejectsAppendAndInvalidatesOldPartial() {
        val original = ByteArray(256) { index -> (index % 97).toByte() }
        val changed = ByteArray(256) { index -> ((index + 31) % 113).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "etag-change-${System.nanoTime()}")
        val partial = store.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = store.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = store.fileForIdentity(identity.sourceId, identity.remoteId)

        ChangedEtagServer(original, changed).use { server ->
            try {
                assertThrows(Exception::class.java) {
                    store.download(identity, server.url, original.size.toLong(), sha256(original))
                }
                assertEquals(128L, partial.length())
                assertTrue(metadata.isFile)

                assertThrows(DownloadIntegrityException::class.java) {
                    store.download(identity, server.url, original.size.toLong(), sha256(original))
                }

                assertEquals("bytes=128-", server.secondRange)
                assertEquals("\"v1\"", server.secondIfRange)
                assertFalse("bytes from different representations must not remain resumable", partial.exists())
                assertFalse("stale validator metadata must be removed", metadata.exists())
                assertFalse("mixed-version content must never be promoted", target.exists())
            } finally {
                store.deleteExact(identity)
            }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }

    private class ChangedEtagServer(
        private val firstVersion: ByteArray,
        private val secondVersion: ByteArray,
    ) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/episode.mp3"

        @Volatile var secondRange: String? = null
            private set
        @Volatile var secondIfRange: String? = null
            private set

        private val worker = thread(isDaemon = true, name = "download-etag-change-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) Unit
                    socket.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 200 OK\\r\\n" +
                                "Content-Type: audio/mpeg\\r\\n" +
                                "ETag: \"v1\"\\r\\n" +
                                "Content-Length: ${firstVersion.size}\\r\\n" +
                                "Connection: close\\r\\n\\r\\n").toByteArray(Charsets.UTF_8),
                        )
                        write(firstVersion, 0, 128)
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
                    secondRange = headers["range"]
                    secondIfRange = headers["if-range"]
                    socket.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 206 Partial Content\\r\\n" +
                                "Content-Type: audio/mpeg\\r\\n" +
                                "ETag: \"v2\"\\r\\n" +
                                "Content-Range: bytes 128-255/256\\r\\n" +
                                "Content-Length: 128\\r\\n" +
                                "Connection: close\\r\\n\\r\\n").toByteArray(Charsets.UTF_8),
                        )
                        write(secondVersion, 128, 128)
                        flush()
                    }
                }
            } catch (_: Exception) {
                // Client-side disconnects are expected for the deliberately incomplete first response.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(2_000)
        }
    }
}
