package com.auralis.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Imports local audio with title, duration and artwork extraction.
 *
 * Artwork order:
 * 1. MediaMetadataRetriever.embeddedPicture
 * 2. Manual MP4/M4A `covr` atom parse (many podcast m4a files)
 * 3. Image next to the audio (cover.jpg, folder.png, …)
 *
 * Cached under filesDir/artwork/ and exposed via FileProvider for Coil.
 */
data class FolderImportResult(
    val imported: List<Episode>,
    val failedCount: Int,
    val skippedByLimitCount: Int,
    val depthLimitReached: Boolean,
)

object LocalAudioImport {

    private const val MAX_ARTWORK_SOURCE_BYTES = 8 * 1024 * 1024
    private const val MAX_ARTWORK_OUTPUT_BYTES = 8 * 1024 * 1024
    private const val MAX_ARTWORK_DIMENSION = 8_192
    private const val MAX_ARTWORK_PIXELS = 40_000_000L
    private const val MAX_DECODED_ARTWORK_PIXELS = 4_194_304L
    private const val MAX_DECODED_ARTWORK_DIMENSION = 2_048

    private val audioExtensions = setOf(
        "mp3", "m4a", "m4b", "aac", "ogg", "opus", "wav", "flac", "wma", "mp4",
    )

    private val coverNames = setOf(
        "cover.jpg", "cover.jpeg", "cover.png", "cover.webp",
        "folder.jpg", "folder.jpeg", "folder.png",
        "albumart.jpg", "albumart.jpeg", "albumart.png",
        "album.jpg", "album.jpeg", "album.png",
        "front.jpg", "front.jpeg", "front.png",
        "artwork.jpg", "artwork.jpeg", "artwork.png",
        "poster.jpg", "poster.jpeg", "poster.png",
    )

    private val m4aExtensions = setOf("m4a", "mp4", "aac", "m4b")

    suspend fun importOne(
        context: Context,
        uri: Uri,
        repository: LibraryRepository,
        parentDir: DocumentFile? = null,
    ): Episode = withContext(Dispatchers.IO) {
        val meta = readMetadata(context, uri, parentDir)
        repository.addLocalEpisode(
            uri = uri,
            title = meta.title,
            durationMs = meta.durationMs,
            artworkUri = meta.artworkUri,
            chapters = meta.chapters,
        )
    }

