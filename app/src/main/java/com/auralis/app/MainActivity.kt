package com.auralis.app

import com.auralis.app.ui.components.AuralisText

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.auralis.app.data.LocalAudioImport
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Timeline
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.auralis.app.BuildConfig
import com.auralis.app.data.Episode
import com.auralis.app.data.EpisodeBookmarkRepository
import com.auralis.app.data.TranscriptRepository
import com.auralis.app.data.LibraryRepository
import com.auralis.app.data.PlaylistRepository
import com.auralis.app.data.db.DownloadTaskEntity
import com.auralis.app.data.db.PlaylistItemEntity
import com.auralis.app.data.rss.FeedSubscriptionRepository
import com.auralis.app.data.catalog.CatalogConfig
import com.auralis.app.data.catalog.CatalogRepository
import com.auralis.app.data.download.DownloadIdentity
import com.auralis.app.data.download.DownloadStorageSnapshot
import com.auralis.app.data.download.DownloadPreferences
import com.auralis.app.data.download.AutoDeletePolicy
import com.auralis.app.data.download.AutoDeleteScheduler
import com.auralis.app.data.db.EpisodeEntity
import com.auralis.app.data.download.DownloadQueueScheduler
import com.auralis.app.data.LocalUriAccess
import com.auralis.app.data.PlaybackPreferences
import com.auralis.app.data.backup.BackupRestoreMode
import com.auralis.app.data.backup.BackupRestorePreview
import com.auralis.app.data.backup.LibraryBackupDocument
import com.auralis.app.data.backup.LibraryBackupRepository
import com.auralis.app.playback.PlaybackAccessPolicy
import com.auralis.app.playback.PlaybackErrorMapper
import com.auralis.app.playback.SleepTimerState
import com.auralis.app.playback.SleepTimerStateStore
import com.auralis.app.ui.components.AuralisErrorBanner
import com.auralis.app.ui.components.FeatureTourCatalog
import com.auralis.app.ui.components.FeatureTourHost
import com.auralis.app.ui.components.AuralisMiniPlayer
import com.auralis.app.ui.components.ExploreNavIcon
import com.auralis.app.ui.components.LibraryNavIcon
import com.auralis.app.ui.components.MiniPlayerUiState
import com.auralis.app.ui.components.ProfileNavIcon
import com.auralis.app.ui.components.SearchNavIcon
import com.auralis.app.ui.components.fileNameFromDocumentPath
import com.auralis.app.ui.components.resolveMiniPlayerTitle
import com.auralis.app.ui.components.resolveMiniPlayerUiState
import com.auralis.app.ui.navigation.AuralisDestination
import com.auralis.app.ui.screens.DownloadsScreen
import com.auralis.app.ui.screens.ExploreScreen
import com.auralis.app.ui.screens.IntroVideoScreen
import com.auralis.app.ui.screens.LibraryScreen
import com.auralis.app.ui.screens.NowPlayingScreen
import com.auralis.app.ui.screens.OpenSourceLicensesScreen
import com.auralis.app.ui.screens.ProfileScreen
import com.auralis.app.ui.screens.SettingsScreen
import com.auralis.app.ui.screens.SearchScreen
import com.auralis.app.ui.format.PersianDateFormatter
import com.auralis.app.ui.format.UiTextTranslator
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisSpacing
import com.auralis.app.ui.theme.AuralisTheme
import com.auralis.app.ui.theme.AuralisThemeMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrap(newBase))
    }

    private lateinit var libraryRepository: LibraryRepository
    private var selectedPlaylistId by mutableStateOf<String?>(null)
    private lateinit var playbackPreferences: PlaybackPreferences
    private lateinit var backupRepository: LibraryBackupRepository
    private var backupPreview by mutableStateOf<BackupRestorePreview?>(null)
    private var pendingBackupDocument by mutableStateOf<LibraryBackupDocument?>(null)
    private var backupBusy by mutableStateOf(false)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private var isPlaying by mutableStateOf(false)
    private var playerState by mutableStateOf(Player.STATE_IDLE)
    private var playWhenReady by mutableStateOf(false)
    private var hasMediaItem by mutableStateOf(false)
    private var hasPlayerError by mutableStateOf(false)
    private var playerErrorMessage by mutableStateOf<String?>(null)
    private var sessionTitle by mutableStateOf<String?>(null)
    private var sessionArtworkData by mutableStateOf<ByteArray?>(null)
    private var attachedFileName by mutableStateOf<String?>(null)
    private var positionMs by mutableStateOf(0L)
    private var durationMs by mutableStateOf(0L)
    private var upcomingEpisodeIds by mutableStateOf<List<String>>(emptyList())
    private var sleepTimerState by mutableStateOf(SleepTimerState.OFF)
    private var sleepTimerNowEpochMs by mutableStateOf(System.currentTimeMillis())

    private var currentDestination by mutableStateOf(AuralisDestination.Library)
    private var showNowPlaying by mutableStateOf(false)
    private var showDownloads by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var showOpenSourceLicenses by mutableStateOf(false)
    private var pendingCatalogPodcastId by mutableStateOf<String?>(null)
    private var themeMode by mutableStateOf(AuralisThemeMode.SYSTEM)
    private var dynamicColorEnabled by mutableStateOf(false)
    private var skipSilenceEnabled by mutableStateOf(true)
    private var voiceBoostEnabled by mutableStateOf(false)
    private var showIntro by mutableStateOf(false)

    private fun displayNameFor(uri: Uri?): String? {
        val resolved = uri ?: return null
        if (resolved.scheme == "content") {
            try {
                contentResolver
                    .query(resolved, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (column != -1 && cursor.moveToFirst()) {
                            cursor.getString(column)?.takeIf { it.isNotBlank() }
                        } else null
                    }?.let { return it }
            } catch (_: Exception) { }
        }
        return fileNameFromDocumentPath(resolved.lastPathSegment)
    }

    private fun resolveDisplayNameOffMain(uri: Uri?, onResolved: (String?) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            val name = displayNameFor(uri)
            withContext(Dispatchers.Main) { onResolved(name) }
        }
    }

    private val createBackupDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            backupBusy = true
            try {
                withContext(Dispatchers.IO) { backupRepository.writeBackup(uri) }
                Toast.makeText(this@MainActivity, UiTextTranslator.translate(this@MainActivity, "نسخه پشتیبان ذخیره شد."), Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    UiTextTranslator.translate(this@MainActivity, error.message ?: "تهیه نسخه پشتیبان انجام نشد."),
                    Toast.LENGTH_LONG,
                ).show()
            } finally {
                backupBusy = false
            }
        }
    }

    private val openBackupDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            backupBusy = true
            try {
                val document = withContext(Dispatchers.IO) { backupRepository.readBackup(uri) }
                val preview = withContext(Dispatchers.IO) { backupRepository.preview(document) }
                pendingBackupDocument = document
                backupPreview = preview
            } catch (error: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    UiTextTranslator.translate(this@MainActivity, error.message ?: "فایل پشتیبان معتبر نیست."),
                    Toast.LENGTH_LONG,
                ).show()
            } finally {
                backupBusy = false
            }
        }
    }

    private val openAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        lifecycleScope.launch {
            val imported = withContext(Dispatchers.IO) {
                LocalAudioImport.importOne(this@MainActivity, uri, libraryRepository)
            }
            libraryRepository.setCurrentEpisode(imported.id)
            playEpisode(imported)
        }
    }

    private val openAudioFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: Exception) { }
        lifecycleScope.launch {
            val result = LocalAudioImport.importTree(this@MainActivity, treeUri, libraryRepository)
            result.imported.firstOrNull()?.let { first ->
                libraryRepository.setCurrentEpisode(first.id)
                playEpisode(first)
            }
            val message = buildString {
                append(PersianDateFormatter.run { "واردسازی: ${result.imported.size} موفق".toPersianDigits() })
                if (result.failedCount > 0) append(PersianDateFormatter.run { "، ${result.failedCount} ناموفق".toPersianDigits() })
                if (result.skippedByLimitCount > 0) append(PersianDateFormatter.run { "، ${result.skippedByLimitCount} فایل به‌دلیل سقف ۲۰۰تایی باقی ماند".toPersianDigits() })
                if (result.depthLimitReached) append("، بخشی از پوشه‌های عمیق‌تر بررسی نشد")
            }
            Toast.makeText(this@MainActivity, UiTextTranslator.translate(this@MainActivity, message), Toast.LENGTH_LONG).show()
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun applyPlaybackSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed.coerceIn(0.5f, 2.0f))
    }

    private fun applySeekIntervals(backSeconds: Int, forwardSeconds: Int) {
        val connected = controller ?: return
        val args = android.os.Bundle().apply {
            putInt(PlaybackService.EXTRA_SEEK_BACK_SECONDS, backSeconds)
            putInt(PlaybackService.EXTRA_SEEK_FORWARD_SECONDS, forwardSeconds)
        }
        val future = connected.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_SET_SEEK_INTERVALS, android.os.Bundle.EMPTY),
            args,
        )
        future.addListener({
            runCatching { future.get() }.onSuccess { result ->
                if (result.resultCode == androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    playbackPreferences.setSeekIntervals(backSeconds, forwardSeconds)
                } else {
                    Toast.makeText(this, "تغییر فاصله پرش انجام نشد.", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(this, "ارتباط با سرویس پخش برقرار نشد.", Toast.LENGTH_SHORT).show()
            }
        }, mainExecutor)
    }

    private fun applySkipSilence(enabled: Boolean) {
        val connected = controller ?: return
        val command = SessionCommand(PlaybackService.COMMAND_SET_SKIP_SILENCE, android.os.Bundle.EMPTY)
        val args = android.os.Bundle().apply {
            putBoolean(PlaybackService.EXTRA_SKIP_SILENCE_ENABLED, enabled)
        }
        val future = connected.sendCustomCommand(command, args)
        future.addListener({
            runCatching { future.get() }.onSuccess { result ->
                if (result.resultCode == androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    playbackPreferences.setSkipSilenceEnabled(enabled)
                    skipSilenceEnabled = enabled
                } else {
                    Toast.makeText(this, "تغییر وضعیت عبور از سکوت انجام نشد.", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(this, "ارتباط با سرویس پخش برقرار نشد.", Toast.LENGTH_SHORT).show()
            }
        }, mainExecutor)
    }

    private fun applyVoiceBoost(enabled: Boolean) {
        val connected = controller ?: return
        val command = SessionCommand(PlaybackService.COMMAND_SET_VOICE_BOOST, android.os.Bundle.EMPTY)
        val args = android.os.Bundle().apply {
            putBoolean(PlaybackService.EXTRA_VOICE_BOOST_ENABLED, enabled)
        }
        val future = connected.sendCustomCommand(command, args)
        future.addListener({
            runCatching { future.get() }.onSuccess { result ->
                if (result.resultCode == androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    playbackPreferences.setVoiceBoostEnabled(enabled)
                    voiceBoostEnabled = enabled
                } else {
                    Toast.makeText(this, "تقویت وضوح گفتار در این لحظه در دسترس نیست؛ ابتدا پخش را شروع کنید.", Toast.LENGTH_LONG).show()
                }
            }.onFailure {
                Toast.makeText(this, "ارتباط با سرویس پخش برقرار نشد.", Toast.LENGTH_SHORT).show()
            }
        }, mainExecutor)
    }

    private fun sendSleepTimerCommand(action: String, durationMs: Long? = null) {
        val connected = controller
        if (connected == null) {
            Toast.makeText(this, "ارتباط با سرویس پخش برقرار نیست.", Toast.LENGTH_SHORT).show()
            return
        }
        val args = android.os.Bundle().apply {
            durationMs?.let { putLong(PlaybackService.EXTRA_SLEEP_TIMER_DURATION_MS, it) }
        }
        val future = connected.sendCustomCommand(SessionCommand(action, android.os.Bundle.EMPTY), args)
        future.addListener({
            try {
                val result = future.get()
                if (result.resultCode == androidx.media3.session.SessionResult.RESULT_SUCCESS) {
                    sleepTimerState = SleepTimerStateStore.read(applicationContext)
                } else {
                    Toast.makeText(this, "تغییر تایمر خواب انجام نشد.", Toast.LENGTH_SHORT).show()
                }
            } catch (_: ExecutionException) {
                Toast.makeText(this, "ارتباط با سرویس پخش برقرار نشد.", Toast.LENGTH_SHORT).show()
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                Toast.makeText(this, "فرمان تایمر خواب قطع شد.", Toast.LENGTH_SHORT).show()
            }
        }, mainExecutor)
    }

    private fun mediaItemForEpisode(episode: Episode): MediaItem? {
        val privateDownloadUri = libraryRepository.privateDownloadUri(episode)
        val uri = LocalUriAccess.resolvePlayableUri(
            this,
            episode,
            privateDownloadUri = privateDownloadUri,
        )
        if (uri == null) {
            hasPlayerError = true
            playerErrorMessage = if (episode.localUri != null || privateDownloadUri != null) {
                LocalUriAccess.unreadableLocalMessage()
            } else {
                LocalUriAccess.noSourceMessage()
            }
            return null
        }
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(PlaybackAccessPolicy.encodeEpisodeMediaId(episode.id))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(episode.title)
                    .setArtist(episode.podcastName)
                    .setArtworkUri(episode.artworkUri)
                    .setExtras(android.os.Bundle().apply {
                        episode.podcastId?.let { putString(PlaybackService.EXTRA_PODCAST_ID, it) }
                    })
                    .build(),
            )
            .build()
    }

    private fun refreshUpcomingQueue(player: Player) {
        val currentIndex = player.currentMediaItemIndex
        upcomingEpisodeIds = if (currentIndex >= 0) {
            (currentIndex + 1 until player.mediaItemCount)
                .mapNotNull { index ->
                    PlaybackAccessPolicy.decodeEpisodeId(player.getMediaItemAt(index).mediaId)
                }
        } else {
            emptyList()
        }
    }

    private fun enqueueEpisode(episode: Episode, playNext: Boolean = false) {
        val player = controller ?: return
        val mediaItem = mediaItemForEpisode(episode) ?: return
        if (player.currentMediaItem == null || player.currentMediaItemIndex < 0) {
            playEpisode(episode)
            showNowPlaying = true
            return
        }

        // The service also trims played entries on transition. Do it here before looking
        // for an existing ID so a previously played item can be queued again intentionally.
        if (player.currentMediaItemIndex > 0) {
            player.removeMediaItems(0, player.currentMediaItemIndex)
        }
        val currentIndex = player.currentMediaItemIndex
        if (mediaItem.mediaId == player.currentMediaItem?.mediaId) return

        val existingIndex = (currentIndex + 1 until player.mediaItemCount)
            .firstOrNull { player.getMediaItemAt(it).mediaId == mediaItem.mediaId }
        val message = if (existingIndex != null) {
            if (playNext && existingIndex != currentIndex + 1) {
                player.moveMediaItem(existingIndex, currentIndex + 1)
                "برای پخش بعدی تنظیم شد."
            } else {
                "این قسمت از قبل در صف است."
            }
        } else {
            val insertionIndex = if (playNext) currentIndex + 1 else player.mediaItemCount
            player.addMediaItem(insertionIndex, mediaItem)
            if (playNext) "برای پخش بعدی تنظیم شد." else "به انتهای صف پخش افزوده شد."
        }
        refreshUpcomingQueue(player)
        Toast.makeText(this, UiTextTranslator.translate(this, message), Toast.LENGTH_SHORT).show()
    }

    private fun removeQueuedEpisode(index: Int) {
        val player = controller ?: return
        val currentIndex = player.currentMediaItemIndex
        val mediaIndex = currentIndex + 1 + index
        if (currentIndex >= 0 && mediaIndex in (currentIndex + 1) until player.mediaItemCount) {
            player.removeMediaItem(mediaIndex)
            refreshUpcomingQueue(player)
        }
    }

    private fun moveQueuedEpisode(fromIndex: Int, toIndex: Int) {
        val player = controller ?: return
        val currentIndex = player.currentMediaItemIndex
        val from = currentIndex + 1 + fromIndex
        val to = currentIndex + 1 + toIndex
        if (currentIndex >= 0 &&
            from in (currentIndex + 1) until player.mediaItemCount &&
            to in (currentIndex + 1) until player.mediaItemCount
        ) {
            player.moveMediaItem(from, to)
            refreshUpcomingQueue(player)
        }
    }

    private fun playQueuedEpisode(queueIndex: Int) {
        val player = controller ?: return
        val currentIndex = player.currentMediaItemIndex
        val targetIndex = currentIndex + 1 + queueIndex
        if (currentIndex < 0 || targetIndex !in 0 until player.mediaItemCount) return
        try {
            hasPlayerError = false
            playerErrorMessage = null
            player.seekTo(targetIndex, 0L)
            player.playWhenReady = true
            player.play()
            refreshUpcomingQueue(player)
            showNowPlaying = true
        } catch (_: RuntimeException) {
            hasPlayerError = true
            playerErrorMessage = "پخش این قسمت ممکن نشد."
        }
    }

    private fun playEpisode(episode: Episode, startPositionMs: Long? = null) {
        val player = controller ?: return
        val mediaItem = mediaItemForEpisode(episode) ?: return
        try {
            hasPlayerError = false
            playerErrorMessage = null
            player.pause()
            // Explicit Play replaces the active playlist. Queue actions use add/move instead.
            player.setMediaItem(mediaItem)
            hasMediaItem = true
            player.prepare()
            val targetPosition = startPositionMs ?: episode.lastPositionMs
            if (targetPosition > 0) player.seekTo(targetPosition)
            applyPlaybackSpeed(playbackPreferences.speedForPodcast(episode.podcastId))
            player.playWhenReady = true
            player.play()
            libraryRepository.setCurrentEpisode(episode.id)
            refreshUpcomingQueue(player)
        } catch (_: SecurityException) {
            hasPlayerError = true
            playerErrorMessage = LocalUriAccess.unreadableLocalMessage()
        } catch (_: RuntimeException) {
            hasPlayerError = true
            playerErrorMessage = "پخش این فایل ممکن نشد."
        }
    }

    private fun togglePlayback() {
        val player = controller ?: return
        val hasItem = player.currentMediaItem != null
        val endedWhileLoaded = hasItem && player.playbackState == Player.STATE_ENDED
        when {
            endedWhileLoaded -> {
                // If an item was queued after the previous item had already ended, Play
                // should continue into that queue instead of replaying the completed item.
                if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                else player.seekToDefaultPosition()
                player.play()
                hasPlayerError = false
                playerErrorMessage = null
            }
            player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING) -> {
                player.pause()
            }
            hasItem -> {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
                hasPlayerError = false
                playerErrorMessage = null
            }
        }
    }

    private fun seekTo(position: Long) {
        val player = controller ?: return
        val safePosition = position.coerceAtLeast(0L).let { target ->
            player.duration.takeIf { it > 0L }?.let(target::coerceAtMost) ?: target
        }
        player.seekTo(safePosition)
        positionMs = safePosition
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showIntro = IntroLaunchPolicy.shouldShowIntro(
            getSharedPreferences(IntroLaunchPolicy.PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getBoolean(IntroLaunchPolicy.COMPLETED_KEY, false),
        )
        if (showIntro) {
            setIntroSystemUiVisible(visible = false)
        } else {
            requestNotificationPermissionIfNeeded()
        }
        libraryRepository = LibraryRepository.get(applicationContext)
        playbackPreferences = PlaybackPreferences(applicationContext)
        backupRepository = LibraryBackupRepository(applicationContext)
        skipSilenceEnabled = playbackPreferences.skipSilenceEnabled.value
        voiceBoostEnabled = BuildConfig.DEBUG && playbackPreferences.voiceBoostEnabled.value
        getSharedPreferences("auralis_preferences", Context.MODE_PRIVATE).let { preferences ->
            themeMode = runCatching {
                AuralisThemeMode.valueOf(preferences.getString("theme_mode", AuralisThemeMode.SYSTEM.name)!!)
            }.getOrDefault(AuralisThemeMode.SYSTEM)
            dynamicColorEnabled = preferences.getBoolean("dynamic_color_enabled", false)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            libraryRepository.reconcileDownloadTasks()
            DownloadQueueScheduler.enqueue(applicationContext)
            AutoDeleteScheduler.ensureScheduled(applicationContext)
        }

        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future

        future.addListener({
            try {
                controller = future.get()
                controller?.let { connected ->
                    isPlaying = connected.isPlaying
                    sleepTimerState = SleepTimerStateStore.read(applicationContext)
                    hasPlayerError = connected.playerError != null
                    playerState = connected.playbackState
                    playWhenReady = connected.playWhenReady
                    hasMediaItem = connected.currentMediaItem != null
                    connected.currentMediaItem?.mediaId
                        ?.let(PlaybackAccessPolicy::decodeEpisodeId)
                        ?.let(libraryRepository::setCurrentEpisode)
                    refreshUpcomingQueue(connected)
                    durationMs = connected.duration.coerceAtLeast(0L)
                    positionMs = connected.currentPosition.coerceAtLeast(0L)
                    val activePodcastId = connected.currentMediaItem?.mediaMetadata?.extras
                        ?.getString(PlaybackService.EXTRA_PODCAST_ID)
                    applyPlaybackSpeed(playbackPreferences.speedForPodcast(activePodcastId))
                    connected.currentMediaItem?.localConfiguration?.uri?.let { uri ->
                        resolveDisplayNameOffMain(uri) { name -> attachedFileName = name }
                    }
                    sessionTitle = connected.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
                    sessionArtworkData = connected.mediaMetadata.artworkData?.copyOf()

                    connected.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(playing: Boolean) {
                            isPlaying = playing
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            playerState = playbackState
                            if (playbackState == Player.STATE_ENDED) isPlaying = false
                            if (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY) {
                                hasPlayerError = false
                                playerErrorMessage = null
                            }
                            if (playbackState == Player.STATE_READY) {
                                durationMs = connected.duration.coerceAtLeast(0L)
                                if (voiceBoostEnabled) applyVoiceBoost(true)
                            }
                        }

                        override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
                            playWhenReady = ready
                        }

                        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                            hasMediaItem = connected.currentMediaItem != null
                            PlaybackAccessPolicy.decodeEpisodeId(connected.currentMediaItem?.mediaId)
                                .let(libraryRepository::setCurrentEpisode)
                            refreshUpcomingQueue(connected)
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            hasMediaItem = mediaItem != null
                            PlaybackAccessPolicy.decodeEpisodeId(mediaItem?.mediaId)
                                .let(libraryRepository::setCurrentEpisode)
                            refreshUpcomingQueue(connected)
                            mediaItem?.localConfiguration?.uri?.let { uri ->
                                resolveDisplayNameOffMain(uri) { name -> attachedFileName = name }
                            }
                            sessionTitle = mediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
                            sessionArtworkData = mediaItem?.mediaMetadata?.artworkData?.copyOf()
                                ?: connected.mediaMetadata.artworkData?.copyOf()
                        }

                        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                            sessionTitle = mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
                            sessionArtworkData = mediaMetadata.artworkData?.copyOf()
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            isPlaying = false
                            hasPlayerError = true
                            playerErrorMessage = PlaybackErrorMapper.userMessage(error)
                        }
                    })

                    lifecycleScope.launch {
                        while (isActive) {
                            val c = controller
                            if (c != null && c.currentMediaItem != null) {
                                positionMs = c.currentPosition.coerceAtLeast(0L)
                                durationMs = c.duration.coerceAtLeast(0L)
                            }
                            val storedTimer = SleepTimerStateStore.read(applicationContext)
                            if (storedTimer != sleepTimerState) sleepTimerState = storedTimer
                            if (sleepTimerState.mode != SleepTimerState.Mode.OFF) {
                                sleepTimerNowEpochMs = System.currentTimeMillis()
                            }
                            delay(500)
                        }
                    }
                }
            } catch (_: ExecutionException) {
                hasPlayerError = true
                playerErrorMessage = "اتصال به سرویس پخش برقرار نشد."
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, mainExecutor)

        setContent {
            AuralisTheme(themeMode = themeMode, dynamicColorEnabled = dynamicColorEnabled) {
                val catalogRepository = remember { CatalogRepository() }
                val playlistRepository = remember { PlaylistRepository(applicationContext) }
                val episodeBookmarkRepository = remember { EpisodeBookmarkRepository(applicationContext) }
                val playlists by playlistRepository.playlists.collectAsState(initial = emptyList())
                val playlistItemsFlow = remember(selectedPlaylistId) {
                    selectedPlaylistId?.let { playlistRepository.observeItems(it) } ?: flowOf(emptyList())
                }
                val selectedPlaylistItems by playlistItemsFlow.collectAsState(initial = emptyList())
                val catalogPodcasts by catalogRepository.observePodcasts().collectAsState(initial = emptyList())
                val catalogEpisodes by catalogRepository.observeEpisodes().collectAsState(initial = emptyList())
                LaunchedEffect(currentDestination, catalogRepository) {
                    if (currentDestination == AuralisDestination.Search) {
                        catalogRepository.refresh()
                    }
                }
                val episodes by libraryRepository.episodes.collectAsState()
                val libraryEpisodes by libraryRepository.libraryEpisodes.collectAsState()
                val continueListeningEpisodes by libraryRepository.continueListeningEpisodes.collectAsState()
                val downloadTasks by libraryRepository.downloadTasks.collectAsState(initial = null as List<DownloadTaskEntity>?)
                val downloadSpeeds by libraryRepository.downloadSpeeds.collectAsState()
                var downloadStorageSnapshot by remember { mutableStateOf(DownloadStorageSnapshot()) }
                LaunchedEffect(showDownloads, downloadTasks?.map { it.identity() to it.status }) {
                    val currentTasks = downloadTasks
                    if (showDownloads && currentTasks != null) {
                        downloadStorageSnapshot = libraryRepository.inspectDownloadStorage(currentTasks)
                    }
                }
                val downloadPreferences = remember { DownloadPreferences.get(applicationContext) }
                val downloadSettings by downloadPreferences.settings.collectAsState()
                var networkAvailable by remember { mutableStateOf(isNetworkAvailable()) }
                DisposableEffect(Unit) {
                    val manager = getSystemService(ConnectivityManager::class.java)
                    val callback = object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            networkAvailable = isNetworkAvailable()
                        }

                        override fun onLost(network: Network) {
                            networkAvailable = isNetworkAvailable()
                        }

                        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                            networkAvailable = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        }
                    }
                    if (manager != null) runCatching { manager.registerDefaultNetworkCallback(callback) }
                    onDispose {
                        if (manager != null) runCatching { manager.unregisterNetworkCallback(callback) }
                    }
                }
                val currentEpisodeId by libraryRepository.currentEpisodeId.collectAsState()
                val currentEpisode = episodes.find { it.id == currentEpisodeId }
                val transcriptRepository = remember { TranscriptRepository(applicationContext) }
                val transcriptFlow = remember(currentEpisodeId) {
                    currentEpisodeId?.let(transcriptRepository::observeForEpisode) ?: flowOf(null)
                }
                val currentTranscript by transcriptFlow.collectAsState(initial = null)
                val episodeBookmarks by episodeBookmarkRepository.observeAll().collectAsState(initial = emptyList())
                val availableBookmarkEpisodeIds = remember(episodes) {
                    episodes.filter { it.localUri != null || !it.audioUrl.isNullOrBlank() }
                        .mapTo(mutableSetOf()) { it.id }
                }
                val autoDeleteProtectedIds = buildSet {
                    if (isPlaying) currentEpisodeId?.let(::add)
                    upcomingEpisodeIds.forEach(::add)
                }
                val autoDeleteManagedEpisodes = remember(episodes, downloadTasks) {
                    val completedTasks = downloadTasks.orEmpty()
                        .filter { it.status == com.auralis.app.data.db.DownloadTaskStatus.COMPLETED }
                        .associateBy { it.sourceId to it.remoteId }
                    episodes.filter { episode ->
                        episode.localUri != null &&
                            !episode.sourceId.isNullOrBlank() && !episode.remoteId.isNullOrBlank() &&
                            completedTasks.containsKey(episode.sourceId to episode.remoteId) &&
                            libraryRepository.isDownloaded(
                                DownloadIdentity(episode.sourceId!!, episode.remoteId!!),
                            )
                    }
                }
                val autoDeleteCandidateCount = autoDeleteManagedEpisodes.count { episode ->
                    val sourceId = episode.sourceId ?: return@count false
                    val remoteId = episode.remoteId ?: return@count false
                    val task = downloadTasks.orEmpty().firstOrNull {
                        it.sourceId == sourceId && it.remoteId == remoteId
                    }
                    AutoDeletePolicy.isEligible(
                        EpisodeEntity.from(episode), task, downloadSettings.autoDeleteEnabled,
                        downloadSettings.autoDeleteRetentionDays, System.currentTimeMillis(),
                        autoDeleteProtectedIds,
                    )
                }
                val globalPlaybackSpeed by playbackPreferences.speed.collectAsState()
                val podcastPlaybackSpeeds by playbackPreferences.podcastSpeeds.collectAsState()
                val playbackSpeed = currentEpisode?.podcastId?.let(podcastPlaybackSpeeds::get) ?: globalPlaybackSpeed
                val seekBackSeconds by playbackPreferences.seekBackSeconds.collectAsState()
                val seekForwardSeconds by playbackPreferences.seekForwardSeconds.collectAsState()
                val downloadingIdentities by libraryRepository.downloadingIdentities.collectAsState()
                val downloadProgress by libraryRepository.downloadProgress.collectAsState()
                val downloadErrors by libraryRepository.downloadErrors.collectAsState()
                val lastDownloadError by libraryRepository.lastDownloadError.collectAsState()
                val libraryIdentities = libraryEpisodes.mapNotNull { episode ->
                    val sourceId = episode.sourceId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val remoteId = episode.remoteId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    DownloadIdentity(sourceId, remoteId)
                }.toSet()
                val downloadedIdentities = episodes.mapNotNull { episode ->
                    val sourceId = episode.sourceId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val remoteId = episode.remoteId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    DownloadIdentity(sourceId, remoteId).takeIf(libraryRepository::isDownloaded)
                }.toSet()
                val catalogSourceId = CatalogConfig.SOURCE_ID
                val feedSubscriptionRepository = remember { FeedSubscriptionRepository(applicationContext) }

                BackHandler(enabled = showNowPlaying || showDownloads || showSettings || showOpenSourceLicenses) {
                    when {
                        showNowPlaying -> showNowPlaying = false
                        showDownloads -> showDownloads = false
                        showOpenSourceLicenses -> {
                            showOpenSourceLicenses = false
                            showSettings = true
                        }
                        showSettings -> showSettings = false
                    }
                }

                val miniState = resolveMiniPlayerUiState(
                    hasMediaItem = hasMediaItem,
                    hasPlayerError = hasPlayerError,
                    isBuffering = playerState == Player.STATE_BUFFERING,
                    hasEnded = playerState == Player.STATE_ENDED,
                    isPlaying = isPlaying,
                )
                val miniPlayerVisible = miniState != MiniPlayerUiState.NONE &&
                    !showNowPlaying && !showDownloads && !showSettings && !showOpenSourceLicenses
                val showPauseAction = isPlaying || (playWhenReady && playerState == Player.STATE_BUFFERING)
                val trackTitle = resolveMiniPlayerTitle(
                    hasMediaItem = hasMediaItem,
                    mediaMetadataTitle = sessionTitle,
                    pickedFileName = currentEpisode?.title ?: attachedFileName,
                )

                Surface(modifier = Modifier.fillMaxSize(), color = AuralisColors.BackgroundDeep) {
                    when {
                        showIntro -> IntroVideoScreen(
                            onCompleted = { finishIntro(IntroPlaybackOutcome.COMPLETED) },
                            onPlaybackFailed = { finishIntro(IntroPlaybackOutcome.FAILED) },
                            onAbandoned = { finishIntro(IntroPlaybackOutcome.ABORTED) },
                        )
                        showNowPlaying -> {
                            FeatureTourHost(screenKey = FeatureTourCatalog.PLAYER, steps = FeatureTourCatalog.steps(FeatureTourCatalog.PLAYER)) {
NowPlayingScreen(
                                episode = currentEpisode,
                                transcript = currentTranscript,
                                onSaveTranscript = { text, source, language, verified ->
                                    currentEpisode?.let { episode ->
                                        lifecycleScope.launch {
                                            val saved = transcriptRepository.save(episode.id, text, source, language, verified, durationMs)
                                            if (!saved) {
                                                Toast.makeText(this@MainActivity, "متن، منبع، زبان یا زمان‌بندی معتبر نیست.", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                },
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                seekBackSeconds = seekBackSeconds,
                                seekForwardSeconds = seekForwardSeconds,
                                onSpeedChange = { speed ->
                                    val podcastId = currentEpisode?.podcastId
                                    if (podcastId.isNullOrBlank()) playbackPreferences.setSpeed(speed)
                                    else playbackPreferences.setSpeedForPodcast(podcastId, speed)
                                    applyPlaybackSpeed(speed)
                                },
                                skipSilenceEnabled = skipSilenceEnabled,
                                onSkipSilenceChange = { enabled -> applySkipSilence(enabled) },
                                sleepTimerState = sleepTimerState,
                                sleepTimerNowEpochMs = sleepTimerNowEpochMs,
                                onSleepTimerDuration = { durationMs ->
                                    sendSleepTimerCommand(PlaybackService.COMMAND_START_SLEEP_TIMER, durationMs)
                                },
                                onSleepTimerEndOfEpisode = {
                                    sendSleepTimerCommand(PlaybackService.COMMAND_END_SLEEP_TIMER_AT_EPISODE)
                                },
                                onSleepTimerEndOfChapter = {
                                    sendSleepTimerCommand(PlaybackService.COMMAND_END_SLEEP_TIMER_AT_CHAPTER)
                                },
                                onSleepTimerCancel = {
                                    sendSleepTimerCommand(PlaybackService.COMMAND_CANCEL_SLEEP_TIMER)
                                },
                                onSleepTimerExtend = {
                                    sendSleepTimerCommand(PlaybackService.COMMAND_EXTEND_SLEEP_TIMER)
                                },
                                onPlayPause = { togglePlayback() },
                                onSeek = { seekTo(it) },
                                onClose = { showNowPlaying = false },
                                onSetPlayed = { played ->
                                    currentEpisode?.let { episode ->
                                        lifecycleScope.launch { libraryRepository.setEpisodePlayed(episode.id, played) }
                                    }
                                },
                                bookmarks = episodeBookmarks,
                                availableBookmarkEpisodeIds = availableBookmarkEpisodeIds,
                                onJumpBookmark = { bookmark ->
                                    episodes.firstOrNull { it.id == bookmark.episodeId }?.let { targetEpisode ->
                                        if (targetEpisode.id == currentEpisodeId) {
                                            seekTo(bookmark.positionMs)
                                        } else {
                                            playEpisode(targetEpisode)
                                            seekTo(bookmark.positionMs)
                                        }
                                        showNowPlaying = true
                                    }
                                },
                                onAddBookmark = { title ->
                                    currentEpisode?.let { episode ->
                                        lifecycleScope.launch {
                                            episodeBookmarkRepository.addBookmark(episode, positionMs, durationMs, title)
                                        }
                                    }
                                },
                                onRenameBookmark = { bookmarkId, title ->
                                    lifecycleScope.launch { episodeBookmarkRepository.rename(bookmarkId, title) }
                                },
                                onDeleteBookmark = { bookmarkId ->
                                    lifecycleScope.launch { episodeBookmarkRepository.delete(bookmarkId) }
                                },
                                upcomingEpisodes = upcomingEpisodeIds.mapNotNull { id ->
                                    episodes.firstOrNull { it.id == id }
                                },
                                onQueueRemove = ::removeQueuedEpisode,
                                onQueueMove = ::moveQueuedEpisode,
                                onQueuePlay = ::playQueuedEpisode,
                                artworkData = sessionArtworkData,
                                chapters = currentEpisode?.chapters.orEmpty(),
                            )
                            }

                        }
                        showDownloads -> {
                            FeatureTourHost(screenKey = FeatureTourCatalog.DOWNLOADS, steps = FeatureTourCatalog.steps(FeatureTourCatalog.DOWNLOADS)) {
DownloadsScreen(
                                tasks = downloadTasks.orEmpty(),
                                episodes = episodes,
                                speeds = downloadSpeeds,
                                isLoading = downloadTasks == null,
                                isOffline = !networkAvailable,
                                storageSnapshot = downloadStorageSnapshot,
                                onBack = { showDownloads = false },
                                onPause = { identity -> libraryRepository.pauseDownload(identity) },
                                onResume = { identity ->
                                    lifecycleScope.launch {
                                        if (libraryRepository.resumeDownloadTask(identity)) {
                                            DownloadQueueScheduler.enqueue(applicationContext)
                                        }
                                    }
                                },
                                onRetry = { identity ->
                                    lifecycleScope.launch {
                                        if (libraryRepository.resumeDownloadTask(identity)) {
                                            DownloadQueueScheduler.enqueue(applicationContext)
                                        }
                                    }
                                },
                                onDelete = { identity -> libraryRepository.cancelDownload(identity) },
                                onPriorityChange = { identity, priority ->
                                    lifecycleScope.launch {
                                        if (libraryRepository.setDownloadPriority(identity, priority)) {
                                            DownloadQueueScheduler.enqueue(applicationContext)
                                        }
                                    }
                                },
                                onPlay = { episode ->
                                    libraryRepository.setCurrentEpisode(episode.id)
                                    playEpisode(episode)
                                    showNowPlaying = true
                                },
                                onQueueEpisode = { episode -> enqueueEpisode(episode) },
                                onPlayNextEpisode = { episode -> enqueueEpisode(episode, playNext = true) },
                                onAddToLibrary = { identity ->
                                    lifecycleScope.launch {
                                        libraryRepository.addDownloadedTaskToLibrary(identity)
                                    }
                                },
                            )
                            }

                        }
                        showOpenSourceLicenses -> {
                            OpenSourceLicensesScreen(
                                onBack = {
                                    showOpenSourceLicenses = false
                                    showSettings = true
                                },
                            )
                        }
                        showSettings -> {
                            FeatureTourHost(screenKey = FeatureTourCatalog.SETTINGS, steps = FeatureTourCatalog.steps(FeatureTourCatalog.SETTINGS)) {
SettingsScreen(
                                themeMode = themeMode,
                                onThemeModeChange = { mode ->
                                    themeMode = mode
                                    getSharedPreferences("auralis_preferences", Context.MODE_PRIVATE)
                                        .edit().putString("theme_mode", mode.name).apply()
                                },
                                dynamicColorEnabled = dynamicColorEnabled,
                                onDynamicColorChange = { enabled ->
                                    dynamicColorEnabled = enabled
                                    getSharedPreferences("auralis_preferences", Context.MODE_PRIVATE)
                                        .edit().putBoolean("dynamic_color_enabled", enabled).apply()
                                },
                                playbackSpeed = globalPlaybackSpeed,
                                seekBackSeconds = seekBackSeconds,
                                seekForwardSeconds = seekForwardSeconds,
                                onSeekIntervalsChange = ::applySeekIntervals,
                                onSpeedChange = { speed ->
                                    playbackPreferences.setSpeed(speed)
                                    if (currentEpisode?.podcastId.isNullOrBlank()) applyPlaybackSpeed(speed)
                                },
                                voiceBoostEnabled = voiceBoostEnabled,
                                voiceBoostAvailable = BuildConfig.DEBUG,
                                onVoiceBoostChange = ::applyVoiceBoost,
                                onBack = { showSettings = false },
                                versionName = BuildConfig.VERSION_NAME,
                                versionCode = BuildConfig.VERSION_CODE,
                                downloadSettings = downloadSettings,
                                onConcurrencyChange = { value ->
                                    downloadPreferences.setMaxConcurrentDownloads(value)
                                    DownloadQueueScheduler.enqueue(applicationContext)
                                },
                                onWifiOnlyChange = { value ->
                                    downloadPreferences.setWifiOnly(value)
                                    DownloadQueueScheduler.enqueue(applicationContext)
                                },
                                onAutoResumeChange = { value ->
                                    downloadPreferences.setAutoResume(value)
                                    DownloadQueueScheduler.enqueue(applicationContext)
                                },
                                onMinimumFreeSpaceChange = { value ->
                                    downloadPreferences.setMinimumFreeSpaceBytes(value)
                                    DownloadQueueScheduler.enqueue(applicationContext)
                                },
                                onOpenLicenses = {
                                    showSettings = false
                                    showOpenSourceLicenses = true
                                },
                                onExportBackup = {
                                    createBackupDocument.launch("auralis-backup.json")
                                },
                                onImportBackup = {
                                    openBackupDocument.launch(arrayOf("application/json", "text/json"))
                                },
                                backupPreview = backupPreview,
                                onRestoreBackup = { mode ->
                                    val document = pendingBackupDocument
                                    if (document != null && !backupBusy) {
                                        lifecycleScope.launch {
                                            backupBusy = true
                                            try {
                                                withContext(Dispatchers.IO) {
                                                    backupRepository.restore(document, mode)
                                                }
                                                backupPreview = null
                                                pendingBackupDocument = null
                                                DownloadQueueScheduler.enqueue(applicationContext)
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    UiTextTranslator.translate(this@MainActivity, if (mode == BackupRestoreMode.MERGE) "بازیابی و ادغام انجام شد." else "جایگزینی و بازیابی انجام شد."),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            } catch (error: Exception) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    UiTextTranslator.translate(this@MainActivity, error.message ?: "بازیابی انجام نشد."),
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            } finally {
                                                backupBusy = false
                                            }
                                        }
                                    }
                                },
                                onDismissBackupPreview = {
                                    backupPreview = null
                                    pendingBackupDocument = null
                                },
                                backupBusy = backupBusy,
                                autoDeleteEnabled = downloadSettings.autoDeleteEnabled,
                                onAutoDeleteEnabledChange = { value ->
                                    downloadPreferences.setAutoDeleteEnabled(value)
                                    AutoDeleteScheduler.ensureScheduled(applicationContext)
                                },
                                autoDeleteRetentionDays = downloadSettings.autoDeleteRetentionDays,
                                onAutoDeleteRetentionDaysChange = downloadPreferences::setAutoDeleteRetentionDays,
                                autoDeleteEpisodes = autoDeleteManagedEpisodes,
                                autoDeleteCandidateCount = autoDeleteCandidateCount,
                                onAutoDeleteExcludeChange = { id, excluded ->
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        libraryRepository.setAutoDeleteExcluded(id, excluded)
                                    }
                                },
                            )
                            }

                        }
                        else -> {
                            Scaffold(
                                containerColor = AuralisColors.BackgroundDeep,
                                bottomBar = {
                                    Column {
                                        if (miniPlayerVisible) {
                                            AuralisMiniPlayer(
                                                title = trackTitle,
                                                state = miniState,
                                                showPauseAction = showPauseAction,
                                                onPlayPause = { togglePlayback() },
                                                artworkUri = currentEpisode?.artworkUri,
                                                artworkData = sessionArtworkData,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = AuralisSpacing.X3)
                                                    .padding(bottom = AuralisSpacing.X2)
                                                    .clickable { showNowPlaying = true },
                                            )
                                        }
                                        lastDownloadError?.let { err ->
                                            AuralisErrorBanner(
                                                message = err,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = AuralisSpacing.X3)
                                                    .padding(bottom = AuralisSpacing.X2),
                                            )
                                        }
                                        playerErrorMessage?.let { err ->
                                            AuralisErrorBanner(
                                                message = err,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = AuralisSpacing.X3)
                                                    .padding(bottom = AuralisSpacing.X2),
                                            )
                                        }
                                        NavigationBar(containerColor = AuralisColors.SurfaceElevated) {
                                            NavigationBarItem(
                                                selected = currentDestination == AuralisDestination.Library,
                                                onClick = { currentDestination = AuralisDestination.Library },
                                                icon = { LibraryNavIcon(color = navIconColor(currentDestination == AuralisDestination.Library)) },
                                                label = { AuralisText("کتابخانه") },
                                                colors = navColors(),
                                            )
                                            NavigationBarItem(
                                                selected = currentDestination == AuralisDestination.Explore,
                                                onClick = { currentDestination = AuralisDestination.Explore },
                                                icon = { ExploreNavIcon(color = navIconColor(currentDestination == AuralisDestination.Explore)) },
                                                label = { AuralisText("کاوش") },
                                                colors = navColors(),
                                            )
                                            NavigationBarItem(
                                                selected = currentDestination == AuralisDestination.Profile,
                                                onClick = { currentDestination = AuralisDestination.Profile },
                                                icon = { ProfileNavIcon(color = navIconColor(currentDestination == AuralisDestination.Profile)) },
                                                label = { AuralisText("پروفایل") },
                                                colors = navColors(),
                                            )
                                            NavigationBarItem(
                                                selected = currentDestination == AuralisDestination.Search,
                                                onClick = { currentDestination = AuralisDestination.Search },
                                                icon = { SearchNavIcon(color = navIconColor(currentDestination == AuralisDestination.Search)) },
                                                label = { AuralisText("جست‌وجو") },
                                                colors = navColors(),
                                            )
                                        }
                                    }
                                },
                            ) { padding ->
                                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                                    when (currentDestination) {
                                        AuralisDestination.Library -> {
                                            FeatureTourHost(screenKey = FeatureTourCatalog.LIBRARY, steps = FeatureTourCatalog.steps(FeatureTourCatalog.LIBRARY)) {
LibraryScreen(
                                                episodes = libraryEpisodes,
                                                continueListeningEpisodes = continueListeningEpisodes,
                                                favoriteEpisodes = episodes.filter { it.isFavorite },
                                                allEpisodes = episodes,
                                                playlists = playlists,
                                                selectedPlaylistId = selectedPlaylistId,
                                                selectedPlaylistItems = selectedPlaylistItems,
                                                onSelectPlaylist = { selectedPlaylistId = it },
                                                onCreatePlaylist = { name ->
                                                    lifecycleScope.launch {
                                                        runCatching { playlistRepository.createPlaylist(name) }
                                                            .onSuccess { selectedPlaylistId = it }
                                                            .onFailure { Toast.makeText(this@MainActivity, "ساخت فهرست انجام نشد.", Toast.LENGTH_SHORT).show() }
                                                    }
                                                },
                                                onDeletePlaylist = { id ->
                                                    lifecycleScope.launch { playlistRepository.deletePlaylist(id) }
                                                },
                                                onRenamePlaylist = { id, name ->
                                                    lifecycleScope.launch {
                                                        runCatching { playlistRepository.renamePlaylist(id, name) }
                                                            .onFailure { Toast.makeText(this@MainActivity, "تغییر نام فهرست انجام نشد.", Toast.LENGTH_SHORT).show() }
                                                    }
                                                },
                                                onAddEpisodeToPlaylist = { playlistId, episode ->
                                                    lifecycleScope.launch {
                                                        val added = playlistRepository.addEpisode(playlistId, episode.id)
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            if (added) "به فهرست پخش اضافه شد." else "این قسمت از قبل در فهرست است.",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                },
                                                onRemovePlaylistItem = { playlistId, episodeId ->
                                                    lifecycleScope.launch { playlistRepository.removeEpisode(playlistId, episodeId) }
                                                },
                                                onMovePlaylistItem = { playlistId, episodeId, offset ->
                                                    lifecycleScope.launch { playlistRepository.moveEpisode(playlistId, episodeId, offset) }
                                                },
                                                onPlayPlaylist = { items ->
                                                    val resolved = items.mapNotNull { item ->
                                                        episodes.firstOrNull { it.id == item.episodeId }
                                                            ?: episodes.firstOrNull {
                                                                !item.sourceId.isNullOrBlank() &&
                                                                    !item.remoteId.isNullOrBlank() &&
                                                                    it.sourceId == item.sourceId && it.remoteId == item.remoteId
                                                            }
                                                    }
                                                    val playable = resolved.filter { it.localUri != null || !it.audioUrl.isNullOrBlank() }
                                                    if (playable.isNotEmpty()) {
                                                        playEpisode(playable.first())
                                                        playable.drop(1).forEach { enqueueEpisode(it) }
                                                        showNowPlaying = true
                                                    }
                                                    if (playable.size != items.size) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            (items.size - playable.size).toString() + " قسمت به‌دلیل در دسترس نبودن منبع رد شد.",
                                                            Toast.LENGTH_LONG,
                                                        ).show()
                                                    }
                                                },
                                                onToggleFavorite = { episode, favorite ->
                                                    lifecycleScope.launch { playlistRepository.setFavorite(episode.id, favorite) }
                                                },
                                                onImportClick = {
                                                    openAudio.launch(arrayOf("audio/*", "application/ogg"))
                                                },
                                                onImportFolderClick = {
                                                    openAudioFolder.launch(null)
                                                },
                                                onEpisodeClick = { episode ->
                                                    playEpisode(episode)
                                                    showNowPlaying = true
                                                },
                                                onQueueEpisode = { episode -> enqueueEpisode(episode) },
                                                onPlayNextEpisode = { episode -> enqueueEpisode(episode, playNext = true) },
                                                onEpisodeDelete = { episode ->
                                                    libraryRepository.deleteEpisode(episode.id)
                                                },
                                                onSetPlayed = { episode, played ->
                                                    lifecycleScope.launch { libraryRepository.setEpisodePlayed(episode.id, played) }
                                                },
                                            )
                            }

                                        }
                                        AuralisDestination.Explore -> {
                                            FeatureTourHost(screenKey = FeatureTourCatalog.EXPLORE, steps = FeatureTourCatalog.steps(FeatureTourCatalog.EXPLORE)) {
ExploreScreen(
                                                onImportClick = {
                                                    openAudio.launch(arrayOf("audio/*"))
                                                },
                                                catalogRepository = catalogRepository,
                                                initialPodcastId = pendingCatalogPodcastId,
                                                onInitialPodcastOpened = { pendingCatalogPodcastId = null },
                                                feedSubscriptionRepository = feedSubscriptionRepository,
                                                onPlayFeedEpisode = { episode ->
                                                    playEpisode(episode)
                                                    showNowPlaying = true
                                                },
                                                onDownloadFeedEpisode = { episode ->
                                                    lifecycleScope.launch {
                                                        val task = libraryRepository.enqueueFeedDownload(episode)
                                                        if (task != null) {
                                                            DownloadQueueScheduler.enqueue(applicationContext)
                                                            showDownloads = true
                                                        }
                                                    }
                                                },
                                                downloadedIdentities = downloadedIdentities,
                                                downloadingIdentities = downloadingIdentities,
                                                downloadProgress = downloadProgress,
                                                downloadErrors = downloadErrors,
                                                libraryIdentities = libraryIdentities,
                                                favoriteIdentities = episodes.mapNotNull { episode ->
                                                    val sourceId = episode.sourceId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                                    val remoteId = episode.remoteId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                                    DownloadIdentity(sourceId, remoteId).takeIf { episode.isFavorite }
                                                }.toSet(),
                                                isDownloaded = libraryRepository::isDownloaded,
                                                onSetCatalogFavorite = { podcast, catalogEpisode, favorite ->
                                                    val stored = libraryRepository.addOrGetStreamEpisode(catalogEpisode, podcast)
                                                    playlistRepository.setFavorite(stored.id, favorite)
                                                },
                                                onAddToLibrary = { podcast, catalogEpisode ->
                                                    libraryRepository.addToLibrary(catalogEpisode, podcast)
                                                },
                                                onRemoveFromLibrary = { _, catalogEpisode ->
                                                    libraryRepository.removeFromLibrary(
                                                        DownloadIdentity(catalogSourceId, catalogEpisode.id),
                                                    )
                                                },
                                                onStreamEpisode = { podcast, catalogEpisode ->
                                                    lifecycleScope.launch {
                                                        val episode = libraryRepository.addOrGetStreamEpisode(
                                                            catalogEpisode,
                                                            podcast,
                                                        )
                                                        libraryRepository.setCurrentEpisode(episode.id)
                                                        playEpisode(episode)
                                                        showNowPlaying = true
                                                    }
                                                },
                                                onQueueEpisode = { podcast, catalogEpisode ->
                                                    lifecycleScope.launch {
                                                        val episode = libraryRepository.addOrGetStreamEpisode(
                                                            catalogEpisode,
                                                            podcast,
                                                        )
                                                        enqueueEpisode(episode)
                                                    }
                                                },
                                                onPlayNextEpisode = { podcast, catalogEpisode ->
                                                    lifecycleScope.launch {
                                                        val episode = libraryRepository.addOrGetStreamEpisode(
                                                            catalogEpisode,
                                                            podcast,
                                                        )
                                                        enqueueEpisode(episode, playNext = true)
                                                    }
                                                },
                                                onDownloadEpisode = { podcast, catalogEpisode ->
                                                    if (catalogEpisode.audioUrl.isBlank()) return@ExploreScreen
                                                    lifecycleScope.launch {
                                                        val task = libraryRepository.enqueueDownload(
                                                            catalogEpisode,
                                                            podcast,
                                                        )
                                                        if (task != null) {
                                                            DownloadQueueScheduler.enqueue(applicationContext)
                                                            showDownloads = true
                                                        }
                                                    }
                                                },
                                                onCancelDownload = { _, catalogEpisode ->
                                                    libraryRepository.cancelDownload(
                                                        DownloadIdentity(catalogSourceId, catalogEpisode.id),
                                                    )
                                                },
                                            )
                            }

                                        }
                                        AuralisDestination.Search -> {
                                            SearchScreen(
                                                catalogPodcasts = catalogPodcasts,
                                                catalogEpisodes = catalogEpisodes,
                                                downloadTasks = downloadTasks.orEmpty().filter { task ->
                                                    task.status != com.auralis.app.data.db.DownloadTaskStatus.COMPLETED ||
                                                        libraryRepository.isDownloaded(task.identity())
                                                },
                                                onSearchLocal = { query -> libraryRepository.searchForPlayback(query) },
                                                onSearchTranscripts = { query -> transcriptRepository.search(query) },
                                                onTranscriptResultClick = { hit ->
                                                    val targetEpisode = episodes.firstOrNull { it.id == hit.episodeId }
                                                    if (targetEpisode != null) {
                                                        if (targetEpisode.id == currentEpisodeId) hit.startMs?.let(::seekTo)
                                                        else playEpisode(targetEpisode, hit.startMs)
                                                        showNowPlaying = true
                                                    }
                                                },
                                                onResultClick = { result ->
                                                    when {
                                                        result.episode != null -> {
                                                            playEpisode(result.episode)
                                                            showNowPlaying = true
                                                        }
                                                        result.catalogEpisode != null -> {
                                                            val podcast = result.podcast
                                                                ?: catalogPodcasts.firstOrNull { it.id == result.catalogEpisode.podcastId }
                                                            if (podcast != null) {
                                                                lifecycleScope.launch {
                                                                    val episode = libraryRepository.addOrGetStreamEpisode(result.catalogEpisode, podcast)
                                                                    libraryRepository.setCurrentEpisode(episode.id)
                                                                    playEpisode(episode)
                                                                    showNowPlaying = true
                                                                }
                                                            }
                                                        }
                                                        result.podcast != null -> {
                                                            pendingCatalogPodcastId = result.podcast.id
                                                            currentDestination = AuralisDestination.Explore
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                        AuralisDestination.Profile -> {
                                            FeatureTourHost(screenKey = FeatureTourCatalog.PROFILE, steps = FeatureTourCatalog.steps(FeatureTourCatalog.PROFILE)) {
ProfileScreen(
                                                episodeCount = libraryEpisodes.size,
                                                versionName = BuildConfig.VERSION_NAME,
                                                versionCode = BuildConfig.VERSION_CODE,
                                                onOpenSettings = { showSettings = true },
                                                onOpenDownloads = { showDownloads = true },
                                            )
                            }

                                        }
                                        else -> { }
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (showIntro) setIntroSystemUiVisible(visible = false)
    }

    private fun finishIntro(outcome: IntroPlaybackOutcome) {
        if (!showIntro) return
        if (IntroLaunchPolicy.shouldPersistCompletion(outcome)) {
            getSharedPreferences(IntroLaunchPolicy.PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(IntroLaunchPolicy.COMPLETED_KEY, true)
                .apply()
        }
        showIntro = false
        setIntroSystemUiVisible(visible = true)
        if (outcome == IntroPlaybackOutcome.FAILED) {
            Toast.makeText(
                this,
                "ویدئوی معرفی پخش نشد؛ در اجرای بعدی دوباره تلاش می‌شود.",
                Toast.LENGTH_LONG,
            ).show()
        }
        requestNotificationPermissionIfNeeded()
    }

    private fun setIntroSystemUiVisible(visible: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onDestroy() {
        controller?.release()
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}

private fun navIconColor(selected: Boolean): Color =
    if (selected) AuralisColors.PrimaryBlue else AuralisColors.TextTertiary

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = AuralisColors.PrimaryBlue,
    selectedTextColor = AuralisColors.PrimaryBlue,
    indicatorColor = AuralisColors.SurfaceElevated,
    unselectedIconColor = AuralisColors.TextTertiary,
    unselectedTextColor = AuralisColors.TextTertiary,
)
