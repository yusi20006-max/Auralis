package com.auralis.app.data.download

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.core.content.FileProvider
import java.io.File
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
        cancelFlags.remove(identity)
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
        val partial = File(root, opaqueName(key) + ".part")
        if (partial.exists() && !partial.delete()) return false

        val target = fileForKey(key)
        if (target.exists() && !target.delete()) return false

        cancelFlags.remove(identity)
        return !target.exists() && !partial.exists()
    }

    fun cancel(remoteId: String) =
        cancel(sourceId = null, remoteId = remoteId)

    override fun cancel(identity: DownloadIdentity) =
        cancel(identity.sourceId, identity.remoteId)

    fun cancel(sourceId: String?, remoteId: String) {
        val identity = DownloadIdentity(sourceId, remoteId)
        synchronized(cancelFlags) {
            cancelFlags.getOrPut(identity) { AtomicBoolean(false) }.set(true)
        }
    }

    fun clearCancel(remoteId: String) =
        clearCancel(sourceId = null, remoteId = remoteId)

    fun clearCancel(sourceId: String?, remoteId: String) {
        cancelFlags[DownloadIdentity(sourceId, remoteId)]?.set(false)
    }

    fun availableBytes(): Long = availableBytesOverride?.invoke() ?: try {
        StatFs(root.absolutePath).availableBytes
    } catch (_: Exception) {
        Long.MAX_VALUE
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

        val free = availableBytes()
        if (free < MIN_FREE_BYTES) {
            cancelFlags.remove(identity, flag)
            throw InsufficientSpaceException(free)
        }

        val target = fileForKey(key)
        val partial = File(root, opaqueName(key) + ".part")
        if (partial.exists()) partial.delete()

        val connection = try {
            openSafeDownloadConnection(url)
        } catch (error: Exception) {
            cancelFlags.remove(identity, flag)
            throw error
        }
        try {
            if (flag.get()) throw DownloadCancelledException(remoteId)
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) {
                throw DownloadHttpException(
                    statusCode = code,
                    retryAfterEpochMillis = RetryAfterParser.parseEpochMillis(
                        connection.getHeaderField("Retry-After"),
                    ),
                )
            }
            val total = connection.contentLengthLong.coerceAtLeast(-1L)
            if (expectedSizeBytes != null && total > 0L && total != expectedSizeBytes) {
                throw DownloadIntegrityException("Content-Length does not match Catalog metadata")
            }
            val requiredBytes = expectedSizeBytes ?: total.takeIf { it > 0L }
            if (requiredBytes != null && free < requiredBytes + MIN_FREE_BYTES) {
                throw InsufficientSpaceException(free)
            }

            var written = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (flag.get()) throw DownloadCancelledException(remoteId)
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        val progressTotal = expectedSizeBytes ?: total
                        if (progressTotal > 0L && onProgress != null) {
                            onProgress((written.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }

            if (flag.get()) throw DownloadCancelledException(remoteId)
            if (written <= MIN_VALID_BYTES) {
                throw DownloadIntegrityException("Downloaded media is too small")
            }
            if (total > 0L && written != total) {
                throw DownloadIntegrityException("Downloaded bytes do not match Content-Length")
            }
            if (expectedSizeBytes != null && written != expectedSizeBytes) {
                throw DownloadIntegrityException("Downloaded bytes do not match Catalog metadata")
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
            if (!target.isFile || target.length() <= MIN_VALID_BYTES ||
                (expectedSizeBytes != null && target.length() != expectedSizeBytes)
            ) {
                target.delete()
                throw DownloadIntegrityException("Final file validation failed")
            }
            return contentUri(target)
        } catch (e: DownloadCancelledException) {
            partial.delete()
            throw e
        } catch (e: Exception) {
            partial.delete()
            throw e
        } finally {
            connection.disconnect()
            cancelFlags.remove(identity, flag)
        }
    }

    private fun openSafeDownloadConnection(url: String): HttpURLConnection {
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
            if (!isAllowedDownloadUrl(next) || !sameOrigin(initial, next)) {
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

class InsufficientSpaceException(val availableBytes: Long) :
    Exception("Insufficient space: $availableBytes")

class DownloadIntegrityException(message: String) : Exception(message)


class DownloadHttpException(
    val statusCode: Int,
    val retryAfterEpochMillis: Long?,
) : Exception("HTTP $statusCode")
