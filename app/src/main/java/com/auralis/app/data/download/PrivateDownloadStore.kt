package com.auralis.app.data.download

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * App-private audio storage (Issue #15 / Stage 4).
 * - Opaque names derived from stable identity
 * - Primary key: (sourceId, remoteId); ambiguous remoteId-only legacy files are preserved, never auto-matched
 * - Cancel + .part cleanup, free-space guard, final validation
 */
class PrivateDownloadStore(
    private val context: Context,
    /** Injectable free-space probe for deterministic storage-boundary tests. */
    private val availableBytesOverride: (() -> Long)? = null,
) : DownloadStore {

    private val root: File = File(context.filesDir, DIR_NAME).also { it.mkdirs() }
    private val cancelFlags = ConcurrentHashMap<DownloadIdentity, AtomicBoolean>()
    private val pauseFlags = ConcurrentHashMap<DownloadIdentity, AtomicBoolean>()

    fun storageKey(sourceId: String?, remoteId: String): String {
        val sid = sourceId?.trim().orEmpty()
        return if (sid.isEmpty()) remoteId else "$sid::$remoteId"
    }

    fun fileForRemoteId(remoteId: String): File =
        fileForKey(storageKey(null, remoteId))

    fun fileForIdentity(sourceId: String?, remoteId: String): File =
        fileForKey(storageKey(sourceId, remoteId))

    fun partialFileForRemoteId(remoteId: String): File =
        File(root, opaqueName(storageKey(null, remoteId)) + ".part")

    fun partialFileForIdentity(sourceId: String?, remoteId: String): File =
        File(root, opaqueName(storageKey(sourceId, remoteId)) + ".part")

    fun resumeMetadataFileForIdentity(sourceId: String?, remoteId: String): File =
        File(root, opaqueName(storageKey(sourceId, remoteId)) + ".part.meta")

    fun hasLocalCopy(remoteId: String): Boolean =
        hasLocalCopy(sourceId = null, remoteId = remoteId)

    override fun hasLocalCopy(identity: DownloadIdentity): Boolean =
        hasLocalCopy(identity.sourceId, identity.remoteId)

    fun hasLocalCopy(sourceId: String?, remoteId: String): Boolean {
        val primary = fileForIdentity(sourceId, remoteId)
        if (primary.isFile && primary.length() > MIN_VALID_BYTES) return true
        // A remoteId-only legacy file has unknown source ownership. Do not
        // silently attach it to a newly identified source.
        return false
    }

    fun uriForRemoteId(remoteId: String): Uri? =
        uriForIdentity(sourceId = null, remoteId = remoteId)

    override fun uriForIdentity(identity: DownloadIdentity): Uri? =
        uriForIdentity(identity.sourceId, identity.remoteId)

    fun uriForIdentity(sourceId: String?, remoteId: String): Uri? {
        val primary = fileForIdentity(sourceId, remoteId)
        if (primary.isFile && primary.length() > MIN_VALID_BYTES) return contentUri(primary)
        // Do not auto-match ambiguous remoteId-only files to a known source.
        return null
    }

    fun delete(remoteId: String) =
        delete(sourceId = null, remoteId = remoteId)

    fun delete(sourceId: String?, remoteId: String) {
        val identity = DownloadIdentity(sourceId, remoteId)
        val key = storageKey(sourceId, remoteId)
        cancel(identity)
        fileForKey(key).delete()
        File(root, opaqueName(key) + ".part").delete()
        File(root, opaqueName(key) + ".part.meta").delete()
        File(root, opaqueName(key) + ".part.meta.tmp").delete()
        cancelFlags.remove(identity)
        pauseFlags.remove(identity)
        // A source-aware delete must never remove a remoteId-only legacy file:
        // its source ownership is unknown and it may belong to another source.
    }

    /**
     * Deletes only a file whose source identity is known. Returns false when either
     * exact file cannot be removed, allowing the repository to retain its local URI.
     * A null/blank source is deliberately rejected because it aliases legacy storage.
     */
    override fun deleteExact(identity: DownloadIdentity): Boolean {
        val sourceId = identity.sourceId ?: return false
        return deleteExact(sourceId, identity.remoteId)
    }

    fun deleteExact(sourceId: String, remoteId: String): Boolean {
        require(sourceId.isNotBlank()) { "A source identity is required for exact deletion" }
        val identity = DownloadIdentity(sourceId, remoteId)
        val key = storageKey(sourceId, remoteId)
        // LibraryRepository serializes this operation with the identity's download mutex.
        // Do not leave a cancellation flag behind when deleting an already-idle identity.
        val stem = opaqueName(key)
        val partial = File(root, "$stem.part")
        val metadata = File(root, "$stem.part.meta")
        val metadataTemporary = File(root, "$stem.part.meta.tmp")
        // Remove resume state first. If metadata cleanup fails, preserve the valid target file.
        if (metadata.exists() && !metadata.delete()) return false
        if (metadataTemporary.exists() && !metadataTemporary.delete()) return false
        if (partial.exists() && !partial.delete()) return false

        val target = fileForKey(key)
        if (target.exists() && !target.delete()) return false

        cancelFlags.remove(identity)
        pauseFlags.remove(identity)
        return !target.exists() && !partial.exists() && !metadata.exists() && !metadataTemporary.exists()
    }

    fun cancel(remoteId: String) =
        cancel(sourceId = null, remoteId = remoteId)

    override fun cancel(identity: DownloadIdentity) =
        cancel(identity.sourceId, identity.remoteId)

    override fun pause(identity: DownloadIdentity) {
        synchronized(pauseFlags) {
            pauseFlags.getOrPut(identity) { AtomicBoolean(false) }.set(true)
        }
    }

    override fun resume(identity: DownloadIdentity) {
        pauseFlags[identity]?.set(false)
    }

    override fun partialBytes(identity: DownloadIdentity): Long =
        partialFileForIdentity(identity.sourceId, identity.remoteId).takeIf { it.isFile }?.length() ?: 0L

    override fun completedBytes(identity: DownloadIdentity): Long =
        fileForIdentity(identity.sourceId, identity.remoteId).takeIf { it.isFile }?.length() ?: 0L

    /**
     * Inventory only files whose opaque names can be derived from current task identities.
     * Unknown app-shaped files are reported as untracked and are never modified here.
     */
    override fun inspectStorage(identities: Collection<DownloadIdentity>): DownloadStorageSnapshot {
        val knownNames = mutableSetOf<String>()
        val entries = identities.distinct().associateWith { identity ->
            val stem = opaqueName(storageKey(identity.sourceId, identity.remoteId))
            knownNames += stem
            knownNames += "$stem.part"
            knownNames += "$stem.part.meta"
            knownNames += "$stem.part.meta.tmp"

            val completed = File(root, stem).takeIf { it.isFile }?.length() ?: 0L
            val partial = File(root, "$stem.part").takeIf { it.isFile }?.length() ?: 0L
            DownloadFileUsage(
                completedBytes = completed,
                partialBytes = partial,
                hasCompletedFile = completed > MIN_VALID_BYTES,
            )
        }
        val appFilePattern = Regex("""a_[0-9a-f]{32}(?:\.part(?:\.meta(?:\.tmp)?)?)?""")
        val untracked = root.listFiles().orEmpty().filter { file ->
            file.isFile && appFilePattern.matches(file.name) && file.name !in knownNames
        }
        return DownloadStorageSnapshot(
            entries = entries,
            untrackedFileCount = untracked.size,
            untrackedBytes = untracked.sumOf { it.length().coerceAtLeast(0L) },
        )
    }

    override fun hasResumablePartial(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
    ): Boolean {
        val key = storageKey(identity.sourceId, identity.remoteId)
        val stem = opaqueName(key)
        return canResume(
            File(root, stem + ".part"),
            File(root, stem + ".part.meta"),
            url,
            expectedSizeBytes,
            expectedSha256,
        )
    }

    fun cancel(sourceId: String?, remoteId: String) {
        val identity = DownloadIdentity(sourceId, remoteId)
        synchronized(cancelFlags) {
            cancelFlags.getOrPut(identity) { AtomicBoolean(false) }.set(true)
        }
        pauseFlags[identity]?.set(false)
    }

    fun clearCancel(remoteId: String) =
        clearCancel(sourceId = null, remoteId = remoteId)

    fun clearCancel(sourceId: String?, remoteId: String) {
        cancelFlags[DownloadIdentity(sourceId, remoteId)]?.set(false)
    }

    fun availableBytes(): Long = try {
        availableBytesOverride?.invoke() ?: StatFs(root.absolutePath).availableBytes
    } catch (_: Exception) {
        0L
    }

    fun download(
        remoteId: String,
        url: String,
        onProgress: ((Float) -> Unit)? = null,
    ): Uri = downloadVerified(null, remoteId, url, null, null, onProgress)

    override fun download(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        onProgress: ((Float) -> Unit)?,
    ): Uri = downloadVerified(
        identity.sourceId,
        identity.remoteId,
        url,
        expectedSizeBytes,
        expectedSha256,
        onProgress,
    )

    override fun downloadWithProgress(
        identity: DownloadIdentity,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        onTransferProgress: (DownloadTransferProgress) -> Unit,
    ): Uri = downloadVerified(
        identity.sourceId,
        identity.remoteId,
        url,
        expectedSizeBytes,
        expectedSha256,
        onProgress = null,
        onTransferProgress = onTransferProgress,
    )

    fun download(
        sourceId: String?,
        remoteId: String,
        url: String,
        onProgress: ((Float) -> Unit)? = null,
    ): Uri = downloadVerified(sourceId, remoteId, url, null, null, onProgress)

    private fun downloadVerified(
        sourceId: String?,
        remoteId: String,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        onProgress: ((Float) -> Unit)?,
        onTransferProgress: ((DownloadTransferProgress) -> Unit)? = null,
    ): Uri {
        require((expectedSizeBytes == null) == (expectedSha256 == null)) {
            "Expected media size and SHA-256 must be supplied together"
        }
        if (expectedSizeBytes != null) {
            require(expectedSizeBytes > MIN_VALID_BYTES) { "Expected media size is too small" }
            require(SHA256_PATTERN.matches(expectedSha256.orEmpty())) {
                "Expected SHA-256 must be lowercase hexadecimal"
            }
        }

        val identity = DownloadIdentity(sourceId, remoteId)
        val key = storageKey(sourceId, remoteId)
        val flag = synchronized(cancelFlags) {
            cancelFlags.getOrPut(identity) { AtomicBoolean(false) }
        }
        val pauseFlag = synchronized(pauseFlags) {
            pauseFlags.getOrPut(identity) { AtomicBoolean(false) }
        }

        val free = availableBytes()
        if (free < MIN_FREE_BYTES) {
            cancelFlags.remove(identity, flag)
            pauseFlags.remove(identity, pauseFlag)
            throw InsufficientSpaceException(free)
        }

        val target = fileForKey(key)
        val partial = File(root, opaqueName(key) + ".part")
        val metadataFile = File(root, opaqueName(key) + ".part.meta")
        val resumeMetadata = loadResumeMetadata(
            metadataFile,
            partial,
            url,
            expectedSizeBytes,
            expectedSha256,
        )
        val offset = if (resumeMetadata != null) partial.length() else 0L
        if (offset == 0L) {
            partial.delete()
            metadataFile.delete()
        }

        val connection = try {
            openSafeDownloadConnection(
                url = url,
                rangeStart = offset.takeIf { it > 0L },
                ifRange = resumeMetadata?.etag,
            )
        } catch (error: Exception) {
            if (!canResume(partial, metadataFile, url, expectedSizeBytes, expectedSha256)) {
                partial.delete()
                metadataFile.delete()
            }
            cancelFlags.remove(identity, flag)
            pauseFlags.remove(identity, pauseFlag)
            throw error
        }

        try {
            if (flag.get()) throw DownloadCancelledException(remoteId)
            if (pauseFlag.get()) throw DownloadPausedException(remoteId)
            val code = connection.responseCode
            if (code == 416 && offset > 0L) {
                throw DownloadIntegrityException("Server rejected the stored byte range")
            }
            if (code !in 200..299) {
                throw DownloadHttpException(
                    statusCode = code,
                    retryAfterEpochMillis = RetryAfterParser.parseEpochMillis(
                        connection.getHeaderField("Retry-After"),
                    ),
                )
            }

            val responseLength = connection.contentLengthLong
            val append = if (offset > 0L && code == 206) {
                val range = parseContentRange(connection.getHeaderField("Content-Range"))
                    ?: throw DownloadIntegrityException("Invalid Content-Range response")
                if (range.start != offset || range.end < range.start || range.total <= range.end) {
                    throw DownloadIntegrityException("Content-Range does not match the requested offset")
                }
                if (expectedSizeBytes != null && range.total != expectedSizeBytes) {
                    throw DownloadIntegrityException("Resumed media size does not match Catalog metadata")
                }
                val responseEtag = connection.getHeaderField("ETag")
                if (responseEtag != resumeMetadata?.etag) {
                    // A 206 response with a different validator proves that the stored
                    // prefix and returned suffix may belong to different representations.
                    // Invalidate both so a later attempt must start again at byte zero.
                    partial.delete()
                    metadataFile.delete()
                    throw DownloadIntegrityException("Media ETag changed during resume")
                }
                val rangeLength = range.end - range.start + 1L
                if (responseLength >= 0L && responseLength != rangeLength) {
                    throw DownloadIntegrityException("Content-Length does not match Content-Range")
                }
                true
            } else {
                if (code == 206) {
                    throw DownloadIntegrityException("Unexpected partial response without a resume request")
                }
                // A 200 response means the server ignored Range or If-Range no longer matched.
                // Restart from byte zero instead of appending bytes from a different representation.
                partial.delete()
                metadataFile.delete()
                val etag = connection.getHeaderField("ETag")?.trim()
                    ?.takeIf { it.isNotEmpty() && !it.startsWith("W/", ignoreCase = true) }
                if (etag != null) {
                    saveResumeMetadata(
                        metadataFile,
                        url,
                        expectedSizeBytes,
                        expectedSha256,
                        etag,
                    )
                }
                false
            }

            val contentRange = if (append) {
                parseContentRange(connection.getHeaderField("Content-Range"))
                    ?: throw DownloadIntegrityException("Invalid Content-Range response")
            } else {
                null
            }
            val total = contentRange?.total ?: responseLength.coerceAtLeast(-1L)
            if (expectedSizeBytes != null && total > 0L && total != expectedSizeBytes) {
                throw DownloadIntegrityException("Content-Length does not match Catalog metadata")
            }
            val remainingBytes = if (total > 0L) (total - if (append) offset else 0L).coerceAtLeast(0L) else -1L
            if (remainingBytes > 0L && free < remainingBytes + MIN_FREE_BYTES) {
                throw InsufficientSpaceException(free)
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var written = if (append) offset else 0L
            if (append) {
                FileInputStream(partial).use { existing ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = existing.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                }
            }

            var receivedThisResponse = 0L
            onTransferProgress?.invoke(
                DownloadTransferProgress(
                    bytesDownloaded = written,
                    totalBytes = (expectedSizeBytes ?: total).takeIf { it > 0L },
                ),
            )
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (flag.get()) throw DownloadCancelledException(remoteId)
                        if (pauseFlag.get()) throw DownloadPausedException(remoteId)
                        val read = input.read(buffer)
                        if (read <= 0) break
                        // Recheck free space while streaming. The preflight estimate can
                        // become stale when other apps consume storage during this transfer.
                        val availableNow = availableBytes()
                        val expectedTotalBytes = expectedSizeBytes ?: total
                        if (!DownloadStoragePolicy.hasEnoughFreeSpace(
                                availableBytes = availableNow,
                                minimumFreeSpaceBytes = MIN_FREE_BYTES,
                                expectedSizeBytes = expectedTotalBytes.takeIf { it > 0L },
                                bytesAlreadyDownloaded = written + read,
                            )
                        ) {
                            throw InsufficientSpaceException(availableNow)
                        }
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        receivedThisResponse += read
                        val progressTotal = expectedSizeBytes ?: total
                        if (progressTotal > 0L && onProgress != null) {
                            onProgress((written.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f))
                        }
                        onTransferProgress?.invoke(
                            DownloadTransferProgress(
                                bytesDownloaded = written,
                                totalBytes = progressTotal.takeIf { it > 0L },
                            ),
                        )
                    }
                    output.flush()
                }
            }

            if (flag.get()) throw DownloadCancelledException(remoteId)
            if (pauseFlag.get()) throw DownloadPausedException(remoteId)
            if (written <= MIN_VALID_BYTES) {
                throw DownloadIntegrityException("Downloaded media is too small")
            }
            if (responseLength > 0L && receivedThisResponse != responseLength) {
                throw IncompleteDownloadException("The media response ended before Content-Length bytes arrived")
            }
            if (total > 0L && written != total) {
                throw IncompleteDownloadException("The media transfer is incomplete")
            }
            if (expectedSizeBytes != null && written != expectedSizeBytes) {
                if (written < expectedSizeBytes) {
                    throw IncompleteDownloadException("Downloaded bytes are fewer than Catalog metadata")
                }
                throw DownloadIntegrityException("Downloaded bytes exceed Catalog metadata")
            }
            val actualSha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            if (expectedSha256 != null && actualSha256 != expectedSha256) {
                throw DownloadIntegrityException("Downloaded SHA-256 does not match Catalog metadata")
            }

            onProgress?.invoke(1f)
            if (target.exists() && !target.delete()) {
                throw IllegalStateException("Unable to replace previous download")
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = false)
                partial.delete()
            }
            metadataFile.delete()
            if (!target.isFile || target.length() <= MIN_VALID_BYTES ||
                (expectedSizeBytes != null && target.length() != expectedSizeBytes)
            ) {
                target.delete()
                throw DownloadIntegrityException("Final file validation failed")
            }
            return contentUri(target)
        } catch (e: DownloadCancelledException) {
            partial.delete()
            metadataFile.delete()
            throw e
        } catch (e: DownloadPausedException) {
            // Preserve bytes only when URL/content identity and a strong ETag still authorize Range resume.
            if (!canResume(partial, metadataFile, url, expectedSizeBytes, expectedSha256)) {
                partial.delete()
                metadataFile.delete()
            }
            throw e
        } catch (e: DownloadIntegrityException) {
            partial.delete()
            metadataFile.delete()
            throw e
        } catch (e: Exception) {
            // Keep only a partial whose URL, expected content identity and strong ETag
            // are recorded. All other failures clean up rather than risk unsafe append.
            if (!canResume(partial, metadataFile, url, expectedSizeBytes, expectedSha256)) {
                partial.delete()
                metadataFile.delete()
            }
            throw e
        } finally {
            connection.disconnect()
            cancelFlags.remove(identity, flag)
            pauseFlags.remove(identity, pauseFlag)
        }
    }

    private data class ByteRange(val start: Long, val end: Long, val total: Long)

    private data class ResumeMetadata(val etag: String)

    private fun parseContentRange(value: String?): ByteRange? {
        val match = Regex("^bytes (\\d+)-(\\d+)/(\\d+)$")
            .matchEntire(value?.trim().orEmpty()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        return ByteRange(start, end, total)
    }

    private fun loadResumeMetadata(
        metadataFile: File,
        partial: File,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
    ): ResumeMetadata? {
        if (!partial.isFile || partial.length() <= 0L || !metadataFile.isFile) return null
        return runCatching {
            val properties = java.util.Properties()
            metadataFile.inputStream().use { properties.load(it) }
            val matches = properties.getProperty("urlHash") == urlHash(url) &&
                properties.getProperty("expectedSize") == (expectedSizeBytes?.toString() ?: "-") &&
                properties.getProperty("expectedSha256") == (expectedSha256 ?: "-")
            val etag = properties.getProperty("etag")?.trim().orEmpty()
            if (!matches || etag.isEmpty() || etag.startsWith("W/", ignoreCase = true)) {
                null
            } else if (expectedSizeBytes != null && partial.length() >= expectedSizeBytes) {
                null
            } else {
                ResumeMetadata(etag)
            }
        }.getOrNull()
    }

    private fun canResume(
        partial: File,
        metadataFile: File,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
    ): Boolean = loadResumeMetadata(
        metadataFile,
        partial,
        url,
        expectedSizeBytes,
        expectedSha256,
    ) != null

    private fun saveResumeMetadata(
        metadataFile: File,
        url: String,
        expectedSizeBytes: Long?,
        expectedSha256: String?,
        etag: String,
    ) {
        val temporary = File(metadataFile.parentFile, metadataFile.name + ".tmp")
        val properties = java.util.Properties().apply {
            setProperty("urlHash", urlHash(url))
            setProperty("expectedSize", expectedSizeBytes?.toString() ?: "-")
            setProperty("expectedSha256", expectedSha256 ?: "-")
            setProperty("etag", etag)
        }
        temporary.outputStream().use { properties.store(it, "Auralis resumable download metadata") }
        if (metadataFile.exists() && !metadataFile.delete()) {
            temporary.delete()
            throw IllegalStateException("Unable to replace resume metadata")
        }
        if (!temporary.renameTo(metadataFile)) {
            temporary.copyTo(metadataFile, overwrite = true)
            temporary.delete()
        }
    }

    private fun urlHash(url: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    private fun openSafeDownloadConnection(
        url: String,
        rangeStart: Long? = null,
        ifRange: String? = null,
    ): HttpURLConnection {
        val initial = URL(url)
        require(isAllowedDownloadUrl(initial)) {
            "Downloads require HTTPS; HTTP is allowed only for loopback tests"
        }
        var current = initial
        repeat(MAX_REDIRECTS + 1) {
            val candidate = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                requestMethod = "GET"
                if (rangeStart != null && rangeStart > 0L && !ifRange.isNullOrBlank()) {
                    setRequestProperty("Range", "bytes=$rangeStart-")
                    setRequestProperty("If-Range", ifRange)
                }
            }
            val code = try {
                candidate.responseCode
            } catch (failure: Exception) {
                candidate.disconnect()
                throw failure
            }
            if (code !in REDIRECT_CODES) return candidate

            val location = candidate.getHeaderField("Location")
            if (location.isNullOrBlank()) {
                candidate.disconnect()
                throw DownloadIntegrityException("Media redirect is missing Location")
            }
            val next = try {
                URL(current, location)
            } catch (failure: Exception) {
                candidate.disconnect()
                throw DownloadIntegrityException("Media redirect URL is invalid")
            }
            if (!isAllowedDownloadUrl(next) ||
                (!sameOrigin(initial, next) && !isAllowedGoogleDriveRedirect(initial, next))
            ) {
                candidate.disconnect()
                throw DownloadIntegrityException("Media redirect must remain on the original HTTPS origin")
            }
            candidate.disconnect()
            current = next
        }
        throw DownloadIntegrityException("Too many media redirects")
    }

    private fun isAllowedDownloadUrl(url: URL): Boolean = try {
        val uri = url.toURI()
        uri.userInfo == null && !uri.host.isNullOrBlank() && (
            uri.scheme == "https" ||
                (uri.scheme == "http" && uri.host in LOOPBACK_HOSTS)
            )
    } catch (_: Exception) {
        false
    }

    private fun sameOrigin(first: URL, second: URL): Boolean =
        first.protocol.equals(second.protocol, ignoreCase = true) &&
            first.host.equals(second.host, ignoreCase = true) &&
            effectivePort(first) == effectivePort(second)

    private fun effectivePort(url: URL): Int =
        if (url.port >= 0) url.port else url.defaultPort

    private fun fileForKey(key: String): File =
        File(root, opaqueName(key))

    /**
     * Prefer FileProvider content URIs for cross-component safety.
     * Fall back to file:// when the provider is unavailable (misconfigured paths
     * or limited unit-test environments) so local playback still works in-process.
     */
    private fun contentUri(file: File): Uri {
        val canonical = try {
            file.canonicalFile
        } catch (_: Exception) {
            file.absoluteFile
        }
        return try {
            val authority = context.packageName + ".fileprovider"
            FileProvider.getUriForFile(context, authority, canonical)
        } catch (_: IllegalArgumentException) {
            Uri.fromFile(canonical)
        }
    }

    companion object {
        private const val DIR_NAME = "auralis_private"
        private const val MIN_VALID_BYTES = 64L
        private const val MIN_FREE_BYTES = 5L * 1024L * 1024L
        private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1")
        private val SHA256_PATTERN = Regex("^[0-9a-f]{64}$")
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308,
        )

        /** Permit only the observed HTTPS Google Drive download-host handoff. */
        internal fun isAllowedGoogleDriveRedirect(initial: URL, next: URL): Boolean = try {
            val initialUri = initial.toURI()
            val nextUri = next.toURI()
            initialUri.userInfo == null &&
                nextUri.userInfo == null &&
                initial.protocol.equals("https", ignoreCase = true) &&
                initial.host.equals("drive.google.com", ignoreCase = true) &&
                effectiveHttpsPort(initial) == 443 &&
                next.protocol.equals("https", ignoreCase = true) &&
                next.host.equals("drive.usercontent.google.com", ignoreCase = true) &&
                effectiveHttpsPort(next) == 443
        } catch (_: Exception) {
            false
        }

        private fun effectiveHttpsPort(url: URL): Int =
            if (url.port >= 0) url.port else url.defaultPort

        private fun opaqueName(key: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(key.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { b -> "%02x".format(b) }.take(32)
            return "a_$hex"
        }
    }
}

class DownloadCancelledException(val remoteId: String) :
    Exception("Download cancelled: $remoteId")

class DownloadPausedException(val remoteId: String) :
    Exception("Download paused: $remoteId")

class InsufficientSpaceException(val availableBytes: Long) :
    Exception("Insufficient space: $availableBytes")

class DownloadIntegrityException(message: String) : Exception(message)

class IncompleteDownloadException(message: String) : Exception(message)


class DownloadHttpException(
    val statusCode: Int,
    val retryAfterEpochMillis: Long?,
) : Exception("HTTP $statusCode")
