package com.auralis.app.data

import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * Reads the Nero 'chpl' chapter atom used by FFmpeg and many M4B writers.
 *
 * Chapter timestamps in this atom are unsigned 64-bit values in 100 ns units.
 * Parsing is bounded to the MP4 container hierarchy and never scans the media
 * payload, copies the audio file, or guesses chapter boundaries from audio.
 */
internal object Mp4ChapterParser {
    private const val MAX_DEPTH = 12
    private const val MAX_CHAPTERS = 255
    private const val MAX_TITLE_BYTES = 255
    private val containers = setOf("moov", "udta")

    fun parse(file: RandomAccessFile, durationMs: Long): List<AudioChapter> {
        if (durationMs <= 0L || file.length() < 16L) return emptyList()
        return runCatching {
            findChpl(file, 0L, file.length(), 0)?.let { AudioChapterValidation.normalize(it, durationMs) }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun findChpl(
        file: RandomAccessFile,
        start: Long,
        end: Long,
        depth: Int,
    ): List<AudioChapter>? {
        if (depth > MAX_DEPTH) return null
        var offset = start
        while (offset <= end - 8L) {
            file.seek(offset)
            val size32 = file.readInt().toLong() and 0xffffffffL
            val typeBytes = ByteArray(4)
            file.readFully(typeBytes)
            val type = String(typeBytes, StandardCharsets.US_ASCII)
            var headerSize = 8L
            val atomSize = when (size32) {
                0L -> end - offset
                1L -> {
                    if (offset > end - 16L) return null
                    headerSize = 16L
                    file.readLong()
                }
                else -> size32
            }
            if (atomSize < headerSize || atomSize > end - offset) return null
            val payloadStart = offset + headerSize
            val atomEnd = offset + atomSize

            when {
                type == "chpl" -> return parseChpl(file, payloadStart, atomEnd)
                type in containers -> {
                    findChpl(file, payloadStart, atomEnd, depth + 1)?.let { return it }
                }
            }
            offset = atomEnd
        }
        return null
    }

    private fun parseChpl(file: RandomAccessFile, start: Long, end: Long): List<AudioChapter> {
        // FullBox version/flags (4), reserved (4), chapter count (1).
        if (end - start < 9L) return emptyList()
        file.seek(start)
        val versionAndFlags = file.readInt()
        val version = (versionAndFlags ushr 24) and 0xff
        if (version != 1) return emptyList()
        file.readInt() // reserved
        val count = file.readUnsignedByte().coerceAtMost(MAX_CHAPTERS)
        val chapters = ArrayList<AudioChapter>(count)

        repeat(count) {
            if (file.filePointer > end - 9L) return@repeat
            val timestamp100ns = file.readLong()
            if (timestamp100ns < 0L) return@repeat
            val titleLength = file.readUnsignedByte().coerceAtMost(MAX_TITLE_BYTES)
            if (file.filePointer > end - titleLength) return@repeat
            val titleBytes = ByteArray(titleLength)
            file.readFully(titleBytes)
            val title = String(titleBytes, StandardCharsets.UTF_8).trim()
            val startMs = timestamp100ns / 10_000L
            if (title.isNotEmpty()) chapters += AudioChapter(startMs, title)
        }
        return chapters
    }
}
