package com.auralis.app.data.download

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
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
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.security.MessageDigest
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
    fun exactDeleteRemovesPartialAndResumeMetadata() {
        val sourceId = "catalog:auralis"
        val remoteId = "resume-cleanup-${System.nanoTime()}"
        val partial = store.partialFileForIdentity(sourceId, remoteId)
        val metadata = store.resumeMetadataFileForIdentity(sourceId, remoteId)
        val metadataTemporary = File(metadata.parentFile, metadata.name + ".tmp")
        partial.parentFile?.mkdirs()
        partial.writeBytes(ByteArray(128) { 3 })
        metadata.writeText("etag=v1")
        metadataTemporary.writeText("temporary")

        assertTrue(store.deleteExact(sourceId, remoteId))

        assertFalse(partial.exists())
        assertFalse(metadata.exists())
        assertFalse(metadataTemporary.exists())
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
    fun lowStorageRejectsDownloadBeforeOpeningNetworkConnection() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val lowStorageStore = PrivateDownloadStore(context) { 0L }
        val identity = DownloadIdentity("catalog:auralis", "low-space-${System.nanoTime()}")

        ServerSocket(0).use { server ->
            server.soTimeout = 250
            assertThrows(InsufficientSpaceException::class.java) {
                lowStorageStore.download(
                    identity,
                    "http://127.0.0.1:${server.localPort}/episode.mp3",
                    expectedSizeBytes = 256L,
                    expectedSha256 = "a".repeat(64),
                )
            }
            assertThrows(SocketTimeoutException::class.java) {
                server.accept().use { socket ->
                    // Any accepted connection would mean the storage guard ran too late.
                }
            }
        }

        assertFalse(lowStorageStore.partialFileForIdentity(identity.sourceId, identity.remoteId).exists())
        assertFalse(lowStorageStore.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId).exists())
        assertFalse(lowStorageStore.fileForIdentity(identity.sourceId, identity.remoteId).exists())
    }

    @Test
    fun availableBytesIsNonNegative() {
        assertTrue(store.availableBytes() >= 0L)
    }

    @Test
    fun availableBytesFailsClosedWhenStorageProbeThrows() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val unavailableStore = PrivateDownloadStore(context) {
            throw IllegalStateException("storage probe unavailable")
        }

        assertEquals(0L, unavailableStore.availableBytes())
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

    @Test
    fun serverRetryAfterIsPreservedForTemporaryDownloadFailure() {
        val remoteId = "retry-after-${System.nanoTime()}"
        val sourceId = "catalog:auralis"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val downloadStore = PrivateDownloadStore(context) {
            16L * 1024L * 1024L
        }
        val partial = downloadStore.partialFileForIdentity(sourceId, remoteId)
        val target = downloadStore.fileForIdentity(sourceId, remoteId)
        val server = ServerSocket(0)
        val worker = thread(isDaemon = true, name = "download-retry-after-test-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Consume request headers before returning the retry instruction.
                    }
                    socket.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 503 Service Unavailable\r\n" +
                                "Retry-After: 120\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                        )
                        flush()
                    }
                }
            } catch (_: Exception) {
                // Client disconnect during cleanup is harmless.
            }
        }

        val before = System.currentTimeMillis()
        try {
            val failure = assertThrows(DownloadHttpException::class.java) {
                downloadStore.download(
                    sourceId,
                    remoteId,
                    "http://127.0.0.1:${server.localPort}/episode.mp3",
                )
            }
            val after = System.currentTimeMillis()

            assertEquals(503, failure.statusCode)
            assertTrue(failure.retryAfterEpochMillis != null)
            assertTrue(failure.retryAfterEpochMillis!! >= before + 119_000L)
            assertTrue(failure.retryAfterEpochMillis!! <= after + 121_000L)
            assertFalse("failed response must not leave a partial file", partial.exists())
            assertFalse("failed response must not create a completed file", target.exists())
        } finally {
            server.close()
            worker.join(2_000)
        }
    }

    @Test
    fun downloadPromotesOnlyWhenExpectedSizeAndSha256Match() {
        val payload = ByteArray(256) { index -> (index % 127).toByte() }
        val expectedSha = sha256(payload)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verifiedStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "verified-${System.nanoTime()}")

        try {
            LocalAudioServer(payload).use { server ->
                val uri = verifiedStore.download(identity, server.url, payload.size.toLong(), expectedSha)
                val target = verifiedStore.fileForIdentity(identity.sourceId, identity.remoteId)
                assertNotNull(uri)
                assertTrue(target.isFile)
                assertEquals(payload.size.toLong(), target.length())
                assertEquals(expectedSha, sha256(target.readBytes()))
            }
        } finally {
            verifiedStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun sha256MismatchDeletesPartialAndPreservesPreviousValidDownload() {
        val payload = ByteArray(256) { 5 }
        val previous = ByteArray(256) { 9 }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verifiedStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "bad-hash-${System.nanoTime()}")
        val target = verifiedStore.fileForIdentity(identity.sourceId, identity.remoteId)
        val partial = verifiedStore.partialFileForIdentity(identity.sourceId, identity.remoteId)
        target.parentFile?.mkdirs()
        target.writeBytes(previous)

        try {
            LocalAudioServer(payload).use { server ->
                assertThrows(DownloadIntegrityException::class.java) {
                    verifiedStore.download(identity, server.url, payload.size.toLong(), "a".repeat(64))
                }
                assertFalse(partial.exists())
                assertArrayEquals(previous, target.readBytes())
            }
        } finally {
            verifiedStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun contentLengthMismatchIsRejectedBeforePartialPromotion() {
        val payload = ByteArray(256) { 3 }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verifiedStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "bad-size-${System.nanoTime()}")
        val target = verifiedStore.fileForIdentity(identity.sourceId, identity.remoteId)
        val partial = verifiedStore.partialFileForIdentity(identity.sourceId, identity.remoteId)

        try {
            LocalAudioServer(payload).use { server ->
                assertThrows(DownloadIntegrityException::class.java) {
                    verifiedStore.download(identity, server.url, payload.size.toLong() + 1L, sha256(payload))
                }
                assertFalse(partial.exists())
                assertFalse(target.exists())
            }
        } finally {
            verifiedStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun downloaderFollowsSameOriginRedirectAndVerifiesFinalBytes() {
        val payload = ByteArray(256) { index -> (index % 101).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verifiedStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "redirect-ok-${System.nanoTime()}")
        try {
            RedirectAudioServer(location = "/final", payload = payload, acceptSecondRequest = true).use { server ->
                val uri = verifiedStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                assertNotNull(uri)
                assertTrue(server.secondRequestLine.startsWith("GET /final"))
                assertEquals(payload.size.toLong(), verifiedStore.fileForIdentity(identity.sourceId, identity.remoteId).length())
            }
        } finally {
            verifiedStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun downloaderRejectsCrossOriginRedirectAndDoesNotCreatePartialFile() {
        val payload = ByteArray(256) { 7 }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verifiedStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "redirect-rejected-${System.nanoTime()}")
        val partial = verifiedStore.partialFileForIdentity(identity.sourceId, identity.remoteId)
        try {
            RedirectAudioServer(
                location = "https://example.invalid/audio.mp3",
                payload = payload,
                acceptSecondRequest = false,
            ).use { server ->
                assertThrows(DownloadIntegrityException::class.java) {
                    verifiedStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertFalse(partial.exists())
            }
        } finally {
            verifiedStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun googleDriveRedirectAllowlistAcceptsOnlyExactHttpsHostPair() {
        assertTrue(
            PrivateDownloadStore.isAllowedGoogleDriveRedirect(
                java.net.URL("https://drive.google.com/uc?export=download&id=test"),
                java.net.URL("https://drive.usercontent.google.com/download?id=test&export=download"),
            ),
        )
        assertFalse(
            PrivateDownloadStore.isAllowedGoogleDriveRedirect(
                java.net.URL("https://drive.google.com/uc?id=test"),
                java.net.URL("https://evil.example/download"),
            ),
        )
        assertFalse(
            PrivateDownloadStore.isAllowedGoogleDriveRedirect(
                java.net.URL("https://drive.google.com/uc?id=test"),
                java.net.URL("http://drive.usercontent.google.com/download?id=test"),
            ),
        )
        assertFalse(
            PrivateDownloadStore.isAllowedGoogleDriveRedirect(
                java.net.URL("https://drive.google.com:8443/uc?id=test"),
                java.net.URL("https://drive.usercontent.google.com/download?id=test"),
            ),
        )
        assertFalse(
            PrivateDownloadStore.isAllowedGoogleDriveRedirect(
                java.net.URL("https://drive.google.com/uc?id=test"),
                java.net.URL("https://user@drive.usercontent.google.com/download?id=test"),
            ),
        )
    }

    @Test
    fun interruptedDownloadWithoutStrongEtagRestartsFromZero() {
        val payload = ByteArray(256) { index -> (index % 113).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storeWithoutResume = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "no-etag-${System.nanoTime()}")
        val partial = storeWithoutResume.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = storeWithoutResume.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = storeWithoutResume.fileForIdentity(identity.sourceId, identity.remoteId)

        try {
            RangeAudioServer(payload, secondMode = "full", includeEtag = false).use { server ->
                assertThrows(Exception::class.java) {
                    storeWithoutResume.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertFalse("partial bytes without a strong ETag must be discarded", partial.exists())
                assertFalse("resume metadata must not exist without a strong ETag", metadata.exists())

                val uri = storeWithoutResume.download(identity, server.url, payload.size.toLong(), sha256(payload))

                assertNotNull(uri)
                assertNull(server.secondRangeHeader)
                assertNull(server.secondIfRangeHeader)
                assertArrayEquals(payload, target.readBytes())
                assertFalse(partial.exists())
                assertFalse(metadata.exists())
            }
        } finally {
            storeWithoutResume.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun interruptedDownloadResumesUsingRangeAndStrongEtag() {
        val payload = ByteArray(256) { index -> (index % 127).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val resumableStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "resume-${System.nanoTime()}")
        val partial = resumableStore.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = resumableStore.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = resumableStore.fileForIdentity(identity.sourceId, identity.remoteId)

        try {
            RangeAudioServer(payload, secondMode = "range").use { server ->
                assertThrows(Exception::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertEquals(128L, partial.length())
                assertTrue(metadata.isFile)

                val uri = resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))

                assertNotNull(uri)
                assertEquals("bytes=128-", server.secondRangeHeader)
                assertEquals("\"v1\"", server.secondIfRangeHeader)
                assertArrayEquals(payload, target.readBytes())
                assertFalse(partial.exists())
                assertFalse(metadata.exists())
            }
        } finally {
            resumableStore.delete(identity.sourceId, identity.remoteId)
            metadata.delete()
        }
    }

    @Test
    fun serverIgnoringRangeRestartsFromZeroInsteadOfAppending() {
        val payload = ByteArray(256) { index -> (index % 97).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val resumableStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "range-ignored-${System.nanoTime()}")
        val target = resumableStore.fileForIdentity(identity.sourceId, identity.remoteId)

        try {
            RangeAudioServer(payload, secondMode = "full").use { server ->
                assertThrows(Exception::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                val uri = resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                assertNotNull(uri)
                assertEquals("bytes=128-", server.secondRangeHeader)
                assertArrayEquals(payload, target.readBytes())
            }
        } finally {
            resumableStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    @Test
    fun invalidContentRangeIsRejectedAndPartialMetadataAreRemoved() {
        val payload = ByteArray(256) { index -> (index % 89).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val resumableStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "range-invalid-${System.nanoTime()}")
        val partial = resumableStore.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = resumableStore.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = resumableStore.fileForIdentity(identity.sourceId, identity.remoteId)

        try {
            RangeAudioServer(payload, secondMode = "bad-range").use { server ->
                assertThrows(Exception::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertThrows(DownloadIntegrityException::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertFalse(partial.exists())
                assertFalse(metadata.exists())
                assertFalse(target.exists())
            }
        } finally {
            resumableStore.delete(identity.sourceId, identity.remoteId)
            metadata.delete()
        }
    }

    @Test
    fun rangeNotSatisfiableRejectsPartialAndCleansResumeMetadata() {
        val payload = ByteArray(256) { index -> (index % 83).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val resumableStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }
        val identity = DownloadIdentity("catalog:auralis", "range-416-${System.nanoTime()}")
        val partial = resumableStore.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val metadata = resumableStore.resumeMetadataFileForIdentity(identity.sourceId, identity.remoteId)
        val target = resumableStore.fileForIdentity(identity.sourceId, identity.remoteId)

        try {
            RangeAudioServer(payload, secondMode = "range-416").use { server ->
                assertThrows(Exception::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertThrows(DownloadIntegrityException::class.java) {
                    resumableStore.download(identity, server.url, payload.size.toLong(), sha256(payload))
                }
                assertEquals("bytes=128-", server.secondRangeHeader)
                assertFalse(partial.exists())
                assertFalse(metadata.exists())
                assertFalse(target.exists())
            }
        } finally {
            resumableStore.delete(identity.sourceId, identity.remoteId)
            metadata.delete()
        }
    }

    private class RangeAudioServer(
        private val payload: ByteArray,
        private val secondMode: String,
        private val includeEtag: Boolean = true,
    ) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/episode.mp3"
        @Volatile var secondRangeHeader: String? = null
            private set
        @Volatile var secondIfRangeHeader: String? = null
            private set
        private val worker = thread(isDaemon = true, name = "download-range-test-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Consume initial request headers.
                    }
                    val output = socket.getOutputStream()
                    output.write(
                        ("HTTP/1.1 200 OK\r\n" +
                            "Content-Type: audio/mpeg\r\n" +
                            (if (includeEtag) "ETag: \"v1\"\r\n" else "") +
                            "Content-Length: ${payload.size}\r\n" +
                            "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                    )
                    output.write(payload, 0, 128)
                    output.flush()
                }

                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    reader.readLine()
                    val headers = linkedMapOf<String, String>()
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

                    val status: Int
                    val contentRange: String?
                    val body: ByteArray
                    when (secondMode) {
                        "range" -> {
                            status = 206
                            contentRange = "bytes 128-${payload.lastIndex}/${payload.size}"
                            body = payload.copyOfRange(128, payload.size)
                        }
                        "bad-range" -> {
                            status = 206
                            contentRange = "bytes 0-127/${payload.size}"
                            body = payload.copyOfRange(0, 128)
                        }
                        "range-416" -> {
                            status = 416
                            contentRange = "bytes */${payload.size}"
                            body = ByteArray(0)
                        }
                        else -> {
                            status = 200
                            contentRange = null
                            body = payload
                        }
                    }
                    val output = socket.getOutputStream()
                    val response = buildString {
                        val reason = when (status) {
                            206 -> "Partial Content"
                            416 -> "Range Not Satisfiable"
                            else -> "OK"
                        }
                        append("HTTP/1.1 $status $reason\r\n")
                        append("Content-Type: audio/mpeg\r\n")
                        if (includeEtag) append("ETag: \"v1\"\r\n")
                        if (contentRange != null) append("Content-Range: $contentRange\r\n")
                        append("Content-Length: ${body.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(response.toByteArray(Charsets.UTF_8))
                    output.write(body)
                    output.flush()
                }
            } catch (_: Exception) {
                // Closing the listener after the expected request sequence is normal.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(2_000)
        }
    }

    @Test
    fun byteProgressReportsUnknownTotalForChunkedResponses() {
        val payload = ByteArray(256) { index -> (index % 101).toByte() }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val progress = mutableListOf<DownloadTransferProgress>()
        val identity = DownloadIdentity("catalog:auralis", "unknown-total-${System.nanoTime()}")
        val progressStore = PrivateDownloadStore(context) { 16L * 1024L * 1024L }

        try {
            UnknownLengthAudioServer(payload).use { server ->
                val uri = progressStore.downloadWithProgress(
                    identity = identity,
                    url = server.url,
                    onTransferProgress = progress::add,
                )

                assertNotNull(uri)
                assertTrue(progress.any { it.bytesDownloaded > 0L && it.totalBytes == null })
                assertEquals(payload.size.toLong(), progress.last().bytesDownloaded)
                assertNull(progress.last().totalBytes)
            }
        } finally {
            progressStore.delete(identity.sourceId, identity.remoteId)
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }

    private class UnknownLengthAudioServer(private val payload: ByteArray) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/episode.mp3"
        private val worker = thread(isDaemon = true, name = "download-unknown-length-test-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Consume request headers.
                    }
                    val output = socket.getOutputStream()
                    output.write(
                        ("HTTP/1.1 200 OK\r\n" +
                            "Content-Type: audio/mpeg\r\n" +
                            "Transfer-Encoding: chunked\r\n" +
                            "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8),
                    )
                    output.write(payload.size.toString(16).toByteArray(Charsets.UTF_8))
                    output.write("\r\n".toByteArray(Charsets.UTF_8))
                    output.write(payload)
                    output.write("\r\n0\r\n\r\n".toByteArray(Charsets.UTF_8))
                    output.flush()
                }
            } catch (_: Exception) {
                // Socket closure after the response is expected.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }

    private class LocalAudioServer(private val payload: ByteArray) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/episode.mp3"
        private val worker = thread(isDaemon = true, name = "download-integrity-test-server") {
            try {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    while (reader.readLine()?.isNotEmpty() == true) {
                        // Consume request headers.
                    }
                    val headers = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: audio/mpeg\r\n" +
                            "Content-Length: ${payload.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8)
                    socket.getOutputStream().apply {
                        write(headers)
                        write(payload)
                        flush()
                    }
                }
            } catch (_: Exception) {
                // Socket closure is expected after the response is consumed.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }

    private class RedirectAudioServer(
        private val location: String,
        private val payload: ByteArray,
        private val acceptSecondRequest: Boolean,
    ) : java.io.Closeable {
        private val server = ServerSocket(0)
        val url = "http://127.0.0.1:${server.localPort}/start"
        @Volatile var secondRequestLine: String = ""
            private set
        private val worker = thread(isDaemon = true, name = "download-redirect-test-server") {
            try {
                repeat(if (acceptSecondRequest) 2 else 1) { requestIndex ->
                    server.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                        val requestLine = reader.readLine().orEmpty()
                        while (reader.readLine()?.isNotEmpty() == true) {
                            // Consume request headers.
                        }
                        if (requestIndex == 1) secondRequestLine = requestLine
                        val output = socket.getOutputStream()
                        if (requestIndex == 0) {
                            val response = "HTTP/1.1 302 Found\r\n" +
                                "Location: $location\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(Charsets.UTF_8))
                        } else {
                            val response = "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: audio/mpeg\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            output.write(response.toByteArray(Charsets.UTF_8))
                            output.write(payload)
                        }
                        output.flush()
                    }
                }
            } catch (_: Exception) {
                // Closing the listener after the expected redirect path is normal.
            }
        }

        override fun close() {
            runCatching { server.close() }
            worker.join(1_000)
        }
    }



    @Test
    fun inspectStorageCountsOwnedFilesAndPreservesUntrackedOpaqueFiles() {
        val suffix = System.nanoTime().toString()
        val identity = DownloadIdentity("catalog:auralis", "inventory-$suffix")
        val completed = store.fileForIdentity(identity.sourceId, identity.remoteId)
        val partial = store.partialFileForIdentity(identity.sourceId, identity.remoteId)
        val unknown = store.fileForIdentity("catalog:unknown", "untracked-$suffix")
        completed.parentFile?.mkdirs()
        completed.writeBytes(ByteArray(256) { 1 })
        partial.writeBytes(ByteArray(128) { 2 })
        unknown.writeBytes(ByteArray(64) { 3 })

        try {
            val snapshot = store.inspectStorage(listOf(identity))

            assertEquals(256L, snapshot.entries[identity]?.completedBytes)
            assertEquals(128L, snapshot.entries[identity]?.partialBytes)
            assertEquals(384L, snapshot.totalBytes)
            assertEquals(1, snapshot.untrackedFileCount)
            assertEquals(64L, snapshot.untrackedBytes)
            assertTrue("untracked file must be preserved", unknown.isFile)
        } finally {
            completed.delete()
            partial.delete()
            unknown.delete()
        }
    }

}
