package com.netflix.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.Download
import androidx.media3.ui.PlayerView
import com.netflix.app.data.AppState
import com.netflix.app.data.DownloadMeta
import com.netflix.app.data.OfflineDownloads
import com.netflix.app.ui.Nav
import com.netflix.app.ui.components.AppIcons
import com.netflix.app.ui.components.PlayerBottomAction
import com.netflix.app.ui.components.PlayerOverlay
import com.netflix.app.ui.components.PlayerQualityChip
import com.netflix.app.ui.components.PlayerSeekBar
import com.netflix.app.ui.components.PlayerSheetOption
import com.netflix.app.ui.components.formatPlayerSpeed
import com.netflix.app.ui.components.formatPlayerTime
import com.netflix.app.ui.theme.FxColors
import kotlinx.coroutines.delay

private data class OfflineTrack(
    val group: TrackGroup,
    val label: String,
    val language: String,
    val selected: Boolean,
)

/** Plays a completed Download with the same chrome as the online player. */
@OptIn(UnstableApi::class)
@Composable
fun OfflinePlayerScreen(downloadId: String, nav: Nav) {
    val context = LocalContext.current
    val activity = context as Activity
    var download by remember(downloadId) { mutableStateOf(OfflineDownloads.get(downloadId)) }
    LaunchedEffect(downloadId) {
        OfflineDownloads.refresh()
        download = OfflineDownloads.get(downloadId)
    }

    BackHandler { nav.back() }

    DisposableEffect(Unit) {
        val window = activity.window
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val current = download
    if (current == null || current.state != Download.STATE_COMPLETED) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text(
                if (current == null) "Download not found." else "This download isn't complete yet.",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        return
    }

    val meta = remember(current.request.id) {
        DownloadMeta.from(current.request.data.toString(Charsets.UTF_8))
    }
    val player = remember(current.request.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaSource(OfflineDownloads.mediaSource(current.request))
            val params = trackSelectionParameters.buildUpon()
            if (!meta?.subtitle.isNullOrBlank() && !meta.subtitle.equals("Off", true)) {
                val lang = meta.textLanguage.takeIf { it.isNotBlank() }
                if (lang != null) params.setPreferredTextLanguage(lang)
                else params.setSelectUndeterminedTextLanguage(true)
            } else {
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            }
            trackSelectionParameters = params.build()
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var buffered by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var speedSheet by remember { mutableStateOf(false) }
    var tracksSheet by remember { mutableStateOf(false) }
    var qualitySheet by remember { mutableStateOf(false) }
    var audioTracks by remember { mutableStateOf<List<OfflineTrack>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<OfflineTrack>>(emptyList()) }
    var seekFlash by remember { mutableStateOf<String?>(null) }
    var seekFlashVisible by remember { mutableStateOf(false) }
    var seekFlashTick by remember { mutableIntStateOf(0) }
    var lastSaveAt by remember { mutableLongStateOf(0L) }

    fun saveProgress() {
        val m = meta ?: return
        if (duration <= 5_000L || position <= 0L || m.titleId.isBlank()) return
        val fraction = (position.toFloat() / duration).coerceIn(0f, 1f)
        if (fraction >= 0.95f) AppState.clearProgress(m.titleId)
        else if (fraction > 0f) AppState.setProgress(m.titleId, m.playId, fraction.coerceAtLeast(0.001f))
    }

    DisposableEffect(player) {
        onDispose {
            saveProgress()
            player.release()
        }
    }

    fun flashSeek(label: String) {
        seekFlash = label
        seekFlashVisible = true
        seekFlashTick++
    }

    LaunchedEffect(seekFlashTick) {
        if (seekFlashTick > 0) {
            delay(700)
            seekFlashVisible = false
        }
    }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            buffered = player.bufferedPosition.coerceAtLeast(0L)
            isPlaying = player.isPlaying
            buffering = player.playbackState == ExoPlayer.STATE_BUFFERING
            val audio = ArrayList<OfflineTrack>()
            val text = ArrayList<OfflineTrack>()
            for (group in player.currentTracks.groups) {
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audio += group.toTrack()
                    C.TRACK_TYPE_TEXT -> text += group.toTrack()
                }
            }
            if (audio != audioTracks) audioTracks = audio
            if (text != textTracks) textTracks = text
            val now = System.currentTimeMillis()
            if (now - lastSaveAt >= 5_000L && duration > 5_000L && position > 0L) {
                saveProgress()
                lastSaveAt = now
            }
            delay(500)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, locked, speedSheet, tracksSheet, qualitySheet) {
        if (controlsVisible && isPlaying && !locked && !speedSheet && !tracksSheet && !qualitySheet) {
            delay(4_000)
            controlsVisible = false
        }
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
        controlsVisible = true
    }

    fun seekBy(deltaMs: Long) {
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, duration.coerceAtLeast(0L)))
        controlsVisible = true
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
        )

        Row(Modifier.fillMaxSize()) {
            listOf(-1, 1).forEach { dir ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(locked) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = {
                                if (!locked) {
                                    if (dir < 0) { seekBy(-10_000); flashSeek("-10") }
                                    else { seekBy(10_000); flashSeek("+10") }
                                }
                            },
                        )
                    },
                )
            }
        }

        if (buffering) {
            CircularProgressIndicator(color = FxColors.Red, modifier = Modifier.align(Alignment.Center).size(56.dp))
        }

        val flashLabel = seekFlash
        AnimatedVisibility(
            visible = seekFlashVisible && flashLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (flashLabel?.startsWith("-") == true) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 56.dp),
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (flashLabel?.startsWith("-") == true) AppIcons.Replay10 else AppIcons.Forward10,
                    null, tint = Color.White, modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("${flashLabel.orEmpty().drop(1)} s", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        AnimatedVisibility(controlsVisible && !locked, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Back, "Back", tint = Color.White, modifier = Modifier.size(30.dp).clickable { nav.back() })
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(meta?.title ?: "Download", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        if (!meta?.episode.isNullOrBlank()) {
                            Text(meta.episode, color = FxColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Text(
                        meta?.resolution?.takeIf { it.isNotBlank() } ?: "Downloaded",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Icon(AppIcons.Cast, "Cast", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                    Icon(AppIcons.Replay10, "Back 10", tint = Color.White, modifier = Modifier.size(48.dp).clickable {
                        seekBy(-10_000); flashSeek("-10")
                    })
                    Icon(
                        if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(72.dp).clickable { togglePlay() },
                    )
                    Icon(AppIcons.Forward10, "Forward 10", tint = Color.White, modifier = Modifier.size(48.dp).clickable {
                        seekBy(10_000); flashSeek("+10")
                    })
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayerSeekBar(
                            fraction = if (duration > 0) position.toFloat() / duration else 0f,
                            buffered = if (duration > 0) buffered.toFloat() / duration else 0f,
                            onSeek = { v ->
                                player.seekTo((v * duration).toLong())
                                position = (v * duration).toLong()
                                controlsVisible = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(formatPlayerTime((duration - position).coerceAtLeast(0)), color = Color.White, fontSize = 13.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        PlayerBottomAction(AppIcons.Speed, "Speed (${formatPlayerSpeed(speed)}x)") { speedSheet = true }
                        PlayerBottomAction(AppIcons.LockOpen, "Lock") { locked = true; controlsVisible = true }
                        PlayerBottomAction(AppIcons.HighQuality, "Quality (${meta?.resolution?.takeIf { it.isNotBlank() } ?: "Downloaded"})") { qualitySheet = true }
                        PlayerBottomAction(AppIcons.Subtitles, "Audio & Subtitles") { tracksSheet = true }
                    }
                }
            }
        }

        if (locked) {
            AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                Column(Modifier.padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, Color.White, CircleShape).clickable { locked = false },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Lock, "Unlock", tint = Color.White) }
                    Text("Screen Locked", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("Tap to unlock", color = FxColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        if (speedSheet) {
            PlayerOverlay({ speedSheet = false }) {
                Text("Playback Speed", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f).forEach { s ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                speed = s
                                player.setPlaybackSpeed(s)
                                speedSheet = false
                            },
                        ) {
                            Box(Modifier.size(if (s == speed) 22.dp else 14.dp).clip(CircleShape).background(if (s == speed) Color.White else Color(0xFF808080)))
                            Text(
                                "${formatPlayerSpeed(s)}x" + if (s == 1f) " (Normal)" else "",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (s == speed) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        if (qualitySheet) {
            PlayerOverlay({ qualitySheet = false }) {
                Text("Video Quality", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                PlayerSheetOption(meta?.resolution?.takeIf { it.isNotBlank() } ?: "Downloaded quality", true) {}
                Text(
                    "This is the resolution stored in the offline copy. To use another resolution, download the title again.",
                    color = FxColors.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                )
                Text(
                    "Done",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { qualitySheet = false }.padding(horizontal = 32.dp, vertical = 10.dp),
                )
            }
        }

        if (tracksSheet) {
            PlayerOverlay({ tracksSheet = false }) {
                Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text("Audio", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        if (audioTracks.isEmpty()) {
                            Text(meta?.audio?.ifBlank { "Default" } ?: "Default", color = FxColors.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
                        }
                        audioTracks.forEach { track ->
                            PlayerSheetOption(
                                track.label + if (track.language.isNotBlank()) " (${track.language})" else "",
                                track.selected,
                            ) {
                                val params = player.trackSelectionParameters.buildUpon()
                                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                    .addOverride(TrackSelectionOverride(track.group, 0))
                                player.trackSelectionParameters = params.build()
                            }
                        }
                    }
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        Text("Subtitles", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        PlayerSheetOption("Off", textTracks.none { it.selected }) {
                            val params = player.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            player.trackSelectionParameters = params.build()
                        }
                        textTracks.forEach { track ->
                            PlayerSheetOption(
                                track.label + if (track.language.isNotBlank()) " (${track.language})" else "",
                                track.selected,
                            ) {
                                val params = player.trackSelectionParameters.buildUpon()
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .addOverride(TrackSelectionOverride(track.group, 0))
                                player.trackSelectionParameters = params.build()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "Done",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { tracksSheet = false }.padding(horizontal = 32.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private fun androidx.media3.common.Tracks.Group.toTrack(): OfflineTrack {
    val format: Format = getTrackFormat(0)
    val label = format.label?.takeIf { it.isNotBlank() }
        ?: format.language?.takeIf { it.isNotBlank() }
        ?: if (type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitles"
    return OfflineTrack(
        group = mediaTrackGroup,
        label = label,
        language = format.language.orEmpty(),
        selected = isTrackSelected(0),
    )
}
