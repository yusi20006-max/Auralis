package com.auralis.app.data

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Mp4ChapterParserTest {

    @Test
    fun parsesFfmpegNeroChapterAtomAndInfersSixChapterStarts() {
        val chapters = listOf(
            0L to "فصل ۱",
            180_000L to "فصل ۲",
            360_000L to "فصل ۳",
            540_000L to "فصل ۴",
            720_000L to "فصل ۵",
            900_000L to "فصل ۶",
        )
        val chplPayload = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { output ->
                output.writeInt(0x01000000) // version 1 + flags
                output.writeInt(0) // reserved
                output.writeByte(chapters.size)
                chapters.forEach { (startMs, title) ->
                    val encoded = title.toByteArray(StandardCharsets.UTF_8)
                    output.writeLong(startMs * 10_000L) // 100 ns units
                    output.writeByte(encoded.size)
                    output.write(encoded)
                }
            }
        }.toByteArray()
        val fileBytes = atom("moov", atom("udta", atom("chpl", chplPayload)))
        val parsed = Mp4ChapterParser.parse(ByteArrayInputStream(fileBytes), 1_050_671L)
        assertEquals(6, parsed.size)
        assertEquals(chapters.map { it.first }, parsed.map { it.startMs })
        assertEquals(chapters.map { it.second }, parsed.map { it.title })

        val tempFile = File.createTempFile("auralis-chapters-", ".m4b")
        try {
            tempFile.writeBytes(fileBytes)
            val seekableParsed = RandomAccessFile(tempFile, "r").use {
                Mp4ChapterParser.parse(it, 1_050_671L)
            }
            assertEquals(parsed, seekableParsed)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun rejectsMarkersOutsideDurationAndKeepsStrictlyIncreasingStarts() {
        val normalized = AudioChapterValidation.normalize(
            listOf(
                AudioChapter(180_000L, "فصل ۲"),
                AudioChapter(0L, "فصل ۱"),
                AudioChapter(180_000L, "تکراری"),
                AudioChapter(500_000L, "خارج از محدوده"),
            ),
            durationMs = 360_000L,
        )
        assertEquals(listOf(0L, 180_000L), normalized.map { it.startMs })
        assertTrue(normalized.zipWithNext().all { (a, b) -> a.startMs < b.startMs })
    }

    @Test
    fun emptyDurationDoesNotCreateUnboundedChapterMarkers() {
        assertTrue(AudioChapterValidation.normalize(listOf(AudioChapter(0L, "فصل ۱")), 0L).isEmpty())
    }

    @Test
    fun chapterJsonRoundTripsAndIgnoresInvalidPayload() {
        val original = listOf(AudioChapter(0L, "فصل ۱"), AudioChapter(180_000L, "فصل ۲"))
        assertEquals(original, AudioChapterJson.decode(AudioChapterJson.encode(original)))
        assertTrue(AudioChapterJson.decode("not-json").isEmpty())
        assertTrue(AudioChapterJson.decode("[]").isEmpty())
    }

    private fun atom(type: String, payload: ByteArray): ByteArray =
        ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { output ->
                output.writeInt(payload.size + 8)
                output.write(type.toByteArray(StandardCharsets.US_ASCII))
                output.write(payload)
            }
        }.toByteArray()
}