package com.auralis.app.data

import android.content.Context
import android.net.Uri
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogEpisode
import com.auralis.app.data.catalog.CatalogPodcast
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeDao
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.db.DownloadTaskDao
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.search.GlobalSearchIndex
import com.auralis.app.data.db.DownloadTaskStatus
import com.auralis.app.data.download.DownloadCancelledException
import com.auralis.app.data.download.DownloadPausedException
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.data.download.DownloadHttpException
import com.auralis.app.data.download.DownloadStore
import com.auralis.app.data.download.DownloadStorageSnapshot
import com.auralis.app.data.download.DownloadRetryPolicy
import com.auralis.app.data.download.InsufficientSpaceException
import com.auralis.app.data.download.DownloadIntegrityException
import com.auralis.app.data.download.PrivateDownloadStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class LibraryRepository internal constructor(
    private val dao: EpisodeDao,
    private val downloadStore: DownloadStore,
    private val scope: CoroutineScope,
    private val downloadTaskDao: DownloadTaskDao? = null,
) {
    constructor(context: Context) : this(
        AuralisDatabase.get(context).episodeDao(),
        PrivateDownloadStore(context),
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        AuralisDatabase.get(context).downloadTaskDao(),
    )

    val episodes: StateFlow<List<Episode>> = dao.observeAll()
        .map { list -> list.map { it.toEpisode() } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Only explicit members are rendered in Library; download-only records remain addressable. */
    val libraryEpisodes: StateFlow<List<Episode>> = episodes
        .map { list -> list.filter { it.isInLibrary } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Unfinished playback history, independent of Library membership and Downloads. */
    val continueListeningEpisodes: StateFlow<List<Episode>> = dao.observeContinueListening()
        .map { rows -> rows.map { it.toEpisode() } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Durable queue state. The UI observes Room rather than maintaining a parallel in-memory list. */
    val downloadTasks: Flow<List<DownloadTaskEntity>> =
        downloadTaskDao?.observeAll() ?: flowOf(emptyList())

    /**
     * Builds a read-only inventory from actual private files, then marks completed
     * queue rows whose media file is missing. No Library or local-import rows are touched.
     */
    suspend fun inspectDownloadStorage(tasks: List<DownloadTaskEntity>): DownloadStorageSnapshot =
        withContext(Dispatchers.IO) {
            val snapshot = downloadStore.inspectStorage(tasks.map { it.identity() })
            val missingCompleted = tasks.count { task ->
                task.status == DownloadTaskStatus.COMPLETED &&
                    snapshot.entries[task.identity()]?.hasCompletedFile != true
            }
            snapshot.copy(missingCompletedCount = missingCompleted)
        }

    private val _currentEpisodeId = MutableStateFlow<String?>(null)
    val currentEpisodeId: StateFlow<String?> = _currentEpisodeId.asStateFlow()

    private val _downloadingIdentities = MutableStateFlow<Set<DownloadIdentity>>(emptySet())
    val downloadingIdentities: StateFlow<Set<DownloadIdentity>> = _downloadingIdentities.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<DownloadIdentity, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<DownloadIdentity, Float>> = _downloadProgress.asStateFlow()

    private val _downloadSpeeds = MutableStateFlow<Map<DownloadIdentity, Long>>(emptyMap())
    val downloadSpeeds: StateFlow<Map<DownloadIdentity, Long>> = _downloadSpeeds.asStateFlow()

    private val _downloadErrors = MutableStateFlow<Map<DownloadIdentity, String>>(emptyMap())
    val downloadErrors: StateFlow<Map<DownloadIdentity, String>> = _downloadErrors.asStateFlow()

    /** Compatibility summary for the existing app-wide error banner. */
    val lastDownloadError: StateFlow<String?> = _downloadErrors
        .map { errors -> errors.values.lastOrNull() }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // A single identity serializes its own requests; different sources never share a lock.
    private val downloadMutexes = ConcurrentHashMap<DownloadIdentity, Mutex>()
    private val workerInterrupts = ConcurrentHashMap.newKeySet<DownloadIdentity>()
    private val pauseRequests = ConcurrentHashMap.newKeySet<DownloadIdentity>()

    /** Search playable Library members and local/downloaded copies, excluding RSS via the DAO contract. */
    suspend fun searchForPlayback(query: String, limit: Int = 100): List<Episode> {
        val normalized = GlobalSearchIndex.normalize(query)
        if (normalized.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            dao.searchForGlobalSearch(normalized, limit).map { it.toEpisode() }
        }
    }

    suspend fun addLocalEpisode(
        uri: Uri,
        title: String,
        durationMs: Long = 0L,
        artworkUri: Uri? = null,
        chapters: List<AudioChapter> = emptyList(),
    ): Episode {
        val candidate = Episode(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "اپیزود بدون عنوان" },
            podcastName = "Auralis",
            durationMs = durationMs,
            artworkUri = artworkUri,
            localUri = uri,
            isAiGenerated = true,
            sourceId = null,
            chapters = AudioChapterValidation.normalize(chapters, durationMs),
        )
        return dao.getOrInsertLocalEpisode(EpisodeEntity.from(candidate)).toEpisode()
    }

    /**
     * Resolves and durably stores a playable catalog episode without adding Library membership.
     * Playback queue restoration is ID-based, so every queued catalog item must have a Room row.
     */
    suspend fun addOrGetStreamEpisode(
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
    ): Episode = withContext(Dispatchers.IO) {
        val sourceId = CatalogConfig.SOURCE_ID
        val remoteId = catalogEpisode.id
        val identity = DownloadIdentity(sourceId, remoteId)
        val resolvedUrl = CatalogConfig.resolveAudioUrl(catalogEpisode.audioUrl)
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }

        mutex.withLock {
            val privateUri = downloadStore.uriForIdentity(identity)
            val existing = dao.getBySourceAndRemoteId(sourceId, remoteId)
            if (existing != null) {
                // Refresh catalog-owned metadata without replacing the stable row,
                // playback position/history, Library membership, or an existing local copy.
                val updated = existing.copy(
                    title = catalogEpisode.title,
                    podcastName = podcast?.title?.takeIf { it.isNotBlank() } ?: existing.podcastName,
                    description = catalogEpisode.description,
                    durationMs = catalogEpisode.durationMs.takeIf { it > 0L } ?: existing.durationMs,
                    audioUrl = resolvedUrl,
                    localUri = privateUri?.toString() ?: existing.localUri,
                    isAiGenerated = catalogEpisode.isAiGenerated,
                    podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existing.podcastId,
                )
                if (updated != existing) dao.upsert(updated)
                return@withLock updated.toEpisode()
            }

            val episode = Episode(
                id = UUID.randomUUID().toString(),
                title = catalogEpisode.title,
                podcastName = podcast?.title ?: "Auralis",
                description = catalogEpisode.description,
                durationMs = catalogEpisode.durationMs,
                remoteId = remoteId,
                audioUrl = resolvedUrl,
                localUri = privateUri,
                isAiGenerated = catalogEpisode.isAiGenerated,
                sourceId = sourceId,
                podcastId = podcast?.id,
                isInLibrary = false,
            )
            dao.upsert(EpisodeEntity.from(episode))
            episode
        }
    }

    suspend fun addToLibrary(
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
    ): Episode = withContext(Dispatchers.IO) {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, catalogEpisode.id)
        val resolvedUrl = CatalogConfig.resolveAudioUrl(catalogEpisode.audioUrl)
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }

        mutex.withLock {
            // Room is authoritative here. The observed StateFlow can briefly retain
            // a just-deleted row while its invalidation emission is still pending.
            dao.getBySourceAndRemoteId(identity.sourceId!!, identity.remoteId)
                ?.let { existing ->
                    val member = existing.copy(
                        audioUrl = resolvedUrl,
                        isInLibrary = true,
                        podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existing.podcastId,
                    )
                    if (member != existing) dao.upsert(member)
                    return@withLock member.toEpisode()
                }

            val privateUri = downloadStore.uriForIdentity(identity)
            val episode = Episode(
                id = UUID.randomUUID().toString(),
                title = catalogEpisode.title,
                podcastName = podcast?.title ?: "Auralis",
                description = catalogEpisode.description,
                durationMs = catalogEpisode.durationMs,
                remoteId = identity.remoteId,
                audioUrl = resolvedUrl,
                localUri = privateUri,
                isAiGenerated = catalogEpisode.isAiGenerated,
                sourceId = identity.sourceId,
                podcastId = podcast?.id,
                isInLibrary = true,
            )
            dao.upsert(EpisodeEntity.from(episode))
            episode
        }
    }

    /**
     * Removes only the durable Library membership for one exact remote identity.
     * A private download is a separate resource and is deliberately left intact.
     */
    suspend fun removeFromLibrary(identity: DownloadIdentity): Boolean = withContext(Dispatchers.IO) {
        val sourceId = identity.sourceId?.takeIf { it.isNotBlank() } ?: return@withContext false
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }

        mutex.withLock {
            val existing = dao.getBySourceAndRemoteId(sourceId, identity.remoteId)
                ?: return@withLock false
            if (!existing.isInLibrary) return@withLock false
            dao.upsert(existing.copy(isInLibrary = false))
            true
        }
    }

    fun isDownloaded(identity: DownloadIdentity): Boolean =
        downloadStore.hasLocalCopy(identity)

    fun pauseDownload(identity: DownloadIdentity) {
        pauseRequests.add(identity)
        downloadStore.pause(identity)
        val sourceId = identity.sourceId ?: run {
            pauseRequests.remove(identity)
            return
        }
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        scope.launch {
            mutex.withLock {
                if (pauseRequests.contains(identity)) {
                    val taskDao = downloadTaskDao
                    val task = taskDao?.getByIdentity(sourceId, identity.remoteId)
                    if (taskDao != null && task != null && task.status != DownloadTaskStatus.COMPLETED) {
                        taskDao.updateState(
                            sourceId,
                            identity.remoteId,
                            DownloadTaskStatus.PAUSED,
                            downloadStore.partialBytes(identity),
                            task.expectedSizeBytes,
                            null,
                            null,
                            System.currentTimeMillis(),
                        )
                    }
                    pauseRequests.remove(identity)
                }
            }
        }
    }

    /** Stop an in-flight worker without deleting its partial; auto-resume policy is applied by the scheduler. */
    fun interruptDownload(identity: DownloadIdentity) {
        workerInterrupts.add(identity)
        downloadStore.pause(identity)
        val sourceId = identity.sourceId ?: return
        scope.launch {
            val task = downloadTaskDao?.getByIdentity(sourceId, identity.remoteId)
            if (task == null || task.status == DownloadTaskStatus.COMPLETED) {
                workerInterrupts.remove(identity)
                if (task?.status == DownloadTaskStatus.COMPLETED) {
                    downloadStore.resume(identity)
                }
            }
        }
    }

    fun cancelDownload(identity: DownloadIdentity) {
        downloadStore.cancel(identity)
        val sourceId = identity.sourceId ?: return
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        scope.launch {
            mutex.withLock {
                pauseRequests.remove(identity)
                workerInterrupts.remove(identity)
                if (downloadStore.deleteExact(identity)) {
                    val episode = dao.getBySourceAndRemoteId(sourceId, identity.remoteId)
                    if (episode != null) dao.updateLocalUri(episode.id, null)
                    downloadTaskDao?.delete(sourceId, identity.remoteId)
                } else {
                    val task = downloadTaskDao?.getByIdentity(sourceId, identity.remoteId)
                    if (task != null) {
                        downloadTaskDao.updateState(
                            sourceId,
                            identity.remoteId,
                            DownloadTaskStatus.FAILED,
                            downloadStore.partialBytes(identity),
                            task.expectedSizeBytes,
                            "حذف فایل دانلودشده انجام نشد؛ فضای ذخیره‌سازی را بررسی کنید.",
                            null,
                            System.currentTimeMillis(),
                        )
                    }
                }
            }
        }
    }

    /** Persist a new queue item without starting network I/O on the caller's lifecycle. */
    suspend fun enqueueDownload(
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
    ): DownloadTaskEntity? = withContext(Dispatchers.IO) {
        val identity = DownloadIdentity(CatalogConfig.SOURCE_ID, catalogEpisode.id)
        val sourceId = identity.sourceId ?: return@withContext null
        val taskDao = downloadTaskDao ?: return@withContext null
        val url = CatalogConfig.resolveAudioUrl(catalogEpisode.audioUrl)
        if (url.isBlank()) return@withContext null

        if (downloadStore.hasLocalCopy(identity)) {
            downloadEpisodeOffline(identity, catalogEpisode, podcast)
            return@withContext taskDao.getByIdentity(sourceId, identity.remoteId)
        }

        val existingBeforeLock = taskDao.getByIdentity(sourceId, identity.remoteId)
        if (existingBeforeLock?.status == DownloadTaskStatus.DOWNLOADING ||
            existingBeforeLock?.status == DownloadTaskStatus.QUEUED
        ) {
            return@withContext existingBeforeLock
        }

        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        mutex.withLock {
            if (downloadStore.hasLocalCopy(identity)) {
                val current = taskDao.getByIdentity(sourceId, identity.remoteId)
                if (current != null) {
                    val bytes = downloadStore.completedBytes(identity)
                    taskDao.updateState(
                        sourceId,
                        identity.remoteId,
                        DownloadTaskStatus.COMPLETED,
                        bytes,
                        catalogEpisode.sizeBytes ?: bytes,
                        null,
                        null,
                        System.currentTimeMillis(),
                    )
                }
                return@withLock taskDao.getByIdentity(sourceId, identity.remoteId)
            }

            pauseRequests.remove(identity)
            workerInterrupts.remove(identity)
            val now = System.currentTimeMillis()
            val existing = taskDao.getByIdentity(sourceId, identity.remoteId)
            if (existing?.status == DownloadTaskStatus.DOWNLOADING ||
                existing?.status == DownloadTaskStatus.QUEUED
            ) {
                return@withLock existing
            }
            if (existing?.status in setOf(
                    DownloadTaskStatus.PAUSED,
                    DownloadTaskStatus.INTERRUPTED,
                    DownloadTaskStatus.FAILED,
                )
            ) {
                downloadStore.resume(identity)
            }
            val partialBytes = downloadStore.partialBytes(identity)
            val queued = existing?.copy(
                title = catalogEpisode.title,
                podcastName = podcast?.title ?: existing.podcastName,
                description = catalogEpisode.description,
                durationMs = catalogEpisode.durationMs,
                artworkUri = podcast?.coverUrl ?: existing.artworkUri,
                podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existing.podcastId,
                audioUrl = url,
                expectedSizeBytes = catalogEpisode.sizeBytes,
                expectedSha256 = catalogEpisode.sha256,
                status = DownloadTaskStatus.QUEUED,
                bytesDownloaded = partialBytes,
                totalBytes = catalogEpisode.sizeBytes ?: existing.totalBytes,
                errorMessage = null,
                retryAfterEpochMillis = null,
                updatedAtEpochMs = now,
            ) ?: DownloadTaskEntity(
                sourceId = sourceId,
                remoteId = identity.remoteId,
                title = catalogEpisode.title,
                podcastName = podcast?.title ?: "Auralis",
                podcastId = podcast?.id,
                description = catalogEpisode.description,
                durationMs = catalogEpisode.durationMs,
                artworkUri = podcast?.coverUrl,
                audioUrl = url,
                expectedSizeBytes = catalogEpisode.sizeBytes,
                expectedSha256 = catalogEpisode.sha256,
                status = DownloadTaskStatus.QUEUED,
                bytesDownloaded = partialBytes,
                totalBytes = catalogEpisode.sizeBytes,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            taskDao.upsert(queued)
            queued
        }
    }

    /** Queue a source-aware RSS/Atom episode without routing it through CatalogConfig. */
    suspend fun enqueueFeedDownload(episode: Episode, automatic: Boolean = false): DownloadTaskEntity? = withContext(Dispatchers.IO) {
        val sourceId = episode.sourceId?.takeIf { it.startsWith("rss:") } ?: return@withContext null
        val remoteId = episode.remoteId?.takeIf { it.isNotBlank() } ?: return@withContext null
        val url = runCatching {
            com.auralis.app.data.rss.FeedUrlPolicy.requirePublicHttps(episode.audioUrl.orEmpty())
        }.getOrNull() ?: return@withContext null
        val taskDao = downloadTaskDao ?: return@withContext null
        val identity = DownloadIdentity(sourceId, remoteId)
        val existingBeforeLock = taskDao.getByIdentity(sourceId, remoteId)
        if (existingBeforeLock?.status == DownloadTaskStatus.DOWNLOADING ||
            existingBeforeLock?.status == DownloadTaskStatus.QUEUED
        ) return@withContext existingBeforeLock

        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        mutex.withLock {
            val existing = taskDao.getByIdentity(sourceId, remoteId)
            if (existing?.status == DownloadTaskStatus.DOWNLOADING ||
                existing?.status == DownloadTaskStatus.QUEUED
            ) return@withLock existing

            val now = System.currentTimeMillis()
            if (downloadStore.hasLocalCopy(identity)) {
                val bytes = downloadStore.completedBytes(identity)
                val completed = existing?.copy(
                    status = DownloadTaskStatus.COMPLETED,
                    bytesDownloaded = bytes,
                    totalBytes = bytes,
                    errorMessage = null,
                    retryAfterEpochMillis = null,
                    updatedAtEpochMs = now,
                ) ?: DownloadTaskEntity(
                    sourceId = sourceId,
                    remoteId = remoteId,
                    title = episode.title,
                    podcastName = episode.podcastName,
                    podcastId = episode.podcastId ?: sourceId,
                    description = episode.description,
                    durationMs = episode.durationMs,
                    artworkUri = episode.artworkUri?.toString(),
                    audioUrl = url,
                    expectedSizeBytes = null,
                    expectedSha256 = null,
                    status = DownloadTaskStatus.COMPLETED,
                    bytesDownloaded = bytes,
                    totalBytes = bytes,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                )
                taskDao.upsert(completed)
                return@withLock completed
            }

            if (existing?.status in setOf(
                    DownloadTaskStatus.PAUSED,
                    DownloadTaskStatus.INTERRUPTED,
                    DownloadTaskStatus.FAILED,
                )
            ) downloadStore.resume(identity)
            pauseRequests.remove(identity)
            workerInterrupts.remove(identity)
            val partialBytes = downloadStore.partialBytes(identity)
            val queued = existing?.copy(
                title = episode.title,
                podcastName = episode.podcastName,
                podcastId = episode.podcastId ?: sourceId,
                description = episode.description,
                durationMs = episode.durationMs,
                artworkUri = episode.artworkUri?.toString() ?: existing.artworkUri,
                audioUrl = url,
                status = DownloadTaskStatus.QUEUED,
                bytesDownloaded = partialBytes,
                errorMessage = null,
                retryAfterEpochMillis = null,
                updatedAtEpochMs = now,
                isAutomatic = automatic,
            ) ?: DownloadTaskEntity(
                sourceId = sourceId,
                remoteId = remoteId,
                title = episode.title,
                podcastName = episode.podcastName,
                description = episode.description,
                durationMs = episode.durationMs,
                artworkUri = episode.artworkUri?.toString(),
                audioUrl = url,
                expectedSizeBytes = null,
                expectedSha256 = null,
                status = DownloadTaskStatus.QUEUED,
                bytesDownloaded = partialBytes,
                totalBytes = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                isAutomatic = automatic,
            )
            taskDao.upsert(queued)
            queued
        }
    }

    suspend fun resumeDownloadTask(identity: DownloadIdentity): Boolean = withContext(Dispatchers.IO) {
        val sourceId = identity.sourceId ?: return@withContext false
        val taskDao = downloadTaskDao ?: return@withContext false
        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        mutex.withLock {
            val task = taskDao.getByIdentity(sourceId, identity.remoteId)
                ?: return@withLock false
            if (task.status == DownloadTaskStatus.COMPLETED) return@withLock false
            pauseRequests.remove(identity)
            workerInterrupts.remove(identity)
            downloadStore.resume(identity)
            taskDao.updateState(
                sourceId,
                identity.remoteId,
                DownloadTaskStatus.QUEUED,
                downloadStore.partialBytes(identity),
                task.expectedSizeBytes,
                null,
                null,
                System.currentTimeMillis(),
            )
            true
        }
    }

    suspend fun downloadPersistedTask(task: DownloadTaskEntity): Episode? {
        val currentTask = downloadTaskDao?.getByIdentity(task.sourceId, task.remoteId)
            ?: return null
        if (currentTask.status == DownloadTaskStatus.COMPLETED) {
            workerInterrupts.remove(task.identity())
            return null
        }
        if (currentTask.status !in setOf(
                DownloadTaskStatus.QUEUED,
                DownloadTaskStatus.INTERRUPTED,
                DownloadTaskStatus.DOWNLOADING,
            )
        ) {
            return null
        }
        val podcast = (task.podcastId ?: task.sourceId.takeIf { it.startsWith("rss:") })?.let { podcastId ->
            CatalogPodcast(
                id = podcastId,
                title = task.podcastName,
                description = "",
                coverUrl = task.artworkUri,
            )
        }
        val episode = CatalogEpisode(
            id = task.remoteId,
            podcastId = task.podcastId ?: task.sourceId,
            title = task.title,
            description = task.description,
            audioUrl = task.audioUrl,
            durationMs = task.durationMs,
            sizeBytes = task.expectedSizeBytes,
            sha256 = task.expectedSha256,
        )
        return downloadEpisodeOfflineInternal(
            task.identity(),
            episode,
            podcast,
            requirePersistedTask = true,
        )
    }

    suspend fun setDownloadPriority(identity: DownloadIdentity, priority: Int): Boolean =
        withContext(Dispatchers.IO) {
            val sourceId = identity.sourceId ?: return@withContext false
            val taskDao = downloadTaskDao ?: return@withContext false
            if (taskDao.getByIdentity(sourceId, identity.remoteId) == null) return@withContext false
            taskDao.updatePriority(sourceId, identity.remoteId, priority.coerceIn(-100, 100), System.currentTimeMillis())
            true
        }

    /** A completed private file enters Library only after an explicit user action. */
    suspend fun addDownloadedTaskToLibrary(identity: DownloadIdentity): Boolean = withContext(Dispatchers.IO) {
        val sourceId = identity.sourceId?.takeIf { it.isNotBlank() } ?: return@withContext false
        val task = downloadTaskDao?.getByIdentity(sourceId, identity.remoteId) ?: return@withContext false
        if (task.status != DownloadTaskStatus.COMPLETED || !downloadStore.hasLocalCopy(identity)) {
            return@withContext false
        }
        val localUri = downloadStore.uriForIdentity(identity)?.toString() ?: return@withContext false
        val existing = dao.getBySourceAndRemoteId(sourceId, identity.remoteId)
        val member = existing?.copy(localUri = localUri, isInLibrary = true)
            ?: EpisodeEntity.from(
                Episode(
                    id = UUID.randomUUID().toString(),
                    title = task.title,
                    podcastName = task.podcastName,
                    description = task.description,
                    durationMs = task.durationMs,
                    artworkUri = task.artworkUri?.let(Uri::parse),
                    localUri = Uri.parse(localUri),
                    remoteId = task.remoteId,
                    audioUrl = task.audioUrl,
                    sourceId = sourceId,
                    podcastId = task.podcastId ?: sourceId.takeIf { it.startsWith("rss:") },
                    isInLibrary = true,
                ),
            )
        dao.upsert(member)
        true
    }

    fun clearDownloadError(identity: DownloadIdentity? = null) {
        _downloadErrors.update { errors -> if (identity == null) emptyMap() else errors - identity }
    }

    /**
     * Reconcile durable task rows with private files whenever the app process starts.
     * A process-death "downloading" row becomes resumable interrupted work, or queued
     * work if its partial metadata cannot authorize a safe Range request.
     */
    suspend fun reconcileDownloadTasks() {
        val taskDao = downloadTaskDao ?: return
        for (task in taskDao.getAll()) {
            val identity = task.identity()
            if (_downloadingIdentities.value.contains(identity)) continue
            workerInterrupts.remove(identity)
            val now = System.currentTimeMillis()
            try {
                if (downloadStore.hasLocalCopy(identity)) {
                    val uri = downloadStore.uriForIdentity(identity)
                    if (uri != null) {
                        val podcast = (task.podcastId ?: task.sourceId.takeIf { it.startsWith("rss:") })?.let { podcastId ->
                            CatalogPodcast(
                                id = podcastId,
                                title = task.podcastName,
                                description = "",
                                coverUrl = task.artworkUri,
                            )
                        }
                        val episode = CatalogEpisode(
                            id = task.remoteId,
                            podcastId = task.podcastId ?: task.sourceId,
                            title = task.title,
                            description = task.description,
                            audioUrl = task.audioUrl,
                            durationMs = task.durationMs,
                            sizeBytes = task.expectedSizeBytes,
                            sha256 = task.expectedSha256,
                        )
                        upsertDownloaded(episode, podcast, task.audioUrl, uri, identity)
                    }
                    val bytes = downloadStore.completedBytes(identity)
                    taskDao.updateState(
                        task.sourceId,
                        task.remoteId,
                        DownloadTaskStatus.COMPLETED,
                        bytes,
                        task.expectedSizeBytes ?: bytes,
                        null,
                        null,
                        now,
                    )
                    continue
                }

                val partialBytes = downloadStore.partialBytes(identity)
                val resumable = partialBytes > 0L && downloadStore.hasResumablePartial(
                    identity,
                    task.audioUrl,
                    task.expectedSizeBytes,
                    task.expectedSha256,
                )
                val nextStatus = when (task.status) {
                    DownloadTaskStatus.DOWNLOADING,
                    DownloadTaskStatus.INTERRUPTED,
                    DownloadTaskStatus.QUEUED -> if (resumable) {
                        DownloadTaskStatus.INTERRUPTED
                    } else {
                        DownloadTaskStatus.QUEUED
                    }
                    DownloadTaskStatus.PAUSED -> DownloadTaskStatus.PAUSED
                    DownloadTaskStatus.COMPLETED -> if (resumable) {
                        DownloadTaskStatus.INTERRUPTED
                    } else {
                        DownloadTaskStatus.FAILED
                    }
                    else -> task.status
                }
                val message = if (task.status == DownloadTaskStatus.COMPLETED && !resumable) {
                    "فایل دانلودشده پیدا نشد؛ برای دریافت دوباره تلاش کنید."
                } else {
                    task.errorMessage
                }
                taskDao.updateState(
                    task.sourceId,
                    task.remoteId,
                    nextStatus,
                    if (resumable) partialBytes else 0L,
                    task.expectedSizeBytes,
                    message,
                    if (resumable) null else task.retryAfterEpochMillis,
                    now,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A malformed task or inaccessible file must not prevent app startup
                // or reconciliation of the remaining queue.
            }
        }
    }

    suspend fun downloadEpisodeOffline(
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
    ): Episode? = downloadEpisodeOffline(
        DownloadIdentity(CatalogConfig.SOURCE_ID, catalogEpisode.id),
        catalogEpisode,
        podcast,
    )

    /** Downloads one remote episode under its explicit source identity. */
    suspend fun downloadEpisodeOffline(
        identity: DownloadIdentity,
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
    ): Episode? = downloadEpisodeOfflineInternal(
        identity,
        catalogEpisode,
        podcast,
        requirePersistedTask = false,
    )

    private suspend fun downloadEpisodeOfflineInternal(
        identity: DownloadIdentity,
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
        requirePersistedTask: Boolean,
    ): Episode? = withContext(Dispatchers.IO) {
        require(identity.remoteId == catalogEpisode.id) {
            "Download identity remoteId must match the catalog episode"
        }
        if (!identity.isSourceAware) {
            _downloadErrors.update { it +
                (identity to "منبع دانلود مشخص نیست؛ فایل Legacy به‌صورت خودکار ساخته نمی‌شود.") }
            return@withContext null
        }
        val url = if (identity.sourceId?.startsWith("rss:") == true) {
            runCatching {
                com.auralis.app.data.rss.FeedUrlPolicy.requirePublicHttps(catalogEpisode.audioUrl)
            }.getOrDefault("")
        } else {
            CatalogConfig.resolveAudioUrl(catalogEpisode.audioUrl)
        }
        if (url.isBlank()) {
            _downloadErrors.update { it + (identity to "آدرس فایل خالی است.") }
            return@withContext null
        }

        val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            // A worker may select a queued row just before Pause or Cancel wins the
            // identity lock. Re-read Room under that same lock before starting I/O.
            val latestTask = downloadTaskDao?.getByIdentity(identity.sourceId!!, identity.remoteId)
            if (requirePersistedTask && (
                    latestTask == null ||
                        latestTask.status !in setOf(
                            DownloadTaskStatus.QUEUED,
                            DownloadTaskStatus.INTERRUPTED,
                            DownloadTaskStatus.DOWNLOADING,
                        )
                    )
            ) {
                return@withLock null
            }
            if (latestTask?.status == DownloadTaskStatus.PAUSED) return@withLock null
            if (pauseRequests.contains(identity)) return@withLock null
            // Re-check after acquiring the identity lock: concurrent duplicate requests
            // converge on the first completed file and never download/write it twice.
            if (downloadStore.hasLocalCopy(identity)) {
                val uri = downloadStore.uriForIdentity(identity)
                    ?: return@withLock null
                val downloaded = upsertDownloaded(catalogEpisode, podcast, url, uri, identity)
                val existingTask = downloadTaskDao?.getByIdentity(identity.sourceId!!, identity.remoteId)
                val now = System.currentTimeMillis()
                val completedBytes = downloadStore.completedBytes(identity)
                downloadTaskDao?.upsert(
                    existingTask?.copy(
                        audioUrl = url,
                        podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existingTask.podcastId,
                        expectedSizeBytes = catalogEpisode.sizeBytes,
                        expectedSha256 = catalogEpisode.sha256,
                        status = DownloadTaskStatus.COMPLETED,
                        bytesDownloaded = completedBytes,
                        totalBytes = catalogEpisode.sizeBytes ?: completedBytes,
                        errorMessage = null,
                        retryAfterEpochMillis = null,
                        updatedAtEpochMs = now,
                    ) ?: DownloadTaskEntity(
                        sourceId = identity.sourceId!!,
                        remoteId = identity.remoteId,
                        title = catalogEpisode.title,
                        podcastName = podcast?.title ?: "Auralis",
                        podcastId = podcast?.id,
                        description = catalogEpisode.description,
                        durationMs = catalogEpisode.durationMs,
                        artworkUri = podcast?.coverUrl,
                        audioUrl = url,
                        expectedSizeBytes = catalogEpisode.sizeBytes,
                        expectedSha256 = catalogEpisode.sha256,
                        status = DownloadTaskStatus.COMPLETED,
                        bytesDownloaded = completedBytes,
                        totalBytes = catalogEpisode.sizeBytes ?: completedBytes,
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                    ),
                )
                return@withLock downloaded
            }

            currentCoroutineContext().ensureActive()
            if (workerInterrupts.contains(identity)) {
                downloadStore.pause(identity)
                return@withLock null
            }
            downloadStore.resume(identity)
            if (workerInterrupts.contains(identity) || pauseRequests.contains(identity)) {
                downloadStore.pause(identity)
                return@withLock null
            }
            val taskDao = downloadTaskDao
            val now = System.currentTimeMillis()
            val existingTask = taskDao?.getByIdentity(identity.sourceId!!, identity.remoteId)
            val initialBytes = downloadStore.partialBytes(identity)
            taskDao?.upsert(
                existingTask?.copy(
                    audioUrl = url,
                    podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existingTask.podcastId,
                    expectedSizeBytes = catalogEpisode.sizeBytes,
                    expectedSha256 = catalogEpisode.sha256,
                    status = DownloadTaskStatus.DOWNLOADING,
                    bytesDownloaded = initialBytes,
                    totalBytes = catalogEpisode.sizeBytes ?: existingTask.totalBytes,
                    errorMessage = null,
                    retryAfterEpochMillis = null,
                    updatedAtEpochMs = now,
                ) ?: DownloadTaskEntity(
                    sourceId = identity.sourceId!!,
                    remoteId = identity.remoteId,
                    title = catalogEpisode.title,
                    podcastName = podcast?.title ?: "Auralis",
                    podcastId = podcast?.id,
                    description = catalogEpisode.description,
                    durationMs = catalogEpisode.durationMs,
                    artworkUri = podcast?.coverUrl,
                    audioUrl = url,
                    expectedSizeBytes = catalogEpisode.sizeBytes,
                    expectedSha256 = catalogEpisode.sha256,
                    status = DownloadTaskStatus.DOWNLOADING,
                    bytesDownloaded = initialBytes,
                    totalBytes = catalogEpisode.sizeBytes,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ),
            )

            _downloadErrors.update { it - identity }
            _downloadingIdentities.update { it + identity }
            _downloadProgress.update { it + (identity to 0f) }
            _downloadSpeeds.update { it + (identity to 0L) }
            var lastPersistedBytes = initialBytes
            var lastPersistedAtNanos = System.nanoTime()
            var lastSpeedSampleNanos = lastPersistedAtNanos
            var lastSpeedSampleBytes = initialBytes
            val progressPersistMutex = Mutex()
            val transferJob = currentCoroutineContext()[Job]
            try {
                currentCoroutineContext().ensureActive()
                val fileUri = downloadStore.downloadWithProgress(
                    identity = identity,
                    url = url,
                    expectedSizeBytes = catalogEpisode.sizeBytes,
                    expectedSha256 = catalogEpisode.sha256,
                ) { transfer ->
                    if (transferJob?.isActive == false) {
                        workerInterrupts.add(identity)
                        downloadStore.pause(identity)
                    }
                    val totalBytes = transfer.totalBytes?.takeIf { it > 0L }
                    if (totalBytes != null) {
                        val fraction = (transfer.bytesDownloaded.toFloat() / totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                        _downloadProgress.update { it + (identity to fraction) }
                    } else {
                        _downloadProgress.update { it - identity }
                    }

                    val nowNanos = System.nanoTime()
                    if (nowNanos - lastSpeedSampleNanos >= 1_000_000_000L) {
                        val elapsedNanos = (nowNanos - lastSpeedSampleNanos).coerceAtLeast(1L)
                        val deltaBytes = (transfer.bytesDownloaded - lastSpeedSampleBytes).coerceAtLeast(0L)
                        val speed = (deltaBytes * 1_000_000_000L) / elapsedNanos
                        _downloadSpeeds.update { it + (identity to speed) }
                        lastSpeedSampleNanos = nowNanos
                        lastSpeedSampleBytes = transfer.bytesDownloaded
                    }

                    val bytesSincePersist = transfer.bytesDownloaded - lastPersistedBytes
                    val elapsedSincePersist = nowNanos - lastPersistedAtNanos
                    val shouldPersistProgress =
                        bytesSincePersist >= 256L * 1024L || elapsedSincePersist >= 500_000_000L
                    if (shouldPersistProgress) {
                        lastPersistedBytes = transfer.bytesDownloaded
                        lastPersistedAtNanos = nowNanos
                        scope.launch {
                            progressPersistMutex.withLock {
                                taskDao?.updateProgress(
                                    identity.sourceId!!,
                                    identity.remoteId,
                                    transfer.bytesDownloaded,
                                    totalBytes ?: catalogEpisode.sizeBytes,
                                    System.currentTimeMillis(),
                                )
                            }
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                val downloaded = upsertDownloaded(catalogEpisode, podcast, url, fileUri, identity)
                val completedBytes = downloadStore.completedBytes(identity)
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId, DownloadTaskStatus.COMPLETED,
                    completedBytes, catalogEpisode.sizeBytes ?: completedBytes, null, null,
                    System.currentTimeMillis(),
                )
                workerInterrupts.remove(identity)
                downloaded
            } catch (cancelled: CancellationException) {
                workerInterrupts.remove(identity)
                throw cancelled
            } catch (_: DownloadPausedException) {
                val workerInterrupted = workerInterrupts.remove(identity)
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId,
                    if (workerInterrupted) DownloadTaskStatus.INTERRUPTED else DownloadTaskStatus.PAUSED,
                    downloadStore.partialBytes(identity),
                    catalogEpisode.sizeBytes,
                    if (workerInterrupted) "دانلود موقتاً متوقف شد؛ پس از اتصال دوباره قابل ادامه است." else null,
                    null,
                    System.currentTimeMillis(),
                )
                _downloadErrors.update { it - identity }
                null
            } catch (_: DownloadCancelledException) {
                taskDao?.delete(identity.sourceId!!, identity.remoteId)
                _downloadErrors.update { it - identity }
                null
            } catch (_: InsufficientSpaceException) {
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId, DownloadTaskStatus.FAILED,
                    downloadStore.partialBytes(identity), catalogEpisode.sizeBytes,
                    "فضای ذخیره‌سازی کافی نیست.", null, System.currentTimeMillis(),
                )
                _downloadErrors.update { it + (identity to "فضای ذخیره‌سازی کافی نیست.") }
                null
            } catch (_: DownloadIntegrityException) {
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId, DownloadTaskStatus.FAILED,
                    0L, catalogEpisode.sizeBytes,
                    "صحت فایل دانلودشده تأیید نشد؛ دوباره تلاش کنید.", null, System.currentTimeMillis(),
                )
                _downloadErrors.update { it +
                    (identity to "صحت فایل دانلودشده تأیید نشد؛ دوباره تلاش کنید.") }
                null
            } catch (failure: DownloadHttpException) {
                val retryAt = failure.retryAfterEpochMillis
                val message = if (retryAt == null) {
                    "سرور دانلود را موقتاً نپذیرفت (HTTP ${failure.statusCode})؛ کمی بعد دوباره تلاش کنید."
                } else {
                    val seconds = ((retryAt - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1_000L
                    "سرور دانلود را موقتاً نپذیرفت؛ حدود ${seconds.coerceAtLeast(1L)} ثانیه دیگر دوباره تلاش کنید."
                }
                val resumable = downloadStore.hasResumablePartial(
                    identity, url, catalogEpisode.sizeBytes, catalogEpisode.sha256,
                )
                val retryableHttp = DownloadRetryPolicy.isRetryableHttpStatus(failure.statusCode)
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId,
                    if (retryableHttp) DownloadTaskStatus.INTERRUPTED else DownloadTaskStatus.FAILED,
                    if (retryableHttp && resumable) downloadStore.partialBytes(identity) else 0L,
                    catalogEpisode.sizeBytes, message, retryAt,
                    System.currentTimeMillis(),
                )
                _downloadErrors.update { it + (identity to message) }
                null
            } catch (_: IOException) {
                val resumable = downloadStore.hasResumablePartial(
                    identity, url, catalogEpisode.sizeBytes, catalogEpisode.sha256,
                )
                val message = "اتصال قطع شد؛ دانلود برای ادامه یا شروع مجدد در صف باقی می‌ماند."
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId,
                    DownloadTaskStatus.INTERRUPTED,
                    if (resumable) downloadStore.partialBytes(identity) else 0L,
                    catalogEpisode.sizeBytes,
                    message,
                    null,
                    System.currentTimeMillis(),
                )
                _downloadErrors.update { it + (identity to message) }
                null
            } catch (_: Exception) {
                val resumable = downloadStore.hasResumablePartial(
                    identity, url, catalogEpisode.sizeBytes, catalogEpisode.sha256,
                )
                val message = "دانلود انجام نشد. اتصال را بررسی کنید و دوباره تلاش کنید."
                taskDao?.updateState(
                    identity.sourceId!!, identity.remoteId,
                    if (resumable) DownloadTaskStatus.INTERRUPTED else DownloadTaskStatus.FAILED,
                    if (resumable) downloadStore.partialBytes(identity) else 0L,
                    catalogEpisode.sizeBytes, message, null,
                    System.currentTimeMillis(),
                )
                _downloadErrors.update { it + (identity to message) }
                null
            } finally {
                _downloadingIdentities.update { it - identity }
                _downloadProgress.update { it - identity }
                _downloadSpeeds.update { it - identity }
            }
        }
    }

    private suspend fun upsertDownloaded(
        catalogEpisode: CatalogEpisode,
        podcast: CatalogPodcast?,
        url: String,
        fileUri: Uri,
        identity: DownloadIdentity,
    ): Episode {
        val sourceId = identity.sourceId!!
        val remoteId = identity.remoteId

        val existing = findCatalogEpisodeSuspend(sourceId, remoteId)
        if (existing != null) {
            val updated = existing.copy(
                localUri = fileUri,
                audioUrl = url,
                podcastId = podcast?.id?.takeIf { it.isNotBlank() } ?: existing.podcastId,
            )
            dao.upsert(EpisodeEntity.from(updated))
            return updated
        }

        val episode = Episode(
            id = UUID.randomUUID().toString(),
            title = catalogEpisode.title,
            podcastName = podcast?.title ?: "Auralis",
            description = catalogEpisode.description,
            durationMs = catalogEpisode.durationMs,
            remoteId = remoteId,
            audioUrl = url,
            localUri = fileUri,
            isAiGenerated = catalogEpisode.isAiGenerated,
            sourceId = sourceId,
            podcastId = podcast?.id,
            isInLibrary = false,
        )
        dao.upsert(EpisodeEntity.from(episode))
        return episode
    }

    private suspend fun findCatalogEpisodeSuspend(sourceId: String, remoteId: String): Episode? {
        dao.getBySourceAndRemoteId(sourceId, remoteId)?.toEpisode()?.let { return it }
        return episodes.value.find {
            it.sourceId == sourceId && it.remoteId == remoteId
        }
    }

    fun updatePosition(episodeId: String, positionMs: Long) {
        scope.launch {
            dao.updatePosition(episodeId, positionMs, System.currentTimeMillis())
        }
    }

    fun setAutoDeleteExcluded(episodeId: String, excluded: Boolean) {
        scope.launch {
            dao.updateAutoDeleteExcluded(episodeId, excluded)
        }
    }

    fun deleteEpisode(episodeId: String) {
        scope.launch {
            // Serialize membership removal with download/retry/delete for the same
            // source identity so a stale row cannot overwrite a newly stored file URI.
            val initial = dao.getById(episodeId) ?: return@launch
            val sourceId = initial.sourceId?.takeIf { it.isNotBlank() }
            val remoteId = initial.remoteId?.takeIf { it.isNotBlank() }
            if (sourceId != null && remoteId != null) {
                val identity = DownloadIdentity(sourceId, remoteId)
                val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
                mutex.withLock {
                    dao.getById(episodeId)?.let { current ->
                        if (current.isInLibrary) dao.upsert(current.copy(isInLibrary = false))
                    }
                }
            } else if (initial.isInLibrary) {
                dao.upsert(initial.copy(isInLibrary = false))
            }
        }
    }

    /**
     * Explicitly removes the private offline copy while keeping Library membership.
     * Only the exact source identity is deleted; ambiguous legacy files are not claimed
     * by a source-aware row.
     */
    fun deleteDownload(episodeId: String) {
        scope.launch {
            val entity = dao.getById(episodeId) ?: return@launch
            val sourceId = entity.sourceId?.takeIf { it.isNotBlank() } ?: return@launch
            val remoteId = entity.remoteId?.takeIf { it.isNotBlank() } ?: return@launch

            // Serialize explicit deletion with download/retry for the same identity.
            // This prevents deletion from clearing a live cancellation flag or racing
            // the final .part -> target rename.
            val identity = DownloadIdentity(sourceId, remoteId)
            val mutex = downloadMutexes.getOrPut(identity) { Mutex() }
            mutex.withLock {
                // Null-source rows address ambiguous legacy storage; never delete those files.
                // Keep the database URI unless the exact source-owned file is removed.
                if (downloadStore.deleteExact(identity)) {
                    dao.updateLocalUri(episodeId, null)
                    downloadTaskDao?.delete(sourceId, remoteId)
                }
            }
        }
    }

    /** Source-aware private download URI when a file exists for this episode identity. */
    fun privateDownloadUri(episode: Episode): Uri? {
        val remoteId = episode.remoteId?.takeIf { it.isNotBlank() } ?: return null
        return downloadStore.uriForIdentity(DownloadIdentity(episode.sourceId, remoteId))
    }

    fun setCurrentEpisode(id: String?) {
        _currentEpisodeId.value = id
    }

    suspend fun setEpisodePlayed(id: String, played: Boolean) = withContext(Dispatchers.IO) {
        dao.setManualPlayedOverride(id, played)
    }

    fun getEpisode(id: String): Episode? = episodes.value.find { it.id == id }

    fun getCurrentEpisode(): Episode? =
        _currentEpisodeId.value?.let { id -> episodes.value.find { it.id == id } }

    companion object {
        @Volatile
        private var instance: LibraryRepository? = null

        fun get(context: Context): LibraryRepository =
            instance ?: synchronized(this) {
                instance ?: LibraryRepository(context.applicationContext).also { instance = it }
            }
    }
}
