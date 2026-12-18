package com.auralis.app.ui.screens

import android.net.Uri
import android.util.Log
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.auralis.app.R

private const val INTRO_VIDEO_TAG = "AuralisIntro"

@Composable
fun IntroVideoScreen(
    onCompleted: () -> Unit,
    onPlaybackFailed: () -> Unit,
    onAbandoned: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCompleted by rememberUpdatedState(onCompleted)
    val currentOnPlaybackFailed by rememberUpdatedState(onPlaybackFailed)
    val currentOnAbandoned by rememberUpdatedState(onAbandoned)

    val player = remember(context) {
        ExoPlayer.Builder(context).build()
    }

    val reportPlaybackUnavailable = remember(player) {
        { error: PlaybackException ->
            Log.e(
                INTRO_VIDEO_TAG,
                "Intro video playback failed (${error.errorCodeName})",
                error,
            )
            currentOnPlaybackFailed()
        }
    }

    BackHandler(onBack = currentOnAbandoned)

    DisposableEffect(player, lifecycleOwner) {
        var hasFinished = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !hasFinished) {
                    hasFinished = true
                    currentOnCompleted()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!hasFinished) {
                    hasFinished = true
                    reportPlaybackUnavailable(error)
                }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.play()
                Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }

        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        player.setMediaItem(
            MediaItem.fromUri(
                Uri.parse("android.resource://${context.packageName}/${R.raw.auralis_intro}"),
            ),
        )
        player.prepare()
        player.playWhenReady = true

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
            TextureView(viewContext).apply {
                player.setVideoTextureView(this)
            }
        },
    )
}
