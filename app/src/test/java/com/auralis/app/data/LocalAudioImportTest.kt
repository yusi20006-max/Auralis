package com.auralis.app.data

import android.graphics.Bitmap
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LocalAudioImportTest {

    @Test
    fun recognizesCommonAudioMimeAndExtensions() {
        assertTrue(LocalAudioImport.isLikelyAudio("track.mp3", "audio/mpeg"))
        assertTrue(LocalAudioImport.isLikelyAudio("talk.m4a", null))
        assertTrue(LocalAudioImport.isLikelyAudio("book.m4b", null))
        assertTrue(LocalAudioImport.isLikelyAudio("voice.OGG", "application/ogg"))
        assertTrue(LocalAudioImport.isLikelyAudio(null, "audio/wav"))
    }

    @Test
    fun rejectsNonAudio() {
        assertFalse(LocalAudioImport.isLikelyAudio("cover.jpg", "image/jpeg"))
        assertFalse(LocalAudioImport.isLikelyAudio("notes.txt", "text/plain"))
        assertFalse(LocalAudioImport.isLikelyAudio("readme", null))
        assertTrue(LocalAudioImport.isLikelyImage("episode.jpg", null))
        assertTrue(LocalAudioImport.isLikelyImage("cover", "image/png"))
        assertFalse(LocalAudioImport.isLikelyImage("episode.txt", "text/plain"))
    }

    @Test
    fun boundedArtworkReadAcceptsDataAtLimit() {
        val source = byteArrayOf(1, 2, 3, 4)
        assertTrue(
            LocalAudioImport.readBoundedArtwork(ByteArrayInputStream(source), maxBytes = 4)
                ?.contentEquals(source) == true,
        )
    }

    @Test
    fun boundedArtworkReadRejectsDataOverLimit() {
        val source = byteArrayOf(1, 2, 3, 4, 5)
        assertNull(LocalAudioImport.readBoundedArtwork(ByteArrayInputStream(source), maxBytes = 4))
    }

    @Test
    fun artworkNamesAreStableAndResistKnownHashCodeCollision() {
        val first = Uri.parse("content://provider/Aa")
        val second = Uri.parse("content://provider/BB")
        assertEquals(
            LocalAudioImport.artworkFileName(first, "jpg"),
            LocalAudioImport.artworkFileName(first, "jpg"),
        )
        assertNotEquals(
            LocalAudioImport.artworkFileName(first, "jpg"),
            LocalAudioImport.artworkFileName(second, "jpg"),
        )
    }
    @Test
    fun folderScanReportsAudioBeyondTheImportLimit() = runBlocking {
        val root = createTempDir(prefix = "auralis-import-")
        try {
            repeat(205) { index ->
                File(root, "track-$index.mp3").createNewFile()
            }
            val result = LocalAudioImport.collectAudioFiles(
                dir = DocumentFile.fromFile(root),
                maxFiles = 200,
            )
            assertEquals(205, result.totalAudioFiles)
            assertEquals(200, result.files.size)
            assertEquals(5, result.totalAudioFiles - result.files.size)
            assertFalse(result.depthLimitReached)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun artworkNormalizerRejectsCorruptAndOversizedImages() {
        assertNull(LocalAudioImport.normalizeArtwork(byteArrayOf(1, 2, 3, 4, 5)))

        val oversized = Bitmap.createBitmap(8_193, 1, Bitmap.Config.ARGB_8888)
        val bytes = java.io.ByteArrayOutputStream().use { output ->
            oversized.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        oversized.recycle()
        assertNull(LocalAudioImport.normalizeArtwork(bytes))
    }

    @Test
    fun artworkNormalizerDownsamplesValidLargeImages() {
        val source = Bitmap.createBitmap(4_096, 1_024, Bitmap.Config.ARGB_8888)
        val bytes = java.io.ByteArrayOutputStream().use { output ->
            source.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
        source.recycle()

        val normalized = LocalAudioImport.normalizeArtwork(bytes)
        assertTrue(normalized != null && normalized.isNotEmpty())
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(normalized, 0, normalized!!.size, bounds)
        assertTrue(bounds.outWidth <= 2_048)
        assertTrue(bounds.outHeight <= 2_048)
    }

    @Test
    fun folderScanStopsWhenCoroutineIsCancelled() = runBlocking {
        val root = createTempDir(prefix = "auralis-cancel-")
        try {
            File(root, "track.mp3").createNewFile()
            val cancelledJob = Job().apply { cancel() }
            var cancellationObserved = false
            try {
                withContext(cancelledJob) {
                    LocalAudioImport.collectAudioFiles(DocumentFile.fromFile(root), maxFiles = 10)
                }
            } catch (_: CancellationException) {
                cancellationObserved = true
            }
            assertTrue(cancellationObserved)
        } finally {
            root.deleteRecursively()
        }
    }

}
