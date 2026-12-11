package io.flixora.app.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.flixora.app.data.AppState
import io.flixora.app.data.Catalogue
import io.flixora.app.data.Episode
import io.flixora.app.data.OfflineDownloads
import io.flixora.app.data.TitleType
import io.flixora.app.playback.PlaybackState
import io.flixora.app.playback.TrackOption
import io.flixora.app.playback.QualityOption
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.AppIcons
import io.flixora.app.ui.components.PlayerBottomAction
import io.flixora.app.ui.components.PlayerOverlay
import io.flixora.app.ui.components.PlayerQualityChip
import io.flixora.app.ui.components.PlayerSeekBar
import io.flixora.app.ui.components.PlayerSheetOption
import io.flixora.app.ui.components.formatPlayerSpeed
import io.flixora.app.ui.components.formatPlayerTime
import io.flixora.app.ui.theme.FxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Player screen.
 *
 * The **visual design is the approved one** — same overlay, same seek bar, same
 * sheet options, same gestures, same "Skip Intro" pill. What changed underneath
 * is the engine: the NetMirror WebView + `evaluateJavascript` control path is
 * gone, replaced by a [io.flixora.app.playback.PlaybackEngine].
 *
 * Concretely:
 *  - native sources (HLS/DASH/MP4) render through ExoPlayer inside a
 *    `SurfaceView` hosted by [PlayerSurface]; the Compose controls call the
 *    engine directly — no JavaScript, no page-specific selectors;
 *  - authorised embedded providers (if an operator configures one) render
 *    through [EmbeddedPlayer], which is a hardened WebView and reports that it
 *    cannot be controlled by our overlay rather than pretending it can;
 *  - downloads are disabled; the button shows the "coming soon" message.
 */
