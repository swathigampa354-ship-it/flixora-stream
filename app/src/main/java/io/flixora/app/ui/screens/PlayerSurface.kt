package io.flixora.app.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.flixora.app.playback.PlaybackEngine

/**
 * Hosts the video surface.
 *
 * The controls are **ours** (the approved Compose overlay), so ExoPlayer's own
 * PlayerView controls are switched off completely — the task explicitly says not
 * to replace the app's player UI with the default one.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerSurface(
    engine: PlaybackEngine,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
) {
    val context = LocalContext.current
    Box(
        modifier.pointerInput(engine) {
            detectTapGestures(
                onTap = { onTap() },
                onDoubleTap = { offset ->
                    if (offset.x < size.width / 2f) onDoubleTapLeft() else onDoubleTapRight()
                },
            )
        },
    ) {
        val native = engine as? io.flixora.app.playback.NativePlayerEngine
        if (native != null) {
            AndroidView(
                factory = {
                    PlayerView(context).apply {
                        player = native.player
                        useController = false            // approved overlay owns controls
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view -> view.player = null },
            )
            // Keep position/duration fresh for the overlay without a handler thread.
            androidx.compose.runtime.LaunchedEffect(native) {
                while (true) {
                    native.tick()
                    kotlinx.coroutines.delay(250)
                }
            }
        } else {
            io.flixora.app.playback.EmbeddedPlayerComposable(
                engine = engine,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
