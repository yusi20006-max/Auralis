package com.auralis.app

import android.content.Context

import com.auralis.app.ui.format.UiTextTranslator

import com.auralis.app.playback.BrowseTreeState
import com.auralis.app.playback.LibrarySearchQuery
import com.auralis.app.playback.NetworkPlaybackRecoveryPolicy
import com.auralis.app.playback.PlaybackAccessPolicy
import com.auralis.app.playback.PlaybackPositionJournal
import com.auralis.app.playback.PlaybackQueueSnapshot
import com.auralis.app.playback.ChapterSleepBoundary
import com.auralis.app.playback.SleepTimerController
import com.auralis.app.playback.SleepTimerScheduler
import com.auralis.app.playback.SleepTimerStateStore
import com.auralis.app.playback.SleepTimerState
import com.auralis.app.playback.VoiceBoostEffect

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.auralis.app.data.PlaybackPreferences
import com.auralis.app.data.db.AuralisDatabase
import com.auralis.app.data.db.EpisodeEntity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Background playback with notification + lock-screen controls (Media3 library session).
 *
 * Android Auto media path (#38–#42):
 * - [MediaLibraryService] so Auto/system can browse and play.
 * - Tree: root → کتابخانه | دانلودها | اخیراً پخش‌شده → episode:{id}.
 * - Browse/play does **not** create Library membership (architecture #24).
 *
 * Issue #12 audit (code-side):
 * - Audio focus: handleAudioFocus = true
 * - Headset unplug / BT disconnect: setHandleAudioBecomingNoisy(true) → pause
 * - Screen-off: WAKE_MODE_LOCAL while playing
 * - Notification / lock screen: sessionActivity → MainActivity
 * - Task removed from recents: keep service if playWhenReady so audio continues
 */
class PlaybackService : MediaLibraryService() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrap(newBase))
    }

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var seekBackIncrementMs = DEFAULT_SEEK_SECONDS * 1_000L
    private var seekForwardIncrementMs = DEFAULT_SEEK_SECONDS * 1_000L
    private var voiceBoostEffect: VoiceBoostEffect? = null
    @Volatile private var currentEpisodeEntity: EpisodeEntity? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao by lazy { AuralisDatabase.get(this).episodeDao() }
    private val artworkGrants = ConcurrentHashMap<String, MutableSet<Uri>>()
    private val connectedControllerCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sleepTimerRunnable: Runnable? = null
    private val sleepTimerScheduler = object : SleepTimerScheduler {
        override fun schedule(delayMs: Long, task: () -> Unit) {
            cancel()
            Runnable(task).also { runnable ->
                sleepTimerRunnable = runnable
                mainHandler.postDelayed(runnable, delayMs)
            }
        }

        override fun cancel() {
            sleepTimerRunnable?.let(mainHandler::removeCallbacks)
            sleepTimerRunnable = null
        }
    }
    private val sleepTimerController by lazy {
        SleepTimerController(
            scheduler = sleepTimerScheduler,
            nowEpochMs = System::currentTimeMillis,
            pausePlayback = { exoPlayer?.pause() },
            onStateChanged = { state -> SleepTimerStateStore.write(this, state) },
        )
    }
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var pendingNetworkRecovery: PendingNetworkRecovery? = null
    private val positionJournal = PlaybackPositionJournal()
    private val playbackQueuePreferences by lazy {
        getSharedPreferences(PLAYBACK_QUEUE_PREFS, MODE_PRIVATE)
    }
    // Single lane: checkpoint, pause and transition writes must land in order.
    private val positionWriter = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    /**
     * Service-owned checkpoint: persists progress while playback continues with the Activity
     * closed. The journal decides whether a write is actually due.
     */
    private val positionCheckpoint = object : Runnable {
        override fun run() {
            val player = mediaLibrarySession?.player
            if (player != null && player.isPlaying) {
                persistPositions(
                    positionJournal.observe(currentEpisodeId(player), player.currentPosition),
                )
            }
            mainHandler.postDelayed(this, POSITION_CHECKPOINT_TICK_MS)
        }
    }

    private data class PendingNetworkRecovery(
        val mediaId: String?,
        val uri: Uri,
        val positionMs: Long,
    )

    private val libraryCallback = object : MediaLibrarySession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val allowed = PlaybackAccessPolicy.isControllerAllowed(
                controllerPackageName = controller.packageName,
                appPackageName = packageName,
                isTrustedController = controller.isTrusted,
                isMediaNotificationController = session.isMediaNotificationController(controller),
            )
            return if (allowed) {
                // The app's own UI is not necessarily classified as a trusted external controller.
                // Grant the custom command to this package only; onCustomCommand enforces the same boundary.
                if (PlaybackAccessPolicy.canSetSkipSilence(controller.packageName, packageName)) {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(SessionCommand(COMMAND_SET_SKIP_SILENCE, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_SET_VOICE_BOOST, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_SET_SEEK_INTERVALS, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_START_SLEEP_TIMER, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_END_SLEEP_TIMER_AT_EPISODE, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_END_SLEEP_TIMER_AT_CHAPTER, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                        .add(SessionCommand(COMMAND_EXTEND_SLEEP_TIMER, Bundle.EMPTY))
                        .build()
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build()
                } else {
                    // Preserve the pre-existing restricted command set for external controllers.
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                }
            } else {
                MediaSession.ConnectionResult.reject()
            }
        }

        @OptIn(UnstableApi::class)
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (controller.packageName != packageName) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            val player = exoPlayer
                ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            val resultCode = when (customCommand.customAction) {
                COMMAND_SET_SKIP_SILENCE -> {
                    val enabled = args.getBoolean(EXTRA_SKIP_SILENCE_ENABLED, true)
                    player.setSkipSilenceEnabled(enabled)
                    getSharedPreferences(PLAYBACK_PREFERENCES, MODE_PRIVATE)
                        .edit().putBoolean(KEY_SKIP_SILENCE_ENABLED, enabled).apply()
                    SessionResult.RESULT_SUCCESS
                }
                COMMAND_SET_SEEK_INTERVALS -> {
                    val backSeconds = PlaybackPreferences.normalizeSeekInterval(
                        args.getInt(EXTRA_SEEK_BACK_SECONDS, DEFAULT_SEEK_SECONDS),
                    )
                    val forwardSeconds = PlaybackPreferences.normalizeSeekInterval(
                        args.getInt(EXTRA_SEEK_FORWARD_SECONDS, DEFAULT_SEEK_SECONDS),
                    )
                    seekBackIncrementMs = backSeconds * 1_000L
                    seekForwardIncrementMs = forwardSeconds * 1_000L
                    getSharedPreferences(PLAYBACK_PREFERENCES, MODE_PRIVATE).edit()
                        .putInt(KEY_SEEK_BACK_SECONDS, backSeconds)
                        .putInt(KEY_SEEK_FORWARD_SECONDS, forwardSeconds)
                        .apply()
                    SessionResult.RESULT_SUCCESS
                }
                COMMAND_SET_VOICE_BOOST -> {
                    if (!BuildConfig.DEBUG) {
                        SessionResult.RESULT_ERROR_NOT_SUPPORTED
                    } else {
                        val enabled = args.getBoolean(EXTRA_VOICE_BOOST_ENABLED, false)
                        val applied = if (enabled) {
                            voiceBoostEffect?.enable() ?: run {
                                val effect = VoiceBoostEffect.create(player.audioSessionId)
                                if (effect != null && effect.enable()) {
                                    voiceBoostEffect = effect
                                    true
                                } else {
                                    effect?.close()
                                    false
                                }
                            }
                        } else {
                            voiceBoostEffect?.close()
                            voiceBoostEffect = null
                            true
                        }
                        if (applied) {
                            getSharedPreferences(PLAYBACK_PREFERENCES, MODE_PRIVATE)
                                .edit().putBoolean(KEY_VOICE_BOOST_ENABLED, enabled).apply()
                            SessionResult.RESULT_SUCCESS
                        } else {
                            SessionResult.RESULT_ERROR_NOT_SUPPORTED
                        }
                    }
                }
                COMMAND_START_SLEEP_TIMER -> {
                    val durationMs = args.getLong(EXTRA_SLEEP_TIMER_DURATION_MS, 0L)
                    if (sleepTimerController.startDuration(durationMs)) {
                        SessionResult.RESULT_SUCCESS
                    } else {
                        SessionResult.RESULT_ERROR_BAD_VALUE
                    }
                }
                COMMAND_END_SLEEP_TIMER_AT_EPISODE ->
                    if (player.playbackState != Player.STATE_ENDED &&
                        sleepTimerController.startAtEpisodeEnd(currentEpisodeId(player))
                    ) {
                        SessionResult.RESULT_SUCCESS
                    } else {
                        SessionResult.RESULT_ERROR_BAD_VALUE
                    }
                COMMAND_END_SLEEP_TIMER_AT_CHAPTER -> {
                    val episode = currentEpisodeEntity
                    val episodeId = currentEpisodeId(player)
                    val durationMs = player.duration.takeIf { it > 0L } ?: episode?.durationMs ?: 0L
                    val chapters = episode?.takeIf { it.id == episodeId }?.toEpisode()?.chapters.orEmpty()
                    val boundary = ChapterSleepBoundary.next(chapters, player.currentPosition, durationMs)
                    if (episodeId != null && boundary != null &&
                        sleepTimerController.startAtChapterEnd(
                            episodeId = episodeId,
                            targetPositionMs = boundary,
                            currentPositionMs = player.currentPosition,
                            playbackSpeed = player.playbackParameters.speed,
                            isPlaying = player.isPlaying,
                        )
                    ) SessionResult.RESULT_SUCCESS else SessionResult.RESULT_ERROR_BAD_VALUE
                }
                COMMAND_CANCEL_SLEEP_TIMER -> {
                    sleepTimerController.cancel()
                    SessionResult.RESULT_SUCCESS
                }
                COMMAND_EXTEND_SLEEP_TIMER ->
                    if (sleepTimerController.extendDuration()) {
                        SessionResult.RESULT_SUCCESS
                    } else {
                        SessionResult.RESULT_ERROR_BAD_VALUE
                    }
                else -> SessionResult.RESULT_ERROR_NOT_SUPPORTED
            }
            return Futures.immediateFuture(SessionResult(resultCode))
        }

        override fun onPostConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ) {
            val packageName = controller.packageName
            if (packageName.isNotBlank()) {
                connectedControllerCounts.computeIfAbsent(packageName) { AtomicInteger() }.incrementAndGet()
                session.player.currentMediaItem?.let { current ->
                    grantArtworkAccess(controller, listOf(current))
                }
            }
        }

        override fun onDisconnected(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ) {
            val packageName = controller.packageName
            if (packageName.isBlank()) return
            val shouldRevoke = connectedControllerCounts.compute(packageName) { _, count ->
                if (count == null || count.decrementAndGet() <= 0) null else count
            } == null
            if (shouldRevoke) revokeArtworkAccess(packageName)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return suspendFuture {
                when (parentId) {
                    LIBRARY_ROOT_ID -> {
                        LibraryResult.ofItemList(
                            ImmutableList.of(
                                folderItem(LIBRARY_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "کتابخانه")),
                                folderItem(DOWNLOADS_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "دانلودها")),
                                folderItem(RECENT_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "اخیراً پخش‌شده")),
                            ),
                            params,
                        )
                    }
                    LIBRARY_FOLDER_ID -> {
                        pagedEpisodeResult(browser, packageName, dao.getLibraryEpisodes(), page, pageSize, params) { items ->
                            grantArtworkAccess(browser, items)
                        }
                    }
                    DOWNLOADS_FOLDER_ID -> {
                        pagedEpisodeResult(browser, packageName, dao.getDownloadedEpisodes(), page, pageSize, params) { items ->
                            grantArtworkAccess(browser, items)
                        }
                    }
                    RECENT_FOLDER_ID -> {
                        pagedEpisodeResult(browser, packageName, dao.getRecentlyPlayed(50), page, pageSize, params) { items ->
                            grantArtworkAccess(browser, items)
                        }
                    }
                    else -> LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return suspendFuture {
                when {
                    mediaId == LIBRARY_ROOT_ID -> LibraryResult.ofItem(rootItem(), null)
                    mediaId == LIBRARY_FOLDER_ID ->
                        LibraryResult.ofItem(folderItem(LIBRARY_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "کتابخانه")), null)
                    mediaId == DOWNLOADS_FOLDER_ID ->
                        LibraryResult.ofItem(folderItem(DOWNLOADS_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "دانلودها")), null)
                    mediaId == RECENT_FOLDER_ID ->
                        LibraryResult.ofItem(folderItem(RECENT_FOLDER_ID, UiTextTranslator.translate(this@PlaybackService, "اخیراً پخش‌شده")), null)
                    else -> {
                        val id = PlaybackAccessPolicy.decodeEpisodeId(mediaId)
                        val entity = id?.let { dao.getById(it) }
                        val isBrowsable = entity?.let {
                            PlaybackAccessPolicy.isEpisodeBrowsable(
                                isInLibrary = it.isInLibrary,
                                localUri = it.localUri?.let(Uri::parse),
                                audioUrl = it.audioUrl?.let(Uri::parse),
                            )
                        } == true
                        if (entity != null && isBrowsable) {
                            val item = entity.toBrowsableMediaItem(packageName)
                            grantArtworkAccess(browser, listOf(item))
                            LibraryResult.ofItem(item, null)
                        } else {
                            LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                        }
                    }
                }
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            return suspendFuture {
                val normalized = LibrarySearchQuery.forDao(query)
                val count = if (normalized.isBlank()) {
                    0
                } else {
                    dao.searchForPlayback(normalized).count { episode ->
                        PlaybackAccessPolicy.isEpisodeBrowsable(
                            isInLibrary = episode.isInLibrary,
                            localUri = episode.localUri?.let(Uri::parse),
                            audioUrl = episode.audioUrl?.let(Uri::parse),
                        )
                    }
                }
                session.notifySearchResultChanged(browser, query, count, params)
                LibraryResult.ofVoid(params)
            }
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return suspendFuture {
                val normalized = LibrarySearchQuery.forDao(query)
                val episodes = if (normalized.isBlank()) {
                    emptyList()
                } else {
                    dao.searchForPlayback(normalized)
                }
                pagedEpisodeResult(browser, packageName, episodes, page, pageSize, params) { items ->
                    grantArtworkAccess(browser, items)
                }
            }
        }

        override fun onSetMediaItems(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return suspendFuture {
                val searchQuery = mediaItems.firstOrNull()?.requestMetadata?.searchQuery
                val (resolved, voicePositionMs) =
                    resolveRequestedMediaItems(session, controller, mediaItems)
                grantArtworkAccess(controller, resolved)
                val resolvedStartIndex = when {
                    resolved.isEmpty() -> C.INDEX_UNSET
                    searchQuery != null -> 0
                    else -> startIndex
                }
                MediaSession.MediaItemsWithStartPosition(
                    resolved,
                    resolvedStartIndex,
                    voicePositionMs ?: startPositionMs,
                )
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return suspendFuture {
                buildPlaybackResumption(mediaSession, controller)
            }
        }

        override fun onAddMediaItems(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            return suspendFuture {
                resolveRequestedMediaItems(session, controller, mediaItems).first.also {
                    grantArtworkAccess(controller, it)
                }.toMutableList()
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            // Honor the user's persisted preference in both build types.
            .setSkipSilenceEnabled(
                getSharedPreferences(PLAYBACK_PREFERENCES, MODE_PRIVATE)
                    .getBoolean(KEY_SKIP_SILENCE_ENABLED, true),
            )
            .build()
        exoPlayer = player
        val seekPreferences = getSharedPreferences(PLAYBACK_PREFERENCES, MODE_PRIVATE)
        seekBackIncrementMs = PlaybackPreferences.normalizeSeekInterval(
            seekPreferences.getInt(KEY_SEEK_BACK_SECONDS, DEFAULT_SEEK_SECONDS),
        ) * 1_000L
        seekForwardIncrementMs = PlaybackPreferences.normalizeSeekInterval(
            seekPreferences.getInt(KEY_SEEK_FORWARD_SECONDS, DEFAULT_SEEK_SECONDS),
        ) * 1_000L
        player.repeatMode = Player.REPEAT_MODE_OFF
        var previousEpisodeId: String? = currentEpisodeId(player)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                persistPlaybackQueue(player)
                val item = player.currentMediaItem ?: return
                val uri = item.localConfiguration?.uri ?: return
                if (NetworkPlaybackRecoveryPolicy.shouldRecover(
                        errorCode = error.errorCode,
                        uriScheme = uri.scheme,
                        wasPlaying = player.playWhenReady,
                    )
                ) {
                    pendingNetworkRecovery = PendingNetworkRecovery(
                        mediaId = item.mediaId,
                        uri = uri,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // A manual retry (Play/prepare) takes precedence over a queued network retry.
                if (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY) {
                    pendingNetworkRecovery = null
                }
                when (playbackState) {
                    Player.STATE_ENDED -> {
                        val completedEpisodeId = currentEpisodeId(player)
                        sleepTimerController.onPlaybackEnded(completedEpisodeId)
                        persistPositions(positionJournal.ended(completedEpisodeId))
                        completedEpisodeId?.let { id ->
                            serviceScope.launch {
                                dao.updateLastCompletedAt(id, System.currentTimeMillis())
                            }
                        }
                    }
                    Player.STATE_IDLE ->
                        persistPositions(
                            positionJournal.force(currentEpisodeId(player), player.currentPosition),
                        )
                }
                persistPlaybackQueue(player)
                PlaybackWidgetProvider.requestUpdate(this@PlaybackService)
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                refreshCurrentEpisodeForSleepTimer(player)
                persistPlaybackQueue(player)
                PlaybackWidgetProvider.requestUpdate(this@PlaybackService)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                updateChapterSleepTimer(player)
            }

            override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                updateChapterSleepTimer(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val nextEpisodeId = PlaybackAccessPolicy.decodeEpisodeId(mediaItem?.mediaId)
                sleepTimerController.onEpisodeTransition(
                    previousEpisodeId = previousEpisodeId,
                    nextEpisodeId = nextEpisodeId,
                    isAutomatic = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
                )
                previousEpisodeId = nextEpisodeId
                currentEpisodeEntity = null
                refreshCurrentEpisodeForSleepTimer(player)
                val podcastId = mediaItem?.mediaMetadata?.extras?.getString(EXTRA_PODCAST_ID)
                player.setPlaybackSpeed(PlaybackPreferences(this@PlaybackService).speedForPodcast(podcastId))
                persistPositions(
                    positionJournal.observe(
                        nextEpisodeId,
                        player.currentPosition,
                    ),
                )
                // Media3 advances naturally only at an item's ENDED state. Keep the active
                // playlist compact by dropping already-played entries after a real transition.
                trimPlayedItems(player)
                persistPlaybackQueue(player)
                PlaybackWidgetProvider.requestUpdate(this@PlaybackService)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) sleepTimerController.onPlaybackResumed()
                updateChapterSleepTimer(player)
                playbackQueuePreferences.edit().putBoolean(KEY_IS_PLAYING, isPlaying).apply()
                if (isPlaying) {
                    currentEpisodeId(player)?.let { id ->
                        serviceScope.launch { dao.updateLastCompletedAt(id, null) }
                    }
                }
                // Buffer stalls keep the state non-playing; flush only a real pause/stop.
                if (!isPlaying && player.playbackState == Player.STATE_READY) {
                    persistPositions(
                        positionJournal.force(currentEpisodeId(player), player.currentPosition),
                    )
                }
                PlaybackWidgetProvider.requestUpdate(this@PlaybackService)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Respect an explicit user pause while waiting for network connectivity.
                if (!playWhenReady) pendingNetworkRecovery = null
            }
        })
        registerNetworkRecovery(player)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun getSeekBackIncrement(): Long = seekBackIncrementMs
            override fun getSeekForwardIncrement(): Long = seekForwardIncrementMs

            override fun seekBack() {
                seekTo((currentPosition - seekBackIncrementMs).coerceAtLeast(0L))
            }

            override fun seekForward() {
                val target = currentPosition + seekForwardIncrementMs
                seekTo(if (duration > 0L) target.coerceAtMost(duration) else target.coerceAtLeast(0L))
            }
        }
        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, libraryCallback)
            .setSessionActivity(sessionActivity)
            .build()
        observeBrowseTreeFreshness()
        sleepTimerController.restore(SleepTimerStateStore.read(this))
        restorePersistedQueueOnServiceStart(player)
        refreshCurrentEpisodeForSleepTimer(player)
        mainHandler.postDelayed(positionCheckpoint, POSITION_CHECKPOINT_TICK_MS)
        PlaybackWidgetProvider.requestUpdate(this)
    }

    /**
     * Keeps connected browse controllers (Android Auto, system UI) fresh:
     * when the visible Library/Downloads/Recent content changes, notify the
     * session so controllers re-fetch children instead of showing stale lists.
     */
    private fun observeBrowseTreeFreshness() {
        serviceScope.launch {
            var previous: BrowseTreeState? = null
            dao.observeAll()
                .map { BrowseTreeState.from(it) }
                .distinctUntilChanged { old, new -> old.signature == new.signature }
                .collect { state ->
                    val session = mediaLibrarySession
                    if (session != null && previous != null) {
                        session.notifyChildrenChanged(LIBRARY_FOLDER_ID, state.libraryCount, null)
                        session.notifyChildrenChanged(DOWNLOADS_FOLDER_ID, state.downloadsCount, null)
                        session.notifyChildrenChanged(RECENT_FOLDER_ID, state.recentCount, null)
                    }
                    previous = state
                }
        }
    }

    private fun currentEpisodeId(player: Player): String? =
        PlaybackAccessPolicy.decodeEpisodeId(player.currentMediaItem?.mediaId)

    private fun refreshCurrentEpisodeForSleepTimer(player: Player) {
        val episodeId = currentEpisodeId(player) ?: run {
            currentEpisodeEntity = null
            return
        }
        if (currentEpisodeEntity?.id == episodeId) return
        serviceScope.launch {
            val entity = dao.getById(episodeId)
            mainHandler.post {
                if (currentEpisodeId(player) == episodeId) {
                    currentEpisodeEntity = entity
                    updateChapterSleepTimer(player)
                }
            }
        }
    }

    private fun updateChapterSleepTimer(player: Player) {
        if (sleepTimerController.state.mode != SleepTimerState.Mode.END_OF_CHAPTER) return
        sleepTimerController.updateChapterPlayback(
            episodeId = currentEpisodeId(player),
            positionMs = player.currentPosition,
            playbackSpeed = player.playbackParameters.speed,
            isPlaying = player.isPlaying,
        )
    }

    private fun persistPlaybackQueue(player: Player) {
        val mediaIds = (0 until player.mediaItemCount).map { index ->
            PlaybackAccessPolicy.decodeEpisodeId(player.getMediaItemAt(index).mediaId)
        }
        val snapshot = PlaybackQueueSnapshot.fromPlaylist(mediaIds, player.currentMediaItemIndex)
        playbackQueuePreferences.edit().apply {
            val currentId = snapshot.currentEpisodeId
            if (currentId == null) remove(KEY_CURRENT_EPISODE_ID)
            else putString(KEY_CURRENT_EPISODE_ID, currentId)
            putString(KEY_UPCOMING_EPISODE_IDS, snapshot.upcomingEpisodeIds.joinToString("\n"))
        }.apply()
    }

    private fun trimPlayedItems(player: ExoPlayer) {
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex > 0) {
            player.removeMediaItems(0, currentIndex)
        }
    }

    private data class PlaybackResumptionData(
        val mediaItems: List<MediaItem>,
        val startPositionMs: Long,
    )

    private suspend fun loadPlaybackResumption(session: MediaSession): PlaybackResumptionData? {
        val savedCurrentId = playbackQueuePreferences.getString(KEY_CURRENT_EPISODE_ID, null)
        val savedCurrent = savedCurrentId
            ?.let { dao.getById(it) }
            ?.takeIf { entity ->
                entity.playbackUriOrNull()?.let { PlaybackAccessPolicy.isAllowedPlaybackUri(it) } == true
            }
        val resumption = savedCurrent?.let { it to it.lastPositionMs }
            ?: findEpisodeToResume(session)
            ?: return null

        val (currentEpisode, positionMs) = resumption
        val items = mutableListOf<MediaItem>()
        val seenIds = mutableSetOf(currentEpisode.id)

        fun addPlayable(entity: EpisodeEntity): MediaItem? {
            val uri = entity.playbackUriOrNull()
                ?.takeIf { PlaybackAccessPolicy.isAllowedPlaybackUri(it) }
                ?: return null
            return entity.toPlayableMediaItem(uri, packageName)
        }

        val currentItem = addPlayable(currentEpisode) ?: return null
        items += currentItem

        // Restore upcoming IDs only when the persisted current item still matches. If it was
        // deleted or became unplayable, do not attach an unrelated stale queue to a fallback.
        if (savedCurrentId == currentEpisode.id) {
            playbackQueuePreferences.getString(KEY_UPCOMING_EPISODE_IDS, "")
                .orEmpty()
                .split('\n')
                .filter(String::isNotBlank)
                .forEach { episodeId ->
                    if (seenIds.add(episodeId)) {
                        dao.getById(episodeId)?.let(::addPlayable)?.let(items::add)
                    }
                }
        }
        return PlaybackResumptionData(items, positionMs.coerceAtLeast(0L))
    }

    private suspend fun buildPlaybackResumption(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.MediaItemsWithStartPosition {
        val restored = loadPlaybackResumption(session)
            ?: return MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)
        grantArtworkAccess(controller, restored.mediaItems)
        return MediaSession.MediaItemsWithStartPosition(restored.mediaItems, 0, restored.startPositionMs)
    }

    /**
     * Rehydrates the saved playlist when the service is opened by the app again after process death.
     * It prepares the restored item for controller commands but deliberately does not autoplay it.
     */
    private fun restorePersistedQueueOnServiceStart(player: ExoPlayer) {
        serviceScope.launch {
            if (playbackQueuePreferences.getString(KEY_CURRENT_EPISODE_ID, null).isNullOrBlank()) {
                return@launch
            }
            val session = mediaLibrarySession ?: return@launch
            val restored = loadPlaybackResumption(session) ?: return@launch
            mainHandler.post {
                runCatching {
                    if (player.mediaItemCount == 0) {
                        player.setMediaItems(restored.mediaItems, 0, restored.startPositionMs)
                        // Prepare without autoplay so app, notification and Android Auto controls
                        // can resume the restored current item using the normal play command.
                        player.prepare()
                    }
                }
            }
        }
    }

    private fun persistPositions(positions: List<PlaybackPositionJournal.Position>) {
        if (positions.isEmpty()) return
        val playedAt = System.currentTimeMillis()
        positionWriter.launch {
            positions.forEach { position ->
                dao.updatePosition(position.episodeId, position.positionMs, playedAt)
            }
        }
    }

    private fun registerNetworkRecovery(player: ExoPlayer) {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ) {
                    mainHandler.post { recoverStreamingPlaybackIfNeeded(player) }
                }
            }

            override fun onAvailable(network: Network) {
                val capabilities = manager.getNetworkCapabilities(network) ?: return
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ) {
                    mainHandler.post { recoverStreamingPlaybackIfNeeded(player) }
                }
            }
        }
        try {
            manager.registerDefaultNetworkCallback(callback)
            connectivityManager = manager
            networkCallback = callback
        } catch (_: RuntimeException) {
            // Network monitoring is best-effort; manual playback retry remains available.
        }
    }

    private fun recoverStreamingPlaybackIfNeeded(player: ExoPlayer) {
        val pending = pendingNetworkRecovery ?: return
        val current = player.currentMediaItem
        if (current == null || current.mediaId != pending.mediaId ||
            current.localConfiguration?.uri != pending.uri
        ) {
            pendingNetworkRecovery = null
            return
        }
        // Do not restart if the user paused while the network was unavailable.
        if (!NetworkPlaybackRecoveryPolicy.shouldExecuteRecovery(
                playWhenReady = player.playWhenReady,
                playbackState = player.playbackState,
            )
        ) {
            pendingNetworkRecovery = null
            return
        }
        pendingNetworkRecovery = null
        player.seekTo(pending.positionMs)
        player.prepare()
        player.play()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        val keepAlive = player != null &&
            (player.isPlaying || player.playWhenReady) &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        if (!keepAlive) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        networkCallback?.let { callback ->
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (_: RuntimeException) {
                // The callback may already have been unregistered by the system.
            }
        }
        networkCallback = null
        connectivityManager = null
        pendingNetworkRecovery = null
        mainHandler.removeCallbacksAndMessages(null)
        sleepTimerRunnable = null
        artworkGrants.keys.toList().forEach(::revokeArtworkAccess)
        voiceBoostEffect?.close()
        voiceBoostEffect = null
        connectedControllerCounts.clear()
        mediaLibrarySession?.run {
            persistPlaybackQueue(player)
            positionWriter.cancel()
            val finalEpisodeId = currentEpisodeId(player)
            if (finalEpisodeId != null) {
                val finalPosition = if (player.playbackState == Player.STATE_ENDED) {
                    0L
                } else {
                    player.currentPosition.coerceAtLeast(0L)
                }
                runCatching {
                    runBlocking {
                        dao.updatePosition(finalEpisodeId, finalPosition, System.currentTimeMillis())
                    }
                }
            }
            player.release()
            release()
        }
        mediaLibrarySession = null
        super.onDestroy()
    }

    /**
     * Resolves a request to a playable MediaItem using only known Episode IDs and app-owned URIs.
     * Unknown IDs and URIs are dropped instead of being passed through to the player.
     */
    private suspend fun resolvePlayable(
        item: MediaItem,
        allowControllerUri: Boolean,
    ): MediaItem? {
        val episodeId = PlaybackAccessPolicy.decodeEpisodeId(item.mediaId) ?: return null
        val entity = dao.getById(episodeId) ?: return null
        val controllerUri = item.localConfiguration?.uri
        val playUri = (if (allowControllerUri) {
            controllerUri?.takeIf { PlaybackAccessPolicy.isAllowedPlaybackUri(it) }
                ?: entity.playbackUriOrNull()
        } else {
            entity.playbackUriOrNull()
        }) ?: return null
        if (!PlaybackAccessPolicy.isAllowedPlaybackUri(playUri)) return null
        return entity.toPlayableMediaItem(playUri, packageName)
    }

    /**
     * Resolves Media3 requests that originate from legacy playFromSearch /
     * prepareFromSearch calls (used by Gemini and Google Assistant).
     * An empty query resumes the current episode, then the most recently played
     * episode, then the first Library episode. A non-empty query searches only
     * playable local/remote episodes and never creates Library membership.
     */
    private suspend fun resolveRequestedMediaItems(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
    ): Pair<List<MediaItem>, Long?> {
        val allowControllerUri = controller.packageName == packageName
        val searchQuery = mediaItems.firstOrNull()?.requestMetadata?.searchQuery
            ?: return mediaItems.mapNotNull { resolvePlayable(it, allowControllerUri) } to null
        val normalizedQuery = searchQuery.trim()

        if (normalizedQuery.isEmpty()) {
            val (episode, positionMs) = findEpisodeToResume(session)
                ?: return emptyList<MediaItem>() to null
            val playUri = episode.playbackUriOrNull()
                ?.takeIf { PlaybackAccessPolicy.isAllowedPlaybackUri(it) }
                ?: return emptyList<MediaItem>() to null
            return listOf(episode.toPlayableMediaItem(playUri, packageName)) to positionMs
        }

        val episode = dao.searchForPlayback(LibrarySearchQuery.forDao(normalizedQuery)).firstOrNull()
            ?: return emptyList<MediaItem>() to null
        val playUri = episode.playbackUriOrNull()
            ?.takeIf { PlaybackAccessPolicy.isAllowedPlaybackUri(it) }
            ?: return emptyList<MediaItem>() to null
        return listOf(episode.toPlayableMediaItem(playUri, packageName)) to
            episode.lastPositionMs.coerceAtLeast(0L)
    }

    private suspend fun findEpisodeToResume(session: MediaSession): Pair<EpisodeEntity, Long>? {
        val currentEpisode = PlaybackAccessPolicy
            .decodeEpisodeId(session.player.currentMediaItem?.mediaId)
            ?.let { dao.getById(it) }

        if (currentEpisode?.playbackUriOrNull() != null) {
            return currentEpisode to session.player.currentPosition.coerceAtLeast(0L)
        }

        val episode = dao.getMostRecentlyPlayedPlayable()
            ?: dao.getFirstPlayableLibraryEpisode()
            ?: return null
        return episode to episode.lastPositionMs.coerceAtLeast(0L)
    }

    private fun EpisodeEntity.playbackUriOrNull(): Uri? =
        localUri?.let(Uri::parse) ?: audioUrl?.let(Uri::parse)

    private fun grantArtworkAccess(
        controller: MediaSession.ControllerInfo,
        items: List<MediaItem>,
    ) {
        val targetPackage = controller.packageName
        if (targetPackage.isBlank()) return
        items.mapNotNull { it.mediaMetadata.artworkUri }
            .filter { AndroidAutoArtwork.isAppPrivateContentUri(it, packageName) }
            .forEach { uri ->
                try {
                    grantUriPermission(targetPackage, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    artworkGrants.computeIfAbsent(targetPackage) {
                        ConcurrentHashMap.newKeySet<Uri>()
                    }.add(uri)
                } catch (_: SecurityException) {
                    // A missing grant must not break browsing or playback.
                } catch (_: IllegalArgumentException) {
                    // Ignore malformed or stale artwork references.
                }
            }
    }

    private fun revokeArtworkAccess(targetPackage: String) {
        artworkGrants.remove(targetPackage)?.forEach { uri ->
            try {
                revokeUriPermission(targetPackage, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Revocation is best-effort during controller teardown.
            }
        }
    }

    private fun <T> suspendFuture(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        serviceScope.launch {
            try {
                future.set(block())
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        return future
    }

    companion object {
        const val EXTRA_PODCAST_ID = "com.auralis.app.extra.PODCAST_ID"
        const val COMMAND_SET_SKIP_SILENCE = "com.auralis.app.command.SET_SKIP_SILENCE"
        const val EXTRA_SKIP_SILENCE_ENABLED = "skip_silence_enabled"
        const val COMMAND_SET_VOICE_BOOST = "com.auralis.app.command.SET_VOICE_BOOST"
        const val EXTRA_VOICE_BOOST_ENABLED = "voice_boost_enabled"
        const val COMMAND_SET_SEEK_INTERVALS = "com.auralis.app.command.SET_SEEK_INTERVALS"
        const val EXTRA_SEEK_BACK_SECONDS = "seek_back_seconds"
        const val EXTRA_SEEK_FORWARD_SECONDS = "seek_forward_seconds"
        private const val KEY_SEEK_BACK_SECONDS = "seek_back_seconds"
        private const val KEY_SEEK_FORWARD_SECONDS = "seek_forward_seconds"
        private const val DEFAULT_SEEK_SECONDS = 15
        const val COMMAND_START_SLEEP_TIMER = "com.auralis.app.command.START_SLEEP_TIMER"
        const val EXTRA_SLEEP_TIMER_DURATION_MS = "sleep_timer_duration_ms"
        const val COMMAND_END_SLEEP_TIMER_AT_EPISODE = "com.auralis.app.command.END_SLEEP_TIMER_AT_EPISODE"
        const val COMMAND_END_SLEEP_TIMER_AT_CHAPTER = "com.auralis.app.command.END_SLEEP_TIMER_AT_CHAPTER"
        const val COMMAND_CANCEL_SLEEP_TIMER = "com.auralis.app.command.CANCEL_SLEEP_TIMER"
        const val COMMAND_EXTEND_SLEEP_TIMER = "com.auralis.app.command.EXTEND_SLEEP_TIMER"
        private const val PLAYBACK_PREFERENCES = "auralis_playback"
        private const val KEY_SKIP_SILENCE_ENABLED = "skip_silence_enabled"
        private const val KEY_VOICE_BOOST_ENABLED = "voice_boost_enabled"

        const val LIBRARY_ROOT_ID = "auralis_root"
        const val LIBRARY_FOLDER_ID = "auralis_library"
        const val DOWNLOADS_FOLDER_ID = "auralis_downloads"
        const val RECENT_FOLDER_ID = "auralis_recent"
        const val EPISODE_ID_PREFIX = PlaybackAccessPolicy.EPISODE_ID_PREFIX

        private const val POSITION_CHECKPOINT_TICK_MS = 5_000L
        private const val PLAYBACK_QUEUE_PREFS = "auralis_playback_queue"
        private const val KEY_CURRENT_EPISODE_ID = "current_episode_id"
        private const val KEY_UPCOMING_EPISODE_IDS = "upcoming_episode_ids"
        private const val KEY_IS_PLAYING = "is_playing"

        private fun rootItem(): MediaItem =
            MediaItem.Builder()
                .setMediaId(LIBRARY_ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Auralis")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()

        private fun folderItem(id: String, title: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()

        private fun pagedEpisodeResult(
            browser: MediaSession.ControllerInfo,
            appPackageName: String,
            episodes: List<EpisodeEntity>,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
            grantArtwork: (List<MediaItem>) -> Unit,
        ): LibraryResult<ImmutableList<MediaItem>> {
            val browsableEpisodes = episodes.filter { episode ->
                PlaybackAccessPolicy.isEpisodeBrowsable(
                    isInLibrary = episode.isInLibrary,
                    localUri = episode.localUri?.let(Uri::parse),
                    audioUrl = episode.audioUrl?.let(Uri::parse),
                )
            }
            val safePage = page.coerceAtLeast(0)
            val safePageSize = pageSize.coerceAtLeast(0)
            val start = (safePage.toLong() * safePageSize)
                .coerceAtMost(browsableEpisodes.size.toLong()).toInt()
            val end = (start.toLong() + safePageSize)
                .coerceAtMost(browsableEpisodes.size.toLong()).toInt()
            val pageItems = browsableEpisodes.subList(start, end)
                .map { it.toBrowsableMediaItem(appPackageName) }
            grantArtwork(pageItems)
            return LibraryResult.ofItemList(ImmutableList.copyOf(pageItems), params)
        }

        private fun EpisodeEntity.episodeMetadata(packageName: String): MediaMetadata =
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(podcastName)
                .setAlbumTitle(podcastName)
                .setSubtitle(podcastName)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .setExtras(Bundle().apply { podcastId?.let { putString(EXTRA_PODCAST_ID, it) } })
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .apply {
                    if (description.isNotBlank()) setDescription(description)
                    if (durationMs > 0L) setDurationMs(durationMs)
                    artworkUri?.let(Uri::parse)
                        ?.takeIf { AndroidAutoArtwork.isShareable(it, packageName) }
                        ?.let { setArtworkUri(it) }
                }
                .build()

        private fun EpisodeEntity.toBrowsableMediaItem(packageName: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(PlaybackAccessPolicy.encodeEpisodeMediaId(id))
                .setMediaMetadata(episodeMetadata(packageName))
                .build()

        private fun EpisodeEntity.toPlayableMediaItem(playUri: Uri, packageName: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(PlaybackAccessPolicy.encodeEpisodeMediaId(id))
                .setUri(playUri)
                .setMediaMetadata(episodeMetadata(packageName))
                .build()
    }
}