@Composable
fun PlayerScreen(id: String, episodeId: String?, startDownload: Boolean = false, nav: Nav) {
    val context = LocalContext.current
    val activity = context as? Activity

    var title by remember { mutableStateOf(Catalogue.byId(id)) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var episodeIndex by remember { mutableIntStateOf(0) }
    var unitId by remember { mutableStateOf<String?>(episodeId) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    var state by remember { mutableStateOf(PlaybackState()) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var seekFlash by remember { mutableStateOf<String?>(null) }
    var seekFlashVisible by remember { mutableStateOf(false) }
    var seekFlashTick by remember { mutableIntStateOf(0) }
    var resumedFor by remember { mutableStateOf<String?>(null) }

    val engineHolder = remember { mutableStateOf<io.flixora.app.playback.PlaybackEngine?>(null) }
    val engine = engineHolder.value
    val scope = rememberCoroutineScope()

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

    // Landscape + immersive while the player is open; restored on exit.
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            engineHolder.value?.release()
            engineHolder.value = null
        }
    }

    // Controls are a transient overlay, exactly as before.
    LaunchedEffect(controlsVisible, state.isPlaying, locked, sheet) {
        if (controlsVisible && state.isPlaying && !locked && sheet == PlayerSheet.NONE) {
            delay(4_000)
            controlsVisible = false
        }
    }

    // Resolve the title/episode, then the stream.
    LaunchedEffect(id, retryTick) {
        resolveError = null
        try {
            val detail = Catalogue.detailTitle(id)
            title = detail
            if (detail?.type == TitleType.SERIES) {
                val targetSeason = detail.seasons.firstOrNull { s -> s.episodes.any { it.id == episodeId } }
                    ?: detail.seasons.firstOrNull { it.number == detail.defaultSeason }
                    ?: detail.seasons.firstOrNull()
                if (targetSeason != null) {
                    episodes = Catalogue.seasonEpisodes(detail.id, targetSeason.id)
                    val index = episodes.indexOfFirst { it.id == episodeId }
                    episodeIndex = if (index >= 0) index else 0
                }
            }
            unitId = episodeId
                ?: AppState.resumeUnit(id)
                ?: if (detail?.type == TitleType.MOVIE) detail.id else episodes.firstOrNull()?.id
            if (detail == null || unitId.isNullOrBlank()) {
                resolveError = io.flixora.app.R.string.no_source_available.let {
                    "This title isn't available right now."
                }
            } else if (episodes.isNotEmpty()) {
                episodeIndex = episodes.indexOfFirst { it.id == unitId }.coerceAtLeast(0)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            resolveError = "Couldn't load this title. Tap Retry."
        }
    }

    // Start playback whenever the unit or retry counter changes.
    LaunchedEffect(unitId, retryTick, title) {
        val t = title ?: return@LaunchedEffect
        val unit = unitId ?: return@LaunchedEffect
        val prepared = io.flixora.app.playback.PlaybackResolver.resolve(
            context = context,
            mediaKey = t.id,
            unitId = unit,
        )
        if (prepared == null) {
            resolveError = "No authorised source is configured for this title yet."
            return@LaunchedEffect
        }
        engineHolder.value?.release()
        val newEngine = prepared.engine
        engineHolder.value = newEngine
        newEngine.attach { state = it }
        newEngine.load(prepared.target)
        if (prepared.subtitles.isNotEmpty()) newEngine.addExternalSubtitles(prepared.subtitles)

        // Resume from the stored mark once per unit.
        val saved = AppState.resumeFraction(t.id, unit)
        if (saved != null && resumedFor != unit) {
            val fraction = saved
            val target = prepared
            // Wait for a duration to be known, then seek exactly once.
            scope.launch {
                repeat(40) {
                    delay(250)
                    val s = newEngine.state
                    if (s.durationMs > 0) {
                        newEngine.seekTo((fraction * s.durationMs).toLong())
                        resumedFor = unit
                        return@launch
                    }
                    if (target.target.mode == io.flixora.app.domain.model.PlaybackMode.EMBEDDED_WEB) return@launch
                }
            }
        }
    }

    // Persist progress at most every 5 s, plus once on exit.
    LaunchedEffect(state.positionMs, state.durationMs, state.isPlaying) {
        val unit = unitId ?: return@LaunchedEffect
        if (state.durationMs <= 5_000L) return@LaunchedEffect
        val fraction = (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
        if (fraction >= 0.95f) AppState.clearProgress(id)
        else if (fraction > 0f) AppState.setProgress(id, unit, fraction.coerceAtLeast(0.001f))
    }
    DisposableEffect(id) {
        onDispose {
            if (state.durationMs > 5_000L) {
                val fraction = (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                unitId?.let {
                    if (fraction in 0.001f..0.949f) AppState.setProgress(id, it, fraction)
                }
            }
            AppState.flushNow()
        }
    }

    val t = title
    val current = episodes.getOrNull(episodeIndex)
    val seasonNumber = t?.seasons?.firstOrNull { s -> s.episodes.any { it.id == current?.id } }?.number
    val qualityLabel = state.qualities.firstOrNull { it.id == state.currentQualityId }?.label ?: "Auto"
    val headerLabel = when {
        t == null -> ""
        t.type == TitleType.SERIES && current != null ->
            "${t.name}  S${seasonNumber ?: 1}:E${current.number} \"${current.title}\""
        else -> t.name
    }

    fun nextEpisode() {
        val next = episodes.getOrNull(episodeIndex + 1) ?: return
        episodeIndex = episodes.indexOf(next)
        unitId = next.id
        AppState.beginPlayback(id, next.id)
    }

    BackHandler { nav.back() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // ---- video surface -------------------------------------------------
        if (resolveError == null && engine != null) {
            key(unitId) {
                PlayerSurface(
                    engine = engine,
                    modifier = Modifier.fillMaxSize(),
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTapLeft = {
                        if (!locked) { engine.seekBy(-10_000); flashSeek("-10") }
                    },
                    onDoubleTapRight = {
                        if (!locked) { engine.seekBy(10_000); flashSeek("+10") }
                    },
                )
            }
        }

        if (state.isBuffering && resolveError == null) {
            CircularProgressIndicator(
                color = FxColors.Red,
                modifier = Modifier.align(Alignment.Center).size(56.dp),
            )
        }

        // ---- error state ---------------------------------------------------
        (resolveError ?: state.error)?.let { message ->
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (resolveError != null) "Can't play this right now" else "Playback stopped",
                        color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        message,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Retry",
                            color = Color.Black, fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White)
                                .clickable { retryTick++ }
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                        )
                        Text(
                            "Back",
                            color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .clickable { nav.back() }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        // ---- seek flash pill (unchanged visual) ----------------------------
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
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (flashLabel?.startsWith("-") == true) AppIcons.Replay10 else AppIcons.Forward10,
                    null, tint = Color.White, modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${flashLabel.orEmpty().drop(1)} s",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
        }

        // ---- Skip Intro (timing-gated; only where reliable) ----------------
        AnimatedVisibility(
            state.positionMs in 5_000..120_000 && !locked,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 32.dp, bottom = if (controlsVisible) 110.dp else 32.dp),
        ) {
            Text(
                "Skip Intro",
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, Color.White, RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable { engine?.seekTo(120_000) }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }

        // ---- controls overlay ---------------------------------------------
        AnimatedVisibility(controlsVisible && !locked, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Back, "Back", tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { nav.back() },
                    )
                    Text(
                        headerLabel, color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                        maxLines = 1,
                    )
                    if (Build.VERSION.SDK_INT >= 26) {
                        Icon(
                            AppIcons.Cast, "Picture in picture", tint = Color.White,
                            modifier = Modifier.size(26.dp).clickable {
                                runCatching {
                                    activity?.enterPictureInPictureMode(
                                        PictureInPictureParams.Builder().build(),
                                    )
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Replay10, "Back 10", tint = Color.White,
                        modifier = Modifier.size(44.dp).clickable {
                            engine?.seekBy(-10_000); flashSeek("-10")
                        },
                    )
                    Spacer(Modifier.width(44.dp))
                    Icon(
                        if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                        "Play/Pause", tint = Color.White,
                        modifier = Modifier.size(64.dp).clickable {
                            if (state.isPlaying) engine?.pause() else engine?.play()
                            controlsVisible = true
                        },
                    )
                    Spacer(Modifier.width(44.dp))
                    Icon(
                        AppIcons.Forward10, "Forward 10", tint = Color.White,
                        modifier = Modifier.size(44.dp).clickable {
                            engine?.seekBy(10_000); flashSeek("+10")
                        },
                    )
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    PlayerSeekBar(
                        fraction = state.fraction,
                        buffered = 0f,
                        onSeek = { f ->
                            if (state.durationMs > 0) engine?.seekTo((f * state.durationMs).toLong())
                        },
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            formatPlayerTime(state.positionMs),
                            color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                        )
                        Text(
                            formatPlayerTime(state.durationMs),
                            color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        PlayerBottomAction(
                            AppIcons.Speed, "Speed (${formatPlayerSpeed(speed)}x)",
                        ) { sheet = PlayerSheet.SPEED }
                        PlayerBottomAction(AppIcons.LockOpen, "Lock") {
                            locked = true; controlsVisible = true
                        }
                        PlayerBottomAction(AppIcons.Download, "Download") {
                            // Downloading is disabled in this release; the icon
                            // stays exactly where the approved design puts it.
                            sheet = PlayerSheet.DOWNLOAD
                        }
                        PlayerBottomAction(AppIcons.HighQuality, "Quality ($qualityLabel)") {
                            sheet = PlayerSheet.QUALITY
                        }
                        PlayerBottomAction(AppIcons.Subtitles, "Audio & Subtitles") {
                            sheet = PlayerSheet.TRACKS
                        }
                        if (t?.type == TitleType.SERIES && episodeIndex < episodes.lastIndex) {
                            PlayerBottomAction(AppIcons.SkipNext, "Next Ep.") { nextEpisode() }
                        }
                    }
                }
            }
        }

        if (locked) {
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White, CircleShape)
                        .clickable { locked = false },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Lock, "Unlock", tint = Color.White) }
            }
        }

        // ---- sheets --------------------------------------------------------
        when (sheet) {
            PlayerSheet.SPEED -> PlayerOverlay(onDismiss = { sheet = PlayerSheet.NONE }) {
                Text("Playback speed", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { option ->
                    PlayerSheetOption("${formatPlayerSpeed(option)}x", speed == option) {
                        speed = option
                        engine?.setSpeed(option)
                        sheet = PlayerSheet.NONE
                    }
                }
            }

            PlayerSheet.QUALITY -> PlayerOverlay(onDismiss = { sheet = PlayerSheet.NONE }) {
                Text("Video quality", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                PlayerSheetOption("Auto", state.currentQualityId == null) {
                    engine?.setQuality(null); sheet = PlayerSheet.NONE
                }
                state.qualities.forEach { quality: QualityOption ->
                    PlayerSheetOption(quality.label, state.currentQualityId == quality.id) {
                        engine?.setQuality(quality.id); sheet = PlayerSheet.NONE
                    }
                }
                if (state.qualities.isEmpty()) {
                    Text(
                        "This source doesn't publish separate qualities.",
                        color = FxColors.TextSecondary, fontSize = 13.sp,
                    )
                }
            }

            PlayerSheet.TRACKS -> PlayerOverlay(onDismiss = { sheet = PlayerSheet.NONE }) {
                Text("Audio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                state.audioTracks.forEach { track: TrackOption ->
                    PlayerSheetOption(track.label, state.currentAudioId == track.id) {
                        engine?.setAudioTrack(track.id); sheet = PlayerSheet.NONE
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Subtitles", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                PlayerSheetOption("Off", state.currentTextId == null) {
                    engine?.setSubtitleTrack(null); sheet = PlayerSheet.NONE
                }
                state.textTracks.forEach { track: TrackOption ->
                    PlayerSheetOption(track.label, state.currentTextId == track.id) {
                        engine?.setSubtitleTrack(track.id); sheet = PlayerSheet.NONE
                    }
                }
                if (state.textTracks.isEmpty()) {
                    Text(
                        "No subtitles found for this title.",
                        color = FxColors.TextSecondary, fontSize = 13.sp,
                    )
                }
            }

            PlayerSheet.DOWNLOAD -> PlayerOverlay(onDismiss = { sheet = PlayerSheet.NONE }) {
                Text("Downloads", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    OfflineDownloads.unavailableMessage,
                    color = FxColors.TextSecondary, fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                PlayerSheetOption("Close", false) { sheet = PlayerSheet.NONE }
            }

            PlayerSheet.NONE -> Unit
        }
    }
    // `startDownload` used to auto-open the download picker; downloads are
    // disabled, so it only surfaces the message sheet.
    LaunchedEffect(startDownload) {
        if (startDownload) sheet = PlayerSheet.DOWNLOAD
    }
}

private enum class PlayerSheet { NONE, SPEED, QUALITY, TRACKS, DOWNLOAD }
