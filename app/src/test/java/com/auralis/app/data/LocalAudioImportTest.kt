package com.auralis.app.data

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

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
}
