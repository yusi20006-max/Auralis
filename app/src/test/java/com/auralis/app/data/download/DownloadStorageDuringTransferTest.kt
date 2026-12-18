package com.auralis.app.data.download

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadStorageDuringTransferTest {
    @Test
    fun lowStorageDuringStreamStopsTransferAndPreservesValidatedPartial() {
        val payload = ByteArray(256) { index -> (index % 127).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val probes = AtomicInteger()
        val store = PrivateDownloadStore(context) {
            // Initial preflight and first streamed chunk have room. Storage is then exhausted.
            if (probes.incrementAndGet() <= 2) Long.MAX_VALUE / 4 else 0L
        }
        val identity = DownloadIdentity("catalog:auralis", "low-space-midstream-${System.nanoTime()}")
        val partial = store.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = store.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = store.fileForIdentity(identity.sourceId, identity.remoteId)

        ServerSocket(0).use { server ->
            val serving = thread(isDaemon = true, name = "download-low-storage-server") {
                try {
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                        while (reader.readLine()?.isNotEmpty() == true) Unit
                        val output = socket.getOutputStream()
                        output.write(
                            ("HTTP/1.1 200 OK\r\n" +
                                "Content-Type: audio/mpeg\r\n" +
                                "ETag: \"stable-v1\"\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                        )
                        output.write(payload, 0, 128)
                        output.flush()
                        Thread.sleep(150)
                        output.write(payload, 128, payload.size - 128)
                        output.flush()
                    }
                } catch (_: Exception) {
                    // The client is expected to close the response after detecting low storage.
                }
            }

            try {
                assertThrows(InsufficientSpaceException::class.java) {
                    store.download(
                        identity,
                        "http://127.0.0.1:${server.localPort}/episode.mp3",
                        expectedSizeBytes = payload.size.toLong(),
                        expectedSha256 = sha256(payload),
                    )
                }
            } finally {
                serving.join(2_000)
            }
        }

        try {
            assertTrue("the strong-ETag partial must remain resumable", partial.isFile)
            assertEquals(128L, partial.length())
            assertTrue("resume metadata must be retained", metadata.isFile)
            assertFalse("an incomplete transfer must never be promoted", target.exists())
            assertTrue("storage must be checked again during streaming", probes.get() >= 3)
        } finally {
            store.deleteExact(identity)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }
}
