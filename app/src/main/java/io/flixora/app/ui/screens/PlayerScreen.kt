package io.flixora.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import io.flixora.app.data.AppState
import io.flixora.app.data.Catalogue
import io.flixora.app.data.Episode
import io.flixora.app.data.OfflineDownloads
import io.flixora.app.data.Title
import io.flixora.app.data.TitleType
import io.flixora.app.playback.EmbeddedPlayerEngine
import io.flixora.app.playback.EmbeddedPlayerComposable
import io.flixora.app.playback.PlaybackEngine
import io.flixora.app.playback.PlaybackResolver
import io.flixora.app.playback.PlaybackState
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.AppIcons
import io.flixora.app.ui.components.PlayerQualityChip
import io.flixora.app.ui.theme.FxColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/*
 * The approved player overlay, preserved.
 *
 * This file is the original layout and interaction model from the foundation
 * app — gesture layer, transient controls, speed/quality/track/download
 * sheets, screen lock, skip-intro pill, seek flash, next-episode, quiet
 * four-second control fade — with exactly one substitution: the WebView
 * `evaluateJavascript` calls became `PlaybackEngine` calls. Every visual
 * constant, string and animation here is the original design's, not a
 * redesign.
 *
 * Where the old player read a signal the new engine does not expose (a
 * provider sniffing the stream, an "ott" cookie, a jwplayer quality list),
 * the value is supplied from the engine's own state rather than invented,
 * and the sheet shows the honest message instead of a fake list.
 */

/** One selectable track, shaped exactly as the approved sheets already expect. */
private data class TrackInfo(val index: Int, val name: String, val language: String)

private enum class PlayerSheet { NONE, SPEED, QUALITY, TRACKS, DOWNLOAD }

/** Quality, in the shape the approved quality sheet reads. */
private data class QualityInfo(val index: Int, val width: Int, val height: Int, val label: String)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(id: String, episodeId: String?, startDownload: Boolean = false, nav: Nav) {
    val context = LocalContext.current
    val activity = context as Activity

