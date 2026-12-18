package com.auralis.app.ui.screens

import android.net.Uri
import android.util.Log
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.auralis.app.R

private const val INTRO_VIDEO_TAG = "AuralisIntro"

@Composable
fun IntroVideoScreen(
    onCompleted: () -> Unit,
    onPlaybackFailed: () -> Unit,
    onAbandoned: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCompleted by rememberUpdatedState(onCompleted)
    val currentOnPlaybackFailed by rememberUpdatedState(onPlaybackFailed)
    val currentOnAbandoned by rememberUpdatedState(onAbandoned)
    var hasCompleted by remember { mutableStateOf(false) }
    var hasReportedUnavailable by remember { mutableStateOf(false) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    val completeIntro = remember {
        {
            if (!hasCompleted && !hasReportedUnavailable) {
                hasCompleted = true
                currentOnCompleted()
            }
        }
    }
    val reportPlaybackUnavailable = remember {
        {
            if (!hasCompleted && !hasReportedUnavailable) {
                hasReportedUnavailable = true
                currentOnPlaybackFailed()
            }
        }
    }

    // Leaving the intro is not the same as successfully watching it.
    BackHandler(onBack = {
        if (!hasCompleted && !hasReportedUnavailable) {
            hasReportedUnavailable = true
            currentOnAbandoned()
        }
    })

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
            VideoView(viewContext).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                setOnCompletionListener { completeIntro() }
                setOnErrorListener { _, what, extra ->
                    Log.e(INTRO_VIDEO_TAG, "Intro video playback failed (what=$what, extra=$extra)")
                    reportPlaybackUnavailable()
                    true
                }
                setOnPreparedListener {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        start()
                    }
                }
                try {
                    setVideoURI(
                        Uri.parse("android.resource://${viewContext.packageName}/${R.raw.auralis_intro}"),
                    )
                } catch (error: RuntimeException) {
                    Log.e(INTRO_VIDEO_TAG, "Unable to initialize intro video resource", error)
                    reportPlaybackUnavailable()
                }
                videoView = this
            }
        },
        update = {},
    )

    DisposableEffect(videoView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> videoView?.start()
                Lifecycle.Event.ON_STOP -> videoView?.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoView?.stopPlayback()
            videoView = null
        }
    }
}
