package com.auralis.app.data.download

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.auralis.app.data.download.DownloadIdentity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivateDownloadStoreTest {

    private lateinit var store: PrivateDownloadStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        store = PrivateDownloadStore(context)
    }

    @Test
    fun missingRemoteIdIsNotDownloaded() {
        assertFalse(store.hasLocalCopy("never-downloaded-${System.nanoTime()}"))
    }

    @Test
    fun deleteRemovesTargetAndPartial() {
        val id = "del-${System.nanoTime()}"
        val target = store.fileForRemoteId(id)
        val partial = store.partialFileForRemoteId(id)
        target.parentFile?.mkdirs()
        target.writeBytes(ByteArray(128) { 1 })
        partial.writeBytes(ByteArray(32) { 2 })
        assertTrue(target.exists())
        assertTrue(partial.exists())

        store.delete(id)

        assertFalse(target.exists())
        assertFalse(partial.exists())
        assertFalse(store.hasLocalCopy(id))
    }

    @Test
    fun sourceSpecificDeleteDoesNotRemoveAmbiguousLegacyFile() {
        val remoteId = "ambiguous-legacy-${System.nanoTime()}"
        val sourceFile = store.fileForIdentity("catalog:auralis", remoteId)
        val legacyFile = store.fileForRemoteId(remoteId)
        sourceFile.parentFile?.mkdirs()
        sourceFile.writeBytes(ByteArray(128) { 3 })
        legacyFile.writeBytes(ByteArray(128) { 4 })

        assertTrue(store.deleteExact("catalog:auralis", remoteId))

        assertFalse("the exact source-owned file should be deleted", sourceFile.exists())
        assertTrue("an ambiguous legacy file must be preserved", legacyFile.exists())
        legacyFile.delete()
    }

    @Test
    fun hasLocalCopyRequiresMoreThanTinyFile() {
        val id = "tiny-${System.nanoTime()}"
        val target = store.fileForRemoteId(id)
        target.parentFile?.mkdirs()
        target.writeBytes(byteArrayOf(1, 2, 3))
        assertFalse(store.hasLocalCopy(id))
        target.delete()
    }

    @Test
    fun hasLocalCopyTrueForValidSizedFile() {
        val id = "ok-${System.nanoTime()}"
        val target = store.fileForRemoteId(id)
        target.parentFile?.mkdirs()
        target.writeBytes(ByteArray(128) { 7 })
        try {
            assertTrue(store.hasLocalCopy(id))
        } finally {
            store.delete(id)
        }
    }

    @Test
    fun opaqueNamesDifferForDifferentRemoteIds() {
        val a = store.fileForRemoteId("episode-a")
        val b = store.fileForRemoteId("episode-b")
        assertTrue(a.name != b.name)
        assertTrue(a.name.startsWith("a_"))
    }

    @Test
    fun availableBytesIsNonNegative() {
        assertTrue(store.availableBytes() >= 0L)
    }

    @Test
    fun sameRemoteIdDifferentSourcesUseDistinctFiles() {
        val remoteId = "shared-remote-${System.nanoTime()}"
        val catalogFile = store.fileForIdentity("catalog:auralis", remoteId)
        val rssFile = store.fileForIdentity("rss:feed-1", remoteId)
        assertNotEquals(catalogFile.absolutePath, rssFile.absolutePath)

        catalogFile.parentFile?.mkdirs()
        catalogFile.writeBytes(ByteArray(128) { 1 })
        rssFile.writeBytes(ByteArray(128) { 2 })
        try {
            assertTrue(store.hasLocalCopy("catalog:auralis", remoteId))
            assertTrue(store.hasLocalCopy("rss:feed-1", remoteId))
            val catalogUri = store.uriForIdentity("catalog:auralis", remoteId)
            val rssUri = store.uriForIdentity("rss:feed-1", remoteId)
            assertNotNull(catalogUri)
            assertNotNull(rssUri)
            assertNotEquals(catalogUri, rssUri)
        } finally {
            store.delete("catalog:auralis", remoteId)
            store.delete("rss:feed-1", remoteId)
        }
    }

    @Test
    fun sourceAwareLookupDoesNotClaimAmbiguousLegacyRemoteIdOnlyFile() {
        val remoteId = "legacy-file-${System.nanoTime()}"
        val legacy = store.fileForRemoteId(remoteId)
        val primary = store.fileForIdentity("catalog:auralis", remoteId)
        legacy.parentFile?.mkdirs()
        legacy.writeBytes(ByteArray(128) { 9 })
        try {
            assertFalse("primary composite path must not exist", primary.exists())
            assertTrue("legacy file remains physically preserved", legacy.isFile)
            assertFalse(
                "unknown source ownership must not be auto-matched",
                store.hasLocalCopy("catalog:auralis", remoteId),
            )
            assertNull(store.uriForIdentity("catalog:auralis", remoteId))
            assertTrue("ambiguous legacy file must not be deleted", legacy.exists())
        } finally {
            legacy.delete()
        }
    }

    @Test
    fun storageKeyIncludesSourceWhenPresent() {
        assertEquals("remote-only", store.storageKey(null, "remote-only"))
        assertEquals("remote-only", store.storageKey("  ", "remote-only"))
        assertEquals("catalog:auralis::ep-1", store.storageKey("catalog:auralis", "ep-1"))
    }
    @Test
    fun cancellationFlagsAreIsolatedByCompositeIdentity() {
        val remoteId = "same-remote-${System.nanoTime()}"
        val catalog = DownloadIdentity("catalog:auralis", remoteId)
        val rss = DownloadIdentity("rss:feed-1", remoteId)
        val field = PrivateDownloadStore::class.java.getDeclaredField("cancelFlags").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val flags = field.get(store) as ConcurrentHashMap<DownloadIdentity, AtomicBoolean>

        store.cancel(catalog)
        assertTrue(flags[catalog]?.get() == true)
        assertNull(flags[rss])

        store.cancel(rss)
        assertTrue(flags[catalog]?.get() == true)
        assertTrue(flags[rss]?.get() == true)

        store.clearCancel(catalog.sourceId, catalog.remoteId)
        assertFalse(flags[catalog]?.get() == true)
        assertTrue(flags[rss]?.get() == true)
        flags.clear()
    }

    @Test
    fun cancelDuringActiveHttpTransferDeletesPartialAndDoesNotPromoteFile() {
        val remoteId = "cancel-mid-stream-${System.nanoTime()}"
        val sourceId = "catalog:auralis"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Robolectric's StatFs may report less than the production safety floor.
        // Inject deterministic free space so this test reaches the HTTP transfer path.
        val downloadStore = PrivateDownloadStore(context) {
            16L * 1024L * 1024L
        }
        val target = downloadStore.fileForIdentity(sourceId, remoteId)
        val partial = downloadStore.partialFileForIdentity(sourceId, remoteId)
        val server = ServerSocket(0)
        val worker = thread(isDaemon = true, name = "download-cancel-test-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Consume request headers before sending the response.
                    }
                    val output = socket.getOutputStream()
                    output.write(
                        ("HTTP/1.1 200 OK\r\n" +
                            "Content-Type: audio/mpeg\r\n" +
                            "Content-Length: 256\r\n" +
                            "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                    )
                    output.write(ByteArray(128) { 7 })
                    output.flush()
                    socket.soTimeout = 2_000
                    runCatching { socket.getInputStream().read() }
                }
            } catch (_: Exception) {
                // Client disconnect is expected after cancellation.
            }
        }

        try {
            org.junit.Assert.assertThrows(DownloadCancelledException::class.java) {
                downloadStore.download(sourceId, remoteId, "http://127.0.0.1:${server.localPort}/episode.mp3") { progress ->
                    if (progress > 0f) downloadStore.cancel(sourceId, remoteId)
                }
            }

            assertFalse("partial download must be removed after cancellation", partial.exists())
            assertFalse("cancelled bytes must never be promoted to the final file", target.exists())
            assertFalse(downloadStore.hasLocalCopy(sourceId, remoteId))
        } finally {
            server.close()
            worker.join(2_000)
        }
    }

}