    suspend fun importTree(
        context: Context,
        treeUri: Uri,
        repository: LibraryRepository,
        maxFiles: Int = 200,
    ): FolderImportResult = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: return@withContext FolderImportResult(emptyList(), 0, 0, false)
        val scan = collectAudioFiles(root, maxFiles.coerceAtLeast(0))
        val imported = mutableListOf<Episode>()
        var failedCount = 0
        for ((doc, parent) in scan.files) {
            currentCoroutineContext().ensureActive()
            try {
                imported += importOne(context, doc.uri, repository, parentDir = parent)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failedCount++
            }
        }
        FolderImportResult(
            imported = imported,
            failedCount = failedCount,
            skippedByLimitCount = (scan.totalAudioFiles - scan.files.size).coerceAtLeast(0),
            depthLimitReached = scan.depthLimitReached,
        )
    }

    fun isLikelyAudio(name: String?, mimeType: String?): Boolean {
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        if (mime.startsWith("audio/")) return true
        if (mime == "application/ogg") return true
        val ext = name
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.US)
            .orEmpty()
        return ext in audioExtensions
    }

    internal fun isLikelyImage(name: String?, mimeType: String?): Boolean {
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        if (mime.startsWith("image/")) return true
        val ext = name
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase(Locale.US)
            .orEmpty()
        return ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
    }

    internal data class AudioScanResult(
        val files: List<Pair<DocumentFile, DocumentFile?>>,
        val totalAudioFiles: Int,
        val depthLimitReached: Boolean,
    )

    internal suspend fun collectAudioFiles(
        dir: DocumentFile,
        maxFiles: Int,
        depth: Int = 0,
    ): AudioScanResult {
        currentCoroutineContext().ensureActive()
        if (depth > 6) return AudioScanResult(emptyList(), 0, true)
        val selected = mutableListOf<Pair<DocumentFile, DocumentFile?>>()
        var total = 0
        var depthLimitReached = false
        val children = dir.listFiles() ?: return AudioScanResult(selected, total, false)
        for (child in children) {
            currentCoroutineContext().ensureActive()
            when {
                child.isDirectory -> {
                    val nested = collectAudioFiles(child, maxFiles - selected.size, depth + 1)
                    selected.addAll(nested.files)
                    total += nested.totalAudioFiles
                    depthLimitReached = depthLimitReached || nested.depthLimitReached
                }
                child.isFile && isLikelyAudio(child.name, child.type) -> {
                    total++
                    if (selected.size < maxFiles) selected += child to dir
                }
            }
        }
        return AudioScanResult(selected, total, depthLimitReached)
    }

    private data class LocalMeta(
        val title: String,
        val durationMs: Long,
        val artworkUri: Uri?,
        val chapters: List<AudioChapter>,
    )

    private fun readMetadata(
        context: Context,
        uri: Uri,
        parentDir: DocumentFile?,
    ): LocalMeta {
        val displayName = queryDisplayName(context, uri)
            ?: uri.lastPathSegment
            ?: "فایل صوتی"
        val titleFromName = displayName.substringBeforeLast('.').ifBlank { displayName }
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "")
            .lowercase(Locale.US)

        var durationMs = 0L
        var embeddedTitle: String? = null
        var artworkBytes: ByteArray? = null

        val retriever = MediaMetadataRetriever()
        try {
            if (openRetriever(context, uri, retriever)) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
                embeddedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                val picture = retriever.embeddedPicture
                if (picture != null && picture.isNotEmpty()) {
                    artworkBytes = picture
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        if (artworkBytes == null && (ext in m4aExtensions || looksLikeMpeg4(context, uri))) {
            artworkBytes = extractMp4Cover(context, uri)
        }

        var artworkUri: Uri? = artworkBytes?.let { persistArtworkBytes(context, uri, it) }

        if (artworkUri == null) {
            artworkUri = findFolderCover(context, uri, parentDir)
        }

        val chapters = if (ext in setOf("m4b", "m4a", "mp4") || looksLikeMpeg4(context, uri)) {
            extractMp4Chapters(context, uri, durationMs)
        } else {
            emptyList()
        }

        return LocalMeta(
            title = embeddedTitle ?: titleFromName,
            durationMs = durationMs,
            artworkUri = artworkUri,
            chapters = chapters,
        )
    }

    private fun openRetriever(context: Context, uri: Uri, retriever: MediaMetadataRetriever): Boolean {
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                return true
            }
        } catch (_: Exception) {
        }
        return try {
            retriever.setDataSource(context, uri)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun looksLikeMpeg4(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(12)
                val n = input.read(header)
                if (n < 8) return false
                header[4] == 'f'.code.toByte() &&
                    header[5] == 't'.code.toByte() &&
                    header[6] == 'y'.code.toByte() &&
                    header[7] == 'p'.code.toByte()
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun extractMp4Chapters(context: Context, uri: Uri, durationMs: Long): List<AudioChapter> {
        if (durationMs <= 0L) return emptyList()
        val seekableResult = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                // SAF providers may return a pipe with statSize == -1.
                if (descriptor.statSize < 16L) {
                    null
                } else {
                    RandomAccessFile("/proc/self/fd/${descriptor.fd}", "r").use { file ->
                        Mp4ChapterParser.parse(file, durationMs)
                    }
                }
            }
        }.getOrNull()
        if (seekableResult != null) return seekableResult

        // Stream providers (including cloud document providers) remain supported,
        // even when a provider reports a size but does not expose a seekable descriptor.
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                Mp4ChapterParser.parse(input, durationMs)
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun extractMp4Cover(context: Context, uri: Uri): ByteArray? {
        // SAF providers may expose a non-seekable pipe. In that case skip the
        // manual atom scan rather than copying an arbitrarily large audio file.
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                // statSize is -1 for pipe-backed/non-seekable SAF descriptors.
                // Reopen the live descriptor through procfs only when it is a
                // regular seekable file descriptor.
                if (descriptor.statSize < 16L) {
                    null
                } else {
                    RandomAccessFile("/proc/self/fd/${descriptor.fd}", "r").use { raf ->
                        scanCovrAtom(raf) ?: scanCovrLinear(raf)
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scanCovrAtom(raf: RandomAccessFile): ByteArray? {
        val fileLen = raf.length()
        return walkAtoms(raf, 0L, fileLen, depth = 0)
    }

    private fun walkAtoms(
        raf: RandomAccessFile,
        start: Long,
        end: Long,
        depth: Int,
    ): ByteArray? {
        if (depth > 12) return null
        var offset = start
        while (offset + 8 <= end) {
            raf.seek(offset)
            val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
            val type = readFourCc(raf)
            var header = 8L
            var atomSize = size32
            if (size32 == 1L) {
                if (offset + 16 > end) break
                atomSize = raf.readLong()
                header = 16L
            } else if (size32 == 0L) {
                atomSize = end - offset
            }
            if (atomSize < header || offset + atomSize > end + 1) break

            val dataStart = offset + header
            val dataEnd = offset + atomSize

            when (type) {
                "covr" -> {
                    val fromChild = walkAtoms(raf, dataStart, dataEnd, depth + 1)
                    if (fromChild != null) return fromChild
                    val raw = readAtomPayload(raf, dataStart, dataEnd)
                    if (raw != null && looksLikeImage(raw)) return raw
                }
                "data" -> {
                    if (dataEnd - dataStart >= 8) {
                        raf.seek(dataStart)
                        raf.skipBytes(8)
                        val payloadLen = (dataEnd - dataStart - 8).toInt().coerceAtLeast(0)
                        if (payloadLen in 32..8_000_000) {
                            val payload = ByteArray(payloadLen)
                            raf.readFully(payload)
                            if (looksLikeImage(payload)) return payload
                        }
                    }
                }
                "moov", "udta", "meta", "ilst", "trak", "mdia", "minf", "stbl" -> {
                    val childStart = if (type == "meta") dataStart + 4 else dataStart
                    val found = walkAtoms(raf, childStart.coerceAtMost(dataEnd), dataEnd, depth + 1)
                    if (found != null) return found
                }
            }
            offset += atomSize
        }
        return null
    }

    private fun scanCovrLinear(raf: RandomAccessFile): ByteArray? {
        val len = raf.length()
        if (len > 40_000_000L) return null
        raf.seek(0)
        val reads = mutableListOf(0L to minOf(len, 2_000_000L))
        if (len > 2_000_000L) {
            val start = (len - 2_000_000L).coerceAtLeast(0L)
            reads.add(start to (len - start))
        }
        for ((start, size) in reads) {
            raf.seek(start)
            val buf = ByteArray(size.toInt())
            raf.readFully(buf)
            var i = 0
            while (i + 12 < buf.size) {
                if (buf[i] == 'c'.code.toByte() && buf[i + 1] == 'o'.code.toByte() &&
                    buf[i + 2] == 'v'.code.toByte() && buf[i + 3] == 'r'.code.toByte()
                ) {
                    val abs = start + i + 4
                    val fromData = tryParseDataAtomAt(raf, abs, len)
                    if (fromData != null) return fromData
                }
                i++
            }
        }
        return null
    }

    private fun tryParseDataAtomAt(raf: RandomAccessFile, pos: Long, fileLen: Long): ByteArray? {
        if (pos + 16 > fileLen) return null
        return try {
            raf.seek(pos)
            val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
            val type = readFourCc(raf)
            if (type != "data") return null
            var header = 8L
            var atomSize = size32
            if (size32 == 1L) {
                atomSize = raf.readLong()
                header = 16L
            }
            if (atomSize < header + 8) return null
            val payloadPos = pos + header + 8
            val payloadLen = (atomSize - header - 8).toInt()
            if (payloadLen !in 32..8_000_000) return null
            if (payloadPos + payloadLen > fileLen) return null
            raf.seek(payloadPos)
            val payload = ByteArray(payloadLen)
            raf.readFully(payload)
            if (looksLikeImage(payload)) payload else null
        } catch (_: Exception) {
            null
        }
    }

    private fun readAtomPayload(raf: RandomAccessFile, start: Long, end: Long): ByteArray? {
        val len = (end - start).toInt()
        if (len !in 32..8_000_000) return null
        return try {
            raf.seek(start)
            val bytes = ByteArray(len)
            raf.readFully(bytes)
            if (len > 16 && looksLikeImage(bytes.copyOfRange(8, len))) {
                bytes.copyOfRange(8, len)
            } else if (looksLikeImage(bytes)) {
                bytes
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readFourCc(raf: RandomAccessFile): String {
        val b = ByteArray(4)
        raf.readFully(b)
        return String(b, Charsets.US_ASCII)
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return true
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return true
        }
        if (bytes.size >= 12 &&
            bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte()
        ) {
            return true
        }
        if (bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte()) return true
        return false
    }

    private fun findFolderCover(
        context: Context,
        audioUri: Uri,
        parentDir: DocumentFile?,
    ): Uri? {
        val dir = parentDir
            ?: DocumentFile.fromSingleUri(context, audioUri)?.parentFile
            ?: return null
        val children = dir.listFiles() ?: return null
        val audioName = queryDisplayName(context, audioUri)
            ?.substringBeforeLast('.', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
        val matchingEpisodeImage = audioName?.let { baseName ->
            children.firstOrNull { child ->
                child.isFile &&
                    isLikelyImage(child.name, child.type) &&
                    child.name?.substringBeforeLast('.', missingDelimiterValue = "")
                        ?.equals(baseName, ignoreCase = true) == true
            }
        }
        if (matchingEpisodeImage != null) {
            copyCoverDocument(context, audioUri, matchingEpisodeImage)?.let { return it }
        }
        val namedCover = children.firstOrNull { child ->
            child.isFile && child.name?.lowercase(Locale.US) in coverNames
        }
        return namedCover?.let { copyCoverDocument(context, audioUri, it) }
    }

    private fun copyCoverDocument(context: Context, sourceUri: Uri, cover: DocumentFile): Uri? {
        return try {
            context.contentResolver.openInputStream(cover.uri)?.use { input ->
                val bytes = readBoundedArtwork(input) ?: return null
                persistArtworkBytes(context, sourceUri, bytes)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun readBoundedArtwork(
        input: InputStream,
        maxBytes: Int = MAX_ARTWORK_SOURCE_BYTES,
    ): ByteArray? {
        if (maxBytes <= 0) return null
        val output = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) {
                val single = input.read()
                if (single < 0) break
                if (total == maxBytes) return null
                output.write(single)
                total++
                continue
            }
            if (total + count > maxBytes) return null
            output.write(buffer, 0, count)
            total += count
        }
        return output.toByteArray().takeIf { it.isNotEmpty() }
    }

    internal fun artworkFileName(sourceUri: Uri, extension: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sourceUri.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return "$digest.$extension"
    }

    internal fun normalizeArtwork(bytes: ByteArray): ByteArray? {
        if (bytes.isEmpty() || bytes.size > MAX_ARTWORK_SOURCE_BYTES) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 ||
            width > MAX_ARTWORK_DIMENSION || height > MAX_ARTWORK_DIMENSION ||
            width.toLong() * height.toLong() > MAX_ARTWORK_PIXELS
        ) return null

        var sampleSize = 1
        while (
            (width.toLong() / sampleSize) * (height.toLong() / sampleSize) > MAX_DECODED_ARTWORK_PIXELS ||
            maxOf(width / sampleSize, height / sampleSize) > MAX_DECODED_ARTWORK_DIMENSION
        ) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
        ) ?: return null
        return try {
            ByteArrayOutputStream().use { output ->
                val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!bitmap.compress(format, 88, output)) return null
                output.toByteArray().takeIf {
                    it.isNotEmpty() && it.size <= MAX_ARTWORK_OUTPUT_BYTES
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun persistArtworkBytes(context: Context, sourceUri: Uri, bytes: ByteArray): Uri? {
        return try {
            val normalized = normalizeArtwork(bytes) ?: return null
            val dir = File(context.filesDir, "artwork").apply { mkdirs() }
            val ext = sniffImageExtension(normalized)
            val file = File(dir, artworkFileName(sourceUri, ext))
            file.outputStream().use { it.write(normalized) }
            // Never expose app-private artwork as file://. If FileProvider is
            // unavailable or misconfigured, omit artwork rather than publish an
            // inaccessible URI to Android Auto or another media controller.
            try {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
            } catch (_: Exception) {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sniffImageExtension(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) {
            return "jpg"
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return "png"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte()
        ) {
            return "webp"
        }
        return "jpg"
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme != "content") {
            return uri.lastPathSegment
        }
        return try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column != -1 && cursor.moveToFirst()) {
                        cursor.getString(column)?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                }
        } catch (_: Exception) {
            null
        }
    }
}
