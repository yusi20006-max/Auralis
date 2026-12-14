package com.auralis.app.data

import java.io.RandomAccessFile
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.InputStream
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
    private const val MAX_STREAM_SCAN_BYTES = 512L * 1024L * 1024L
    private const val MAX_CHPL_ATOM_BYTES = 70_000
    private val containers = setOf("moov", "udta")

    fun parse(file: RandomAccessFile, durationMs: Long): List<AudioChapter> {
        if (durationMs <= 0L || file.length() < 16L) return emptyList()
        return runCatching<List<AudioChapter>> {
            findChpl(file, 0L, file.length(), 0)?.let { AudioChapterValidation.normalize(it, durationMs) }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    /**
     * Streaming fallback for SAF/cloud providers that expose a non-seekable pipe.
     * It scans with a fixed 8-byte window and reads only a bounded chpl atom.
     */
    fun parse(input: InputStream, durationMs: Long): List<AudioChapter> {
        if (durationMs <= 0L) return emptyList()
        return runCatching<List<AudioChapter>> {
            val stream = BufferedInputStream(input)
            val window = ByteArray(8)
            if (!readFully(stream, window)) return emptyList()
            var scanned = 8L
            while (scanned <= MAX_STREAM_SCAN_BYTES) {
                val isChpl = window[4] == 'c'.code.toByte() &&
                    window[5] == 'h'.code.toByte() &&
                    window[6] == 'p'.code.toByte() &&
                    window[7] == 'l'.code.toByte()
                if (isChpl) {
                    val atomSize = ((window[0].toLong() and 0xffL) shl 24) or
                        ((window[1].toLong() and 0xffL) shl 16) or
                        ((window[2].toLong() and 0xffL) shl 8) or
                        (window[3].toLong() and 0xffL)
                    if (atomSize in 17L..MAX_CHPL_ATOM_BYTES.toLong()) {
                        val payload = ByteArray((atomSize - 8L).toInt())
                        if (!readFully(stream, payload)) return emptyList()
                        val parsed = AudioChapterValidation.normalize(
                            parseChplPayload(payload),
                            durationMs,
                        )
                        if (parsed.isNotEmpty()) return parsed
                        scanned += atomSize
                        if (!readFully(stream, window)) return emptyList()
                        scanned += 8L
                        continue
                    }
                }
                System.arraycopy(window, 1, window, 0, 7)
                val next = stream.read()
                if (next < 0) break
                window[7] = next.toByte()
                scanned++
            }
            emptyList()
        }.getOrDefault(emptyList())
    }

    private fun readFully(input: InputStream, target: ByteArray): Boolean {
        var offset = 0
        while (offset < target.size) {
            val count = input.read(target, offset, target.size - offset)
            if (count < 0) return false
            if (count == 0) continue
            offset += count
        }
        return true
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
        val payloadSize = end - start
        if (payloadSize !in 9L..(MAX_CHPL_ATOM_BYTES - 8).toLong()) return emptyList()
        val payload = ByteArray(payloadSize.toInt())
        file.seek(start)
        file.readFully(payload)
        return parseChplPayload(payload)
    }

    private fun parseChplPayload(payload: ByteArray): List<AudioChapter> {
        // FullBox version/flags (4), reserved (4), chapter count (1).
        if (payload.size < 9) return emptyList()
        return runCatching<List<AudioChapter>> {
            DataInputStream(ByteArrayInputStream(payload)).use { input ->
                val versionAndFlags = input.readInt()
                val version = (versionAndFlags ushr 24) and 0xff
                if (version != 1) return emptyList()
                input.readInt() // reserved
                val count = input.readUnsignedByte().coerceAtMost(MAX_CHAPTERS)
                val chapters = ArrayList<AudioChapter>(count)
                for (index in 0 until count) {
                    if (input.available() < 9) break
                    val timestamp100ns = input.readLong()
                    if (timestamp100ns < 0L) break
                    val titleLength = input.readUnsignedByte()
                    if (titleLength > MAX_TITLE_BYTES || input.available() < titleLength) break
                    val titleBytes = ByteArray(titleLength)
                    input.readFully(titleBytes)
                    val title = String(titleBytes, StandardCharsets.UTF_8).trim()
                    val startMs = timestamp100ns / 10_000L
                    if (title.isNotEmpty()) chapters += AudioChapter(startMs, title)
                }
                chapters
            }
        }.getOrDefault(emptyList())
    }
}
