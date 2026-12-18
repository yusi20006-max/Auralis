package com.auralis.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

/**
 * Home-screen playback controls backed by the same Media3 session as the notification.
 * The widget is a client of PlaybackService; it never owns a player or polls playback state.
 */
class PlaybackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        PlaybackWidgetUi.refresh(context, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH || intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val pendingResult = goAsync()
            val manager = AppWidgetManager.getInstance(context)
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                ?: manager.getAppWidgetIds(ComponentName(context, PlaybackWidgetProvider::class.java))
            PlaybackWidgetUi.refresh(context, ids) { pendingResult.finish() }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_REFRESH = "com.auralis.app.action.REFRESH_PLAYBACK_WIDGET"

        /** Called only for meaningful session changes, not for position ticks. */
        fun requestUpdate(context: Context) {
            context.sendBroadcast(
                Intent(context, PlaybackWidgetProvider::class.java).setAction(ACTION_REFRESH),
            )
        }
    }
}

class PlaybackWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TOGGLE) return
        val pendingResult = goAsync()
        val widgetIds = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, PlaybackWidgetProvider::class.java))
        if (widgetIds.isEmpty()) {
            pendingResult.finish()
            return
        }

        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            try {
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                val shouldPause = PlaybackWidgetPresentation.isPauseAction(
                    isPlaying = controller.isPlaying,
                    playWhenReady = controller.playWhenReady,
                    playbackState = controller.playbackState,
                )
                if (shouldPause) controller.pause() else controller.play()
                PlaybackWidgetUi.render(context, widgetIds, controller)
            } finally {
                MediaController.releaseFuture(future)
                pendingResult.finish()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    companion object {
        const val ACTION_TOGGLE = "com.auralis.app.action.TOGGLE_WIDGET_PLAYBACK"
    }
}

internal object PlaybackWidgetPresentation {
    fun isPauseAction(isPlaying: Boolean, playWhenReady: Boolean, playbackState: Int): Boolean =
        isPlaying || (playWhenReady && playbackState == Player.STATE_BUFFERING)

    fun title(metadataTitle: CharSequence?, fallbackTitle: CharSequence?): String? =
        metadataTitle?.toString()?.trim()?.takeIf(String::isNotEmpty)
            ?: fallbackTitle?.toString()?.trim()?.takeIf(String::isNotEmpty)
}

private object PlaybackWidgetUi {
    fun refresh(context: Context, widgetIds: IntArray, onComplete: (() -> Unit)? = null) {
        if (widgetIds.isEmpty()) {
            onComplete?.invoke()
            return
        }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            try {
                val controller = runCatching { future.get() }.getOrNull()
                if (controller != null) {
                    render(context, widgetIds, controller)
                } else {
                    renderEmpty(context, widgetIds)
                }
            } finally {
                MediaController.releaseFuture(future)
                onComplete?.invoke()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun render(context: Context, widgetIds: IntArray, controller: Player) {
        val manager = AppWidgetManager.getInstance(context)
        val item = controller.currentMediaItem
        val metadata = item?.mediaMetadata ?: controller.mediaMetadata
        val title = PlaybackWidgetPresentation.title(metadata.title, null)
        val artist = metadata.artist?.toString()?.trim()?.takeIf(String::isNotEmpty)
        val pauseAction = PlaybackWidgetPresentation.isPauseAction(
            controller.isPlaying,
            controller.playWhenReady,
            controller.playbackState,
        )
        val artwork = loadArtwork(context, metadata.artworkData, metadata.artworkUri)

        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_playback)
            views.setTextViewText(
                R.id.widget_title,
                title ?: context.getString(R.string.widget_no_episode),
            )
            views.setTextViewText(
                R.id.widget_subtitle,
                artist ?: context.getString(R.string.app_name),
            )
            views.setTextViewText(R.id.widget_play_pause, if (pauseAction) "Ⅱ" else "▶")
            views.setContentDescription(
                R.id.widget_play_pause,
                context.getString(if (pauseAction) R.string.widget_pause else R.string.widget_play),
            )
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artwork)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher)
            }
            views.setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, id))
            views.setOnClickPendingIntent(R.id.widget_play_pause, toggleIntent(context, id))
            manager.updateAppWidget(id, views)
        }
    }

    private fun renderEmpty(context: Context, widgetIds: IntArray) {
        val manager = AppWidgetManager.getInstance(context)
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_playback)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_no_episode))
            views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_play_pause, "▶")
            views.setContentDescription(R.id.widget_play_pause, context.getString(R.string.widget_play))
            views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher)
            views.setOnClickPendingIntent(R.id.widget_root, openPlayerIntent(context, id))
            views.setOnClickPendingIntent(R.id.widget_play_pause, toggleIntent(context, id))
            manager.updateAppWidget(id, views)
        }
    }

    private fun loadArtwork(context: Context, data: ByteArray?, uri: Uri?): Bitmap? {
        if (data != null && data.isNotEmpty()) {
            BitmapFactory.decodeByteArray(data, 0, data.size)?.let { return it }
        }
        if (uri != null) {
            return runCatching {
                context.contentResolver.openInputStream(uri)?.use { input -> BitmapFactory.decodeStream(input) }
            }.getOrNull()
        }
        return null
    }

    private fun openPlayerIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context, widgetId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun toggleIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, PlaybackWidgetActionReceiver::class.java).apply {
            action = PlaybackWidgetActionReceiver.ACTION_TOGGLE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }
        return PendingIntent.getBroadcast(
            context, widgetId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