    var title by remember(id) { mutableStateOf(Catalogue.byId(id)) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var episodeIndex by remember { mutableIntStateOf(0) }
    var playId by remember { mutableStateOf<String?>(episodeId) }
    var ready by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(true) }
    var resolveError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var seekFlash by remember { mutableStateOf<String?>(null) }
    var seekFlashVisible by remember { mutableStateOf(false) }
    var seekFlashTick by remember { mutableIntStateOf(0) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var resumedFor by remember { mutableStateOf<String?>(null) }
    var lastSaveAt by remember { mutableLongStateOf(0L) }
    var lastSavedPlay by remember { mutableStateOf<String?>(null) }
    var completedCleared by remember { mutableStateOf(false) }
    var downloadOpened by remember { mutableStateOf(false) }
    var downloadAudio by remember { mutableIntStateOf(-1) }
    var downloadText by remember { mutableIntStateOf(-1) }
    var downloadHeight by remember { mutableIntStateOf(720) }
    var downloadBusy by remember { mutableStateOf(false) }
    var qualities by remember { mutableStateOf<List<QualityInfo>>(emptyList()) }
    var curQuality by remember { mutableIntStateOf(-1) }

    var audioTracks by remember { mutableStateOf<List<TrackInfo>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackInfo>>(emptyList()) }
    var curAudio by remember { mutableIntStateOf(-1) }
    var curText by remember { mutableIntStateOf(-1) }

    // The engine this player drives: native ExoPlayer or a hardened WebView,
    // decided by PlaybackResolver. Null until a source is resolved.
    var engine by remember { mutableStateOf<PlaybackEngine?>(null) }
    var streamUrl by remember { mutableStateOf<String?>(null) }

    // Multi-source failover (Streambert-style): every authorised provider is a
    // candidate; "Retry"/"Try another source" walks the list.
    var candidates by remember { mutableStateOf<List<PlaybackResolver.Candidate>>(emptyList()) }
    var candidateIndex by remember { mutableIntStateOf(0) }
    var providerLabel by remember { mutableStateOf("") }

    fun flashSeek(label: String) {
        seekFlash = label
        seekFlashVisible = true
        seekFlashTick++
    }

    fun visibleTextTracks(): List<TrackInfo> = textTracks.filterNot {
        it.name.equals("off", true) || it.name.equals("none", true) || it.name.equals("disabled", true)
    }

    fun openDownloadSheet() {
        val ai = audioTracks.indexOfFirst { it.index == curAudio }
        downloadAudio = when {
            ai >= 0 -> ai
            audioTracks.isNotEmpty() -> 0
            else -> -1
        }
        downloadText = visibleTextTracks().indexOfFirst { it.index == curText }
        sheet = PlayerSheet.DOWNLOAD
    }

    // The pill is a confirmation, not a HUD: hold it 700ms, restart the hold on a
    // repeat press, then fade out. Without this the last label stayed on screen
    // for the rest of playback.
    LaunchedEffect(seekFlashTick) {
        if (seekFlashTick > 0) {
            delay(700)
            seekFlashVisible = false
        }
    }

    fun currentUnit(): String = playId ?: ""

    fun saveProgress() {
        val pid = playId ?: return
        if (duration <= 5_000L || position <= 0L) return
        val fraction = (position.toFloat() / duration).coerceIn(0f, 1f)
        if (fraction >= 0.95f) AppState.clearProgress(id)
        else if (fraction > 0f) AppState.setProgress(id, pid, fraction.coerceAtLeast(0.001f))
    }

    // Save on exit as well as on the 5 s poll: leaving within the first poll used
    // to lose the mark entirely, which is why Continue Watching stayed empty.
    DisposableEffect(id) {
        onDispose { saveProgress() }
    }

    // Controls are a transient overlay. Leaving them up made the seek and replay
    // buttons look like permanent watermarks on the video.
    LaunchedEffect(controlsVisible, isPlaying, locked, sheet) {
        if (controlsVisible && isPlaying && !locked && sheet == PlayerSheet.NONE) {
            delay(4_000)
            controlsVisible = false
        }
    }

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

    // Engine lifecycle: released when this screen goes away or the unit changes.
    DisposableEffect(Unit) {
        onDispose {
            engine?.release()
            engine = null
        }
    }

    LaunchedEffect(id, retryTick) {
        resolving = true
        ready = false
        resolveError = null
        try {
            val t = Catalogue.detailTitle(id)
            title = t
            if (t == null) throw IllegalStateException("Title unavailable")
            if (t.type == TitleType.SERIES) {
                val targetSeason = t.seasons.firstOrNull { s -> s.episodes.any { it.id == episodeId } }
                    ?: t.seasons.firstOrNull { it.number == t.defaultSeason }
                    ?: t.seasons.firstOrNull()
                if (targetSeason != null) {
                    val eps = t.seasons.firstOrNull { it.id == targetSeason.id }?.episodes
                        ?: Catalogue.seasonEpisodes(t.id, targetSeason.id)
                    episodes = eps
                    val idx = eps.indexOfFirst { it.id == episodeId }
                    episodeIndex = if (idx >= 0) idx else 0
                }
            }
            val initial = episodeId
                ?: AppState.resumeUnit(id)
                ?: if (t.type == TitleType.MOVIE) t.id else episodes.firstOrNull()?.id
            if (initial.isNullOrBlank()) throw IllegalStateException("No playable episode found")
            playId = initial
            if (t.type == TitleType.SERIES) {
                episodeIndex = episodes.indexOfFirst { it.id == initial }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            resolveError = "Couldn't load this title. Tap Retry."
            resolving = false
        }
    }

    /**
     * Single place the engine's state becomes overlay state. Replaces the JSON
     * bridge the WebView used to post: same fields, same meanings.
     */
    fun applyEngineState(s: PlaybackState) {
            position = s.positionMs
            duration = s.durationMs
            isPlaying = s.isPlaying
            buffering = s.isBuffering
            speed = s.speed

            val newA = s.audioTracks.mapIndexed { i, t -> TrackInfo(i, t.label, t.language.orEmpty()) }
            if (newA != audioTracks) { audioTracks = newA; curAudio = s.audioTracks.indexOfFirst { it.id == s.currentAudioId } }

            val newT = s.textTracks.mapIndexed { i, t -> TrackInfo(i, t.label, t.language.orEmpty()) }
            if (newT != textTracks) { textTracks = newT; curText = s.textTracks.indexOfFirst { it.id == s.currentTextId } }

            val newQ = s.qualities.mapIndexed { i, q -> QualityInfo(i, 0, q.height, q.label) }
            if (newQ != qualities) { qualities = newQ; curQuality = s.qualities.indexOfFirst { it.id == s.currentQualityId } }

            s.error?.let { playerError = it }

            if (!ready && duration > 0) {
                ready = true
                resolving = false
                val pid = playId
                val saved = AppState.resumeFraction(id, pid)
                if (pid != null && resumedFor == null && saved != null && duration > 0) {
                    engine?.seekTo((saved * duration).toLong())
                    resumedFor = pid
                }
            }

            // Persist a resume mark at most every 5 s (and on completion).
            val pid = playId
            if (pid != null && duration > 5_000L && position > 0L) {
                val fraction = (position.toFloat() / duration).coerceIn(0f, 1f)
                if (fraction >= 0.95f) {
                    if (!completedCleared) {
                        AppState.clearProgress(id)
                        completedCleared = true
                        lastSavedPlay = pid
                    }
                } else if (fraction > 0f &&
                    (pid != lastSavedPlay || System.currentTimeMillis() - lastSaveAt >= 5_000L)
                ) {
                    AppState.setProgress(id, pid, fraction.coerceAtLeast(0.001f))
                    lastSaveAt = System.currentTimeMillis()
                    lastSavedPlay = pid
                    completedCleared = false
                }
            }
    }

    /** Loads one candidate: builds its engine, wires state and subtitles. */
    fun loadCandidate(index: Int, subs: List<io.flixora.app.domain.model.SubtitleTrack>) {
        val c = candidates.getOrNull(index) ?: return
        engine?.release()
        providerLabel = c.providerLabel
        streamUrl = c.url
        val e = if (c.mode == io.flixora.app.domain.model.PlaybackMode.EMBEDDED_WEB) {
            EmbeddedPlayerEngine(allowedHosts = c.hosts, onState = { s -> applyEngineState(s) })
        } else {
            io.flixora.app.playback.NativePlayerEngine(context) { s -> applyEngineState(s) }
        }
        engine = e
        e.attach { s -> applyEngineState(s) }
        e.addExternalSubtitles(subs)
        e.load(c.toTarget())
    }

    // Resolve candidates for the current unit, then load the first one.
    LaunchedEffect(playId, retryTick) {
        val unit = playId ?: return@LaunchedEffect
        if (ready) return@LaunchedEffect
        resolving = true
        resolveError = null
        playerError = null
        val resolution = PlaybackResolver.resolve(context, id, unit)
        candidates = resolution.candidates
        if (resolution.isEmpty) {
            resolving = false
            resolveError = if (resolution.rejected.isEmpty()) {
                "No authorised source is configured for this title yet."
            } else {
                "No authorised source can play this title. Tried: " +
                    resolution.rejected.joinToString(", ") { it.replace('_', ' ') }
            }
            return@LaunchedEffect
        }
        loadCandidate(candidateIndex.coerceIn(0, resolution.candidates.lastIndex), resolution.subtitles)

        // Position/duration refresh for the overlay, exactly like the original
        // 5 s tick — the overlay owns its state, not the engine.
        while (true) {
            delay(250)
            (engine as? io.flixora.app.playback.NativePlayerEngine)?.tick()
        }
    }

    val t = title
    val current = episodes.getOrNull(episodeIndex)
    val seasonNumber = t?.seasons?.firstOrNull { s -> s.episodes.any { it.id == current?.id } }?.number
    val qualityLabel = qualities.firstOrNull { it.index == curQuality }?.let {
        when {
            it.height > 0 -> "${it.height}p"
            it.label.isNotBlank() -> it.label
            else -> "Auto"
        }
    } ?: "Auto"
    val headerLabel = when {
        t == null -> ""
        t.type == TitleType.SERIES && current != null ->
            "${t.name}  S${seasonNumber ?: 1}:E${current.number} \"${current.title}\""
        else -> t.name
    }

    /**
     * Downloads are disabled in this release. The approved sheet, chips and
     * button stay exactly as designed; tapping Start explains the state
     * instead of pretending to queue anything.
     */
    @Suppress("UNUSED_PARAMETER")
    fun startDownloadNow(audioIdx: Int, textIdx: Int, height: Int, auto: Boolean = false) {
        sheet = PlayerSheet.NONE
        Toast.makeText(context, OfflineDownloads.unavailableMessage, Toast.LENGTH_LONG).show()
        if (auto) nav.back()
    }

    LaunchedEffect(startDownload, streamUrl, ready) {
        if (startDownload && !downloadOpened && streamUrl != null && ready) {
            downloadOpened = true
            startDownloadNow(-1, -1, 720, auto = true)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The video surface: ExoPlayer or the hardened embed WebView, decided by
        // the resolver. Identical slot to the original site WebView.
        val active = engine
        if (active != null && resolveError == null) {
            key(playId) {
                if (active is EmbeddedPlayerEngine) {
                    // Provider-owned player: the WebView is the surface and the
                    // provider's own controls stay usable.
                    EmbeddedPlayerComposable(
                        engine = active,
                        modifier = Modifier.fillMaxSize().alpha(if (ready) 1f else 0f),
                    )
                } else PlayerSurface(
                    engine = active,
                    modifier = Modifier.fillMaxSize().alpha(if (ready) 1f else 0f),
                    onTap = { controlsVisible = !controlsVisible },
                    onDoubleTapLeft = {
                        if (!locked) { active.seekBy(-10_000); flashSeek("-10") }
                    },
                    onDoubleTapRight = {
                        if (!locked) { active.seekBy(10_000); flashSeek("+10") }
                    },
                )
            }
        }

        // gesture layer (kept for layouts where the surface does not take taps)
        Row(Modifier.fillMaxSize()) {
            listOf(-1, 1).forEach { dir ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().pointerInput(locked) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = {
                                if (!locked) {
                                    if (dir < 0) { engine?.seekBy(-10_000); flashSeek("-10") }
                                    else { engine?.seekBy(10_000); flashSeek("+10") }
                                }
                            },
                        )
                    },
                )
            }
        }

        if (buffering || resolving || !ready) {
            CircularProgressIndicator(
                color = FxColors.Red,
                modifier = Modifier.align(Alignment.Center).size(56.dp),
            )
        }

        (resolveError ?: playerError)?.let { message ->
            Box(
                Modifier.fillMaxSize().zIndex(10f).background(Color.Black.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (resolveError != null) "Can't play this right now" else "Playback stopped",
                        color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(message, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp))
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Retry",
                            color = Color.Black, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White).clickable {
                                resolveError = null; playerError = null; buffering = true; ready = false; resolving = true; resumedFor = null
                                retryTick++
                            }.padding(horizontal = 22.dp, vertical = 10.dp),
                        )
                        if (candidateIndex < candidates.lastIndex) {
                            Text("Try another source", color = Color.White, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.16f)).clickable {
                                    playerError = null
                                    resolveError = null
                                    ready = false
                                    resolving = true
                                    buffering = true
                                    resumedFor = null
                                    position = 0L
                                    duration = 0L
                                    candidateIndex++
                                    retryTick++
                                }.padding(horizontal = 18.dp, vertical = 10.dp))
                        }
                        Text("Back", color = Color.White, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.16f)).clickable { nav.back() }.padding(horizontal = 18.dp, vertical = 10.dp))
                    }
                }
            }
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

        AnimatedVisibility(position in 5_000..120_000 && !locked, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = if (controlsVisible) 110.dp else 32.dp)) {
            Text("Skip Intro", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, Color.White, RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.4f)).clickable {
                    engine?.seekTo(120_000)
                }.padding(horizontal = 18.dp, vertical = 10.dp))
        }

        // When the provider's own player owns the controls (nested frames, no
        // drivable <video>), the approved overlay is hidden rather than shown as
        // a fake control surface. The provider page keeps its own chrome.
        val providerOwnsControls = candidates.getOrNull(candidateIndex)?.providerOwnsControls == true
            && candidates.getOrNull(candidateIndex)?.mode == io.flixora.app.domain.model.PlaybackMode.EMBEDDED_WEB

        AnimatedVisibility(controlsVisible && !locked && !providerOwnsControls, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Back, "Back", tint = Color.White, modifier = Modifier.size(30.dp).clickable { nav.back() })
                    Text(headerLabel, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 16.dp), maxLines = 1)
                    Icon(AppIcons.Cast, "Cast", tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Replay10, "Back 10", tint = Color.White, modifier = Modifier.size(44.dp).clickable {
                        engine?.seekBy(-10_000); flashSeek("-10")
                    })
                    Spacer(Modifier.width(44.dp))
                    Icon(if (isPlaying) AppIcons.Pause else AppIcons.Play, "Play/Pause", tint = Color.White, modifier = Modifier.size(64.dp).clickable {
                        if (isPlaying) engine?.pause() else engine?.play()
                        controlsVisible = true
                    })
                    Spacer(Modifier.width(44.dp))
                    Icon(AppIcons.Forward10, "Forward 10", tint = Color.White, modifier = Modifier.size(44.dp).clickable {
                        engine?.seekBy(10_000); flashSeek("+10")
                    })
                }
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SeekBar(fraction = if (duration > 0) position.toFloat() / duration else 0f, buffered = 0f, onSeek = { v ->
                            position = (v * duration).toLong()
                            engine?.seekTo(position)
                            controlsVisible = true
                        }, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(fmt((duration - position).coerceAtLeast(0)), color = Color.White, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BottomAction(AppIcons.Speed, "Speed (${trim(speed)}x)") { sheet = PlayerSheet.SPEED }
                        BottomAction(AppIcons.LockOpen, "Lock") { locked = true; controlsVisible = true }
                        if (t?.type == TitleType.SERIES) BottomAction(AppIcons.Episodes, "Episodes") { nav.back() }
                        BottomAction(AppIcons.Download, "Download") { openDownloadSheet() }
                        BottomAction(AppIcons.HighQuality, "Quality ($qualityLabel)") { sheet = PlayerSheet.QUALITY }
                        BottomAction(AppIcons.Subtitles, "Audio & Subtitles") { sheet = PlayerSheet.TRACKS }
                        if (candidates.size > 1) {
                            BottomAction(AppIcons.Refresh, "Source (${providerLabel})") {
                                playerError = null
                                resolveError = null
                                ready = false
                                resolving = true
                                buffering = true
                                resumedFor = null
                                position = 0L
                                duration = 0L
                                candidateIndex = (candidateIndex + 1) % candidates.size
                                retryTick++
                            }
                        }
                        if (t?.type == TitleType.SERIES && episodeIndex >= 0 && episodeIndex < episodes.lastIndex) {
                            BottomAction(AppIcons.SkipNext, "Next Ep.") {
                                episodes.getOrNull(episodeIndex + 1)?.let { ep ->
                                    saveProgress()
                                    AppState.beginPlayback(id, ep.id)
                                    episodeIndex++
                                    playId = ep.id
                                    ready = false
                                    resolving = true
                                    resumedFor = null
                                    position = 0L
                                    duration = 0L
                                    isPlaying = false
                                    buffering = true
                                    speed = 1f
                                    audioTracks = emptyList()
                                    textTracks = emptyList()
                                    curAudio = -1
                                    curText = -1
                                    completedCleared = false
                                    lastSavedPlay = null
                                    lastSaveAt = 0L
                                    streamUrl = null
                                    qualities = emptyList()
                                    curQuality = -1
                                }
                            }
                        }
                    }
                }
            }
        }

        if (locked) {
            AnimatedVisibility(controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                Column(Modifier.padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, Color.White, CircleShape).clickable { locked = false }, contentAlignment = Alignment.Center) { Icon(AppIcons.Lock, "Unlock", tint = Color.White) }
                    Text("Screen Locked", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("Tap to unlock", color = FxColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        if (sheet == PlayerSheet.SPEED) {
            Overlay({ sheet = PlayerSheet.NONE }) {
                Text("Playback Speed", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f).forEach { s ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                            speed = s
                            engine?.setSpeed(s)
                            sheet = PlayerSheet.NONE
                        }) {
                            Box(Modifier.size(if (s == speed) 22.dp else 14.dp).clip(CircleShape).background(if (s == speed) Color.White else Color(0xFF808080)))
                            Text("${trim(s)}x" + if (s == 1f) " (Normal)" else "", color = Color.White, fontSize = 14.sp, fontWeight = if (s == speed) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                }
            }
        }

        if (sheet == PlayerSheet.QUALITY) {
            Overlay({ sheet = PlayerSheet.NONE }) {
                Text("Video Quality", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                SheetOption("Auto", curQuality < 0) {
                    engine?.setQuality(null)
                    curQuality = -1
                    sheet = PlayerSheet.NONE
                }
                qualities.filterNot { it.label.equals("Auto", true) }
                    .sortedByDescending { it.height }
                    .forEach { q ->
                    val label = when {
                        q.height > 0 -> "${q.height}p"
                        q.label.isNotBlank() -> q.label
                        else -> "Auto"
                    }
                    SheetOption(label, curQuality == q.index) {
                        engine?.setQuality(q.label)
                        curQuality = q.index
                        sheet = PlayerSheet.NONE
                    }
                }
                if (qualities.isEmpty()) {
                    Text(
                        "This source only offers one quality; the player is choosing it for you.",
                        color = FxColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }
        }

        if (sheet == PlayerSheet.TRACKS) {
            Overlay({ sheet = PlayerSheet.NONE }) {
                val subtitleOptions = visibleTextTracks()
                val siteSelectedSubtitle = textTracks.firstOrNull { it.index == curText }?.name?.lowercase()
                val subtitlesOff = curText < 0 || siteSelectedSubtitle in setOf("off", "none", "disabled")
                Text("Audio & Subtitles", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).heightIn(max = 170.dp).verticalScroll(rememberScrollState())) {
                        Text("Audio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        if (audioTracks.isEmpty()) Text("Default", color = FxColors.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
                        audioTracks.forEach { opt ->
                            SheetOption(opt.name, opt.index == curAudio) {
                                engine?.setAudioTrack(opt.index.toString())
                                curAudio = opt.index
                            }
                        }
                    }
                    Column(Modifier.weight(1f).heightIn(max = 170.dp).verticalScroll(rememberScrollState())) {
                        Text("Subtitles", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        SheetOption("Off", subtitlesOff) {
                            engine?.setSubtitleTrack(null)
                            curText = -1
                        }
                        subtitleOptions.forEach { opt ->
                            SheetOption(opt.name, !subtitlesOff && opt.index == curText) {
                                engine?.setSubtitleTrack(opt.index.toString())
                                curText = opt.index
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White)
                        .clickable { sheet = PlayerSheet.NONE }
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Done", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }

        if (sheet == PlayerSheet.DOWNLOAD) {
            Overlay({ if (!downloadBusy) sheet = PlayerSheet.NONE }) {
                val subtitleOptions = visibleTextTracks()
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                Text(
                    "Download quality", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    listOf(360, 480, 720, 1080).forEach { h ->
                        PlayerQualityChip("${h}p", downloadHeight == h) { downloadHeight = h }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                        Text("Audio", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        if (audioTracks.isEmpty()) {
                            Text("Default", color = FxColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                        }
                        audioTracks.forEachIndexed { i, opt ->
                            SheetOption(opt.name, downloadAudio == i) { downloadAudio = i }
                        }
                    }
                    Column(Modifier.weight(1f).heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                        Text("Subtitles", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        SheetOption("Off", downloadText < 0) { downloadText = -1 }
                        subtitleOptions.forEachIndexed { i, opt ->
                            SheetOption(
                                opt.name,
                                downloadText == i,
                            ) { downloadText = i }
                        }
                    }
                }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    if (downloadBusy) "Preparing…" else "Start download",
                    color = if (downloadBusy) Color.Black.copy(alpha = 0.5f) else Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable(enabled = !downloadBusy) { startDownloadNow(downloadAudio, downloadText, downloadHeight) }
                        .padding(horizontal = 34.dp, vertical = 10.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Widgets below are the approved originals, unchanged.
// ---------------------------------------------------------------------------

private fun fmt(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun trim(f: Float) = if (f % 1f == 0f) f.toInt().toString() else f.toString()

@Composable
private fun Overlay(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(0.8f)
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF141414))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        Icon(
            AppIcons.Close, "Close", tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).size(30.dp).clickable(onClick = onDismiss),
        )
    }
}

@Composable
private fun SheetOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(26.dp)) { if (selected) Icon(AppIcons.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
        Text(
            label,
            color = if (selected) Color.White else FxColors.TextSecondary,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun BottomAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun SeekBar(fraction: Float, buffered: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: fraction).coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(
        modifier.height(32.dp).pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) }, onDragEnd = { dragging?.let(onSeek); dragging = null }, onDragCancel = { dragging = null }) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) } },
    ) {
        val y = size.height / 2
        val h = 3.dp.toPx()
        drawRoundRect(Color(0x55FFFFFF), androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(h))
        drawRoundRect(Color(0x99FFFFFF), androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width * buffered.coerceIn(0f, 1f), h), androidx.compose.ui.geometry.CornerRadius(h))
        drawRoundRect(FxColors.Red, androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width * shown, h), androidx.compose.ui.geometry.CornerRadius(h))
        drawCircle(FxColors.Red, (if (dragging != null) 10.dp else 7.dp).toPx(), androidx.compose.ui.geometry.Offset(size.width * shown, y))
    }
}
