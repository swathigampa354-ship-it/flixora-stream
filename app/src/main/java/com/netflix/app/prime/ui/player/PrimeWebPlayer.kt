package com.netflix.app.prime.ui.player

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Kind
import com.netflix.app.prime.data.PrimeRepo
import com.netflix.app.prime.ui.components.findActivity
import com.netflix.app.prime.ui.components.formatTime
import com.netflix.app.prime.ui.theme.SB
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Prime playback, exactly the website's player.
 *
 * The site's own page mints a signature (`POST /pv/play.php`) and embeds
 * net52's `/pv/player.php`. The app requests the same URL with the WebView's
 * session, loads it hidden behind this overlay, and drives the page's own
 * `<video>` element: play, pause, seek, speed, audio and subtitles. Nothing is
 * re-resolved into a separate player, so the whole catalogue plays the way it
 * does in the browser.
 */
private class Track(val index: Int, val name: String, val lang: String)

private class QualityLevel(val index: Int, val height: Int, val label: String)

private class VideoState {
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    var ready by mutableStateOf(false)
    var rate by mutableFloatStateOf(1f)
    var audio by mutableStateOf<List<Track>>(emptyList())
    var text by mutableStateOf<List<Track>>(emptyList())
    var curAudio by mutableIntStateOf(-1)
    var curText by mutableIntStateOf(-1)
    var quality by mutableStateOf<List<QualityLevel>>(emptyList())
    var curQuality by mutableIntStateOf(-1)
}

private class Bridge(private val handler: Handler, private val sink: (String) -> Unit) {
    @android.webkit.JavascriptInterface
    fun onState(json: String) { handler.post { sink(json) } }
}

private const val HIDE_SITE_UI = """
(function(){
  try{
    var st=document.createElement('style');
    st.textContent='video{width:100%!important;height:100%!important;object-fit:contain!important;background:#000;} .jw-controls,.jw-logo,.jw-title,.jw-display,.jw-watermark,.jw-overlays,.jw-ad,.jw-preview,.jw-pip-container{display:none!important;visibility:hidden!important;}';
    (document.head||document.documentElement).appendChild(st);
  }catch(e){}
})()
"""

/**
 * Polls the page's real video element and hands the state to Kotlin. The site
 * launches playback from a user gesture in the page; the first tick nudges it
 * if autoplay was blocked.
 */
private const val POLL = """
(function(){
  if(window.__primePoll) return;
  window.__primePoll=true;
  function tracks(){
    var a=[],t=[];
    try{ var jw=window.jwplayer && window.jwplayer(); if(jw && jw.getAudioTracks){ var at=jw.getAudioTracks(); for(var i=0;i<at.length;i++){ a.push({i:i,name:(at[i].name||at[i].label||at[i].language||('Audio '+(i+1))),lang:(at[i].language||'')}); } } }catch(e){}
    try{ var jw=window.jwplayer && window.jwplayer(); if(jw && jw.getCaptionsList){ var tt=jw.getCaptionsList(); for(var i=0;i<tt.length;i++){ t.push({i:i,name:(tt[i].label||tt[i].language||('Subtitles '+(i+1))),lang:(tt[i].language||'')}); } } }catch(e){}
    if(!t.length){ var v=document.querySelector('video'); if(v && v.textTracks){ for(var i=0;i<v.textTracks.length;i++){ t.push({i:i,name:(v.textTracks[i].label||v.textTracks[i].language||('Subtitles '+(i+1))),lang:(v.textTracks[i].language||'')}); } } }
    return {a:a,t:t};
  }
  setInterval(function(){
    try{
      var v=document.querySelector('video');
      var tk=tracks();
      var s={pos:v?Math.round(v.currentTime*1000):0,dur:v?Math.round((v.duration||0)*1000):0,paused:v?v.paused:true,audio:tk.a,text:tk.t,curAudio:-1,curText:-1,quality:[],curQuality:-1};
      try{
        var jw=window.jwplayer && window.jwplayer();
        if(jw && typeof jw.getCurrentAudioTrack==='function') s.curAudio=jw.getCurrentAudioTrack();
        if(jw && typeof jw.getCurrentCaptions==='function') s.curText=jw.getCurrentCaptions();
      }catch(e){}
      try{
        var jq=window.jwplayer && window.jwplayer();
        if(jq && typeof jq.getQualityLevels==='function'){
          var ql=jq.getQualityLevels()||[];
          for(var qi=0;qi<ql.length;qi++){ var qq=ql[qi]||{}; s.quality.push({i:(qq.index!==undefined?qq.index:qi),h:(qq.height||0),label:(qq.label||'')}); }
        }
        if(jq && typeof jq.getCurrentQuality==='function') s.curQuality=jq.getCurrentQuality();
      }catch(e){}
      PrimeBridge.onState(JSON.stringify(s));
    }catch(e){}
  },500);
  setTimeout(function(){ var v=document.querySelector('video'); if(v){ try{v.muted=false;v.volume=1;v.play();}catch(e){} } },700);
})()
"""

private fun videoJs(body: String) = "var v=document.querySelector('video');if(v){$body}"

@Composable
fun PrimeWebPlayer(titleId: String, startSeason: Int, startEpisode: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() as ComponentActivity }
    var title by remember(titleId) { mutableStateOf(PrimeRepo.byId(titleId) ?: PrimeRepo.titleOrStub(titleId)) }
    var loaded by remember(titleId) { mutableStateOf(false) }

    var season by remember { mutableIntStateOf(startSeason) }
    var episode by remember { mutableIntStateOf(startEpisode) }

    // A rail card carries only an id, so the player resolves the full record
    // first: series need the episode id, not the series id, to open on net52.
    LaunchedEffect(titleId) {
        PrimeRepo.details(titleId)?.let { full ->
            title = full
            if (full.kind == Kind.Series && full.seasons.isNotEmpty()) {
                if (full.seasons.none { it.number == season }) season = full.seasons.last().number
                val eps = full.seasons.firstOrNull { it.number == season }?.episodes.orEmpty()
                if (eps.none { it.number == episode }) episode = eps.firstOrNull()?.number ?: 1
            }
        }
        loaded = true
    }

    val episodeObj = if (title.kind == Kind.Series && season > 0) {
        title.seasons.firstOrNull { it.number == season }?.episodes?.firstOrNull { it.number == episode }
    } else null
    val hasNext = title.kind == Kind.Series && title.seasons
        .firstOrNull { it.number == season }?.episodes?.any { it.number > episode } == true
    val playId = remember(title, season, episode) { PrimeRepo.playId(title, season, episode) }

    val state = remember { VideoState() }
    var webView by remember { mutableStateOf<WebView?>(null) }
    // Position saved when this title was last opened; only honoured for the
    // same episode, and only once the page has a duration.
    val savedProgress = remember(titleId) { AppState.progressFor(titleId) }
    var resumed by remember(playId) { mutableStateOf(false) }
    var pageUrl by remember(playId) { mutableStateOf<String?>(null) }
    var failure by remember(playId) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(PlayerSheet.None) }
    var tracksPage by remember { mutableStateOf(TracksPage.Main) }
    var controls by remember { mutableStateOf(true) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var poke by remember { mutableIntStateOf(0) }

    LaunchedEffect(playId, retry, loaded) {
        if (!loaded) return@LaunchedEffect
        pageUrl = null
        failure = null
        state.position = 0L
        state.duration = 0L
        state.playing = false
        state.ready = false
        // The activity recreates when the player forces landscape; that cancels
        // this effect. Let the cancellation through so the new composition mints
        // again instead of painting a bogus error.
        pageUrl = try {
            PrimeRepo.playerUrl(playId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e.message ?: "Couldn't start this video."
            null
        }
    }

    // Seek to the saved position once the site's video reports a duration.
    var resumeTarget by remember(playId) { mutableStateOf<Double?>(null) }
    var readyAt by remember(playId) { mutableLongStateOf(0L) }
    LaunchedEffect(playId, state.duration > 0) {
        if (!resumed && state.duration > 0) {
            resumed = true
            readyAt = System.currentTimeMillis()
            val s = savedProgress
            if (s != null && s.playId == playId && s.fraction in 0.002f..0.94f) {
                val target = s.fraction * state.duration / 1000.0
                resumeTarget = target
                webView?.js("var v=document.querySelector('video');if(v){v.currentTime=$target;}")
            }
        }
    }
    // The site's own player restores its server-side position a moment after
    // start and can stomp our seek. Re-assert the saved target until playback
    // is actually past it (max 12 s), then leave it alone.
    LaunchedEffect(playId, state.position, resumeTarget) {
        val target = resumeTarget ?: return@LaunchedEffect
        if (System.currentTimeMillis() - readyAt > 12_000) return@LaunchedEffect
        if (state.position / 1000.0 < target - 3.0) {
            webView?.js("var v=document.querySelector('video');if(v){v.currentTime=$target;}")
        }
    }

    // Honour the quality setting once the player publishes its levels:
    // Best picks the tallest rendition, Better ~720p, Good ~480p, Data Saver
    // the smallest. "Use highest quality on wifi" forces Best.
    var qualityApplied by remember(playId) { mutableStateOf(false) }
    LaunchedEffect(playId, state.quality.size, state.ready) {
        if (qualityApplied || state.quality.isEmpty()) return@LaunchedEffect
        val wifiBest = AppState.toggles["Use highest quality on wifi"] == true
        val pref = if (wifiBest) "Best" else (AppState.choices["Streaming quality"] ?: "Better")
        val levels = state.quality.filter { it.height > 0 }
        val target = when (pref) {
            "Best" -> levels.maxByOrNull { it.height }
            "Better" -> levels.minByOrNull { kotlin.math.abs(it.height - 720) }
            "Good" -> levels.minByOrNull { kotlin.math.abs(it.height - 480) }
            "Data Saver" -> levels.minByOrNull { it.height }
            else -> null
        }
        if (target != null) {
            webView?.js("try{window.jwplayer().setCurrentQuality(${target.index})}catch(e){}")
            qualityApplied = true
        }
    }

    // Persist the position while playing; 2.5 s is fine-grained enough to
    // resume exactly where the user left, and cheap enough not to churn prefs.
    LaunchedEffect(title.id, playId, season, episode) {
        while (true) {
            delay(2_500)
            if (state.duration > 0) {
                val f = (state.position.toFloat() / state.duration).coerceIn(0f, 1f)
                AppState.setProgress(title.id, f, playId, season, episode)
            }
        }
    }
    DisposableEffect(title.id, playId) {
        onDispose {
            if (state.duration > 0) {
                val f = (state.position.toFloat() / state.duration).coerceIn(0f, 1f)
                AppState.setProgress(title.id, f, playId, season, episode)
            }
        }
    }

    // Landscape with the bars hidden, same as the site player on a phone.
    LaunchedEffect(Unit) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
    DisposableEffect(Unit) {
        val window = activity.window
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            ctl.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    BackHandler {
        when {
            sheet == PlayerSheet.Tracks && tracksPage != TracksPage.Main -> tracksPage = TracksPage.Main
            sheet != PlayerSheet.None -> sheet = PlayerSheet.None
            else -> onBack()
        }
    }

    // Controls fade out while playing; any tap brings them back.
    LaunchedEffect(controls, state.playing, sheet, poke) {
        if (controls && state.playing && sheet == PlayerSheet.None) {
            delay(4_000)
            controls = false
        }
    }

    val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val url = pageUrl
        if (url != null) {
            key(playId) {
                SitePlayer(url, state, Modifier.fillMaxSize()) { wv -> webView = wv }
            }
        }
        if (url == null && failure == null) {
            CircularProgressIndicator(color = SB.Accent, modifier = Modifier.align(Alignment.Center).size(54.dp))
        }

        // Tap layer
        Box(
            Modifier.fillMaxSize().pointerInputTap {
                if (sheet != PlayerSheet.None) sheet = PlayerSheet.None else controls = !controls
            },
        )

        if (failure != null) {
            Column(Modifier.align(Alignment.Center).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Couldn't play this title", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(failure.orEmpty(), color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill("Retry", primary = true) { retry++ }
                    Pill("Back") { onBack() }
                }
            }
        }

        AnimatedVisibility(controls || sheet != PlayerSheet.None, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.6f))))) {
                Row(
                    Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Close, "Close", tint = Color.White,
                        modifier = Modifier.clip(CircleShape).clickable { onBack() }.padding(6.dp).size(28.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title.name.uppercase().ifBlank { "Prime" }, color = Color.White,
                            fontSize = if (landscape) 20.sp else 18.sp, fontWeight = FontWeight.Black, maxLines = 1,
                        )
                        if (episodeObj != null) {
                            Text(
                                "S${episodeObj.season} E${episodeObj.number} · ${episodeObj.title}",
                                color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1,
                            )
                        }
                    }
                    val captionsOn = state.curText >= 0
                    Icon(
                        if (captionsOn) Icons.Filled.Subtitles else Icons.Outlined.Subtitles,
                        if (captionsOn) "Subtitles on" else "Subtitles off",
                        tint = Color.White,
                        modifier = Modifier.clip(CircleShape).clickable {
                            if (captionsOn) {
                                webView?.js("try{window.jwplayer().setCurrentCaptions(-1)}catch(e){}")
                                state.curText = -1
                            } else {
                                val first = state.text.firstOrNull { !it.name.equals("off", true) }
                                if (first != null) {
                                    webView?.js("try{window.jwplayer().setCurrentCaptions(${first.index})}catch(e){}")
                                    state.curText = first.index
                                } else {
                                    tracksPage = TracksPage.Subtitles
                                    sheet = PlayerSheet.Tracks
                                }
                            }
                        }.padding(6.dp).size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (state.rate % 1f == 0f) "${state.rate.toInt()}x" else "${state.rate}x",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable { sheet = PlayerSheet.Speed }.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Filled.Settings, "Settings", tint = Color.White,
                        modifier = Modifier.clip(CircleShape).clickable {
                            tracksPage = TracksPage.Main
                            sheet = PlayerSheet.Tracks
                        }.padding(6.dp).size(24.dp),
                    )
                }

                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(46.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIcon(Icons.Filled.Replay10, "Back 10", 40.dp) {
                        webView?.js(videoJs("v.currentTime=Math.max(0,v.currentTime-10);")); poke++
                    }
                    Box(
                        Modifier.size(70.dp).clip(CircleShape).background(Color(0xFF2A2F36).copy(alpha = 0.92f))
                            .clickable {
                                val wv = webView
                                if (state.playing) wv?.js(videoJs("v.pause();")) else wv?.js(videoJs("v.play();"))
                                poke++
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (state.playing) "Pause" else "Play",
                            tint = Color.White, modifier = Modifier.size(42.dp),
                        )
                    }
                    RoundIcon(Icons.Filled.Forward10, "Forward 10", 40.dp) {
                        webView?.js(videoJs("v.currentTime=v.currentTime+10;")); poke++
                    }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp)) {
                    val dur = state.duration.coerceAtLeast(1L)
                    val frac = scrub ?: (state.position.toFloat() / dur).coerceIn(0f, 1f)
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().height(30.dp)
                            .pointerInput(dur) {
                                detectTapGestures { o ->
                                    val f = (o.x / size.width).coerceIn(0f, 1f)
                                    webView?.js(videoJs("v.currentTime=${f * dur / 1000.0};"))
                                    state.position = (f * dur).toLong()
                                    controls = true
                                }
                            }
                            .pointerInput(dur) {
                                detectHorizontalDragGestures(
                                    onDragStart = { o -> scrub = (o.x / size.width).coerceIn(0f, 1f) },
                                    onDragEnd = {
                                        scrub?.let { f ->
                                            webView?.js(videoJs("v.currentTime=${(f * dur / 1000.0)};"))
                                            state.position = (f * dur).toLong()
                                        }
                                        scrub = null; poke++
                                    },
                                    onDragCancel = { scrub = null },
                                ) { change, _ -> scrub = (change.position.x / size.width).coerceIn(0f, 1f); poke++ }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.28f))) {
                            Box(Modifier.fillMaxWidth(frac).height(4.dp).background(Color.White))
                        }
                        if (scrub != null) {
                            Box(Modifier.offset(x = maxWidth * frac - 8.dp).size(16.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(state.position), color = Color.White, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        if (hasNext && state.endedOrNear()) {
                            Pill("Next episode", primary = true) {
                                val eps = title.seasons.firstOrNull { it.number == season }?.episodes.orEmpty()
                                episode = eps.firstOrNull { it.number > episode }?.number ?: episode
                                poke++
                            }
                            Spacer(Modifier.width(16.dp))
                        }
                        Text("- " + formatTime((state.duration - state.position).coerceAtLeast(0)), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }

        when (sheet) {
            PlayerSheet.Tracks -> PrimeTracksPanel(
                state = state,
                page = tracksPage,
                onPage = { tracksPage = it },
                onAudio = { idx ->
                    webView?.js("try{window.jwplayer().setCurrentAudioTrack($idx)}catch(e){}")
                    state.curAudio = idx
                    sheet = PlayerSheet.None
                },
                onText = { idx ->
                    webView?.js("try{window.jwplayer().setCurrentCaptions($idx)}catch(e){}")
                    state.curText = idx
                    sheet = PlayerSheet.None
                },
                onClose = { sheet = PlayerSheet.None },
                modifier = Modifier
                    .align(if (tracksPage == TracksPage.Main) Alignment.BottomCenter else Alignment.Center)
                    .padding(bottom = if (tracksPage == TracksPage.Main) 10.dp else 0.dp),
            )
            PlayerSheet.Speed -> Panel(title = "Playback speed", onClose = { sheet = PlayerSheet.None }) {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                    Option(if (s % 1f == 0f) "${s.toInt()}x" else "${s}x", state.rate == s) {
                        webView?.js(videoJs("v.playbackRate=$s;"))
                        state.rate = s
                        sheet = PlayerSheet.None
                    }
                }
            }
            else -> Unit
        }
    }
}

private fun VideoState.endedOrNear(): Boolean = duration > 0 && duration - position < 20_000

// ---------------------------------------------------------------- web view

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SitePlayer(url: String, state: VideoState, modifier: Modifier, onWebView: (WebView) -> Unit) {
    val main = remember { Handler(Looper.getMainLooper()) }
    var wv by remember { mutableStateOf<WebView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.userAgentString = NetMirrorSession.WEB_UA
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.setSupportMultipleWindows(false)
                val self = this
                android.webkit.CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(self, true)
                }
                addJavascriptInterface(Bridge(main) { json -> state.update(json) }, "PrimeBridge")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, page: String?) {
                        view.evaluateJavascript(HIDE_SITE_UI, null)
                        view.evaluateJavascript(POLL, null)
                    }
                }
                webChromeClient = object : WebChromeClient() {}
                // net52 answers "Page Not Found! err: 1002" unless the request
                // comes from the site; the site's own iframe carries its referer.
                loadUrl(url, mapOf("Referer" to "https://net11.cc/home"))
                wv = this
                onWebView(this)
            }
        },
        onRelease = { it.stopLoading(); it.destroy() },
    )

    DisposableEffect(Unit) {
        onDispose {
            main.removeCallbacksAndMessages(null)
            wv?.stopLoading()
        }
    }
}

private fun VideoState.update(json: String) {
    try {
        val o = JSONObject(json)
        position = o.optLong("pos", position)
        duration = o.optLong("dur", duration)
        playing = !o.optBoolean("paused", true)
        ready = duration > 0
        curAudio = o.optInt("curAudio", curAudio)
        curText = o.optInt("curText", curText)
        val a = o.optJSONArray("audio")
        val na = ArrayList<Track>()
        if (a != null) for (i in 0 until a.length()) {
            val t = a.optJSONObject(i) ?: continue
            na += Track(t.optInt("i"), t.optString("name"), t.optString("lang"))
        }
        val t = o.optJSONArray("text")
        val nt = ArrayList<Track>()
        if (t != null) for (i in 0 until t.length()) {
            val x = t.optJSONObject(i) ?: continue
            nt += Track(x.optInt("i"), x.optString("name"), x.optString("lang"))
        }
        val q = o.optJSONArray("quality")
        val nq = ArrayList<QualityLevel>()
        if (q != null) for (i in 0 until q.length()) {
            val x = q.optJSONObject(i) ?: continue
            nq += QualityLevel(x.optInt("i", i), x.optInt("h", 0), x.optString("label"))
        }
        if (nq.size != quality.size) quality = nq
        curQuality = o.optInt("curQuality", curQuality)
        if (na.size != audio.size) audio = na
        if (nt.size != text.size) text = nt
    } catch (_: Exception) {
    }
}

private fun WebView.js(code: String) = evaluateJavascript("(function(){try{$code}catch(e){}})()", null)

// ---------------------------------------------------------------- bits

private enum class PlayerSheet { None, Speed, Tracks }

private fun Modifier.pointerInputTap(onTap: () -> Unit) = this.then(
    Modifier.pointerInput(Unit) { detectTapGestures { onTap() } },
)

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Icon(
        icon, label, tint = Color.White,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(6.dp).size(size),
    )
}

@Composable
private fun Pill(label: String, primary: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = if (primary) Color.Black else Color.White,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    )
}

private enum class TracksPage { Main, Subtitles, Audio }

/**
 * Prime's Audio & Subtitles panel: a settings list. Each row is icon + label on
 * the left and the current value + chevron on the right; tapping a row swaps to
 * the track list for that row.
 */
@Composable
private fun PrimeTracksPanel(
    state: VideoState,
    page: TracksPage,
    onPage: (TracksPage) -> Unit,
    onAudio: (Int) -> Unit,
    onText: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audioName = state.audio.firstOrNull { it.index == state.curAudio }?.name ?: "Default"
    val textName = state.text.firstOrNull { it.index == state.curText }?.name ?: "Off"
    val onMain = page == TracksPage.Main

    Column(
        modifier
            .width(400.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (onMain) Color(0xFF2A2C2F) else Color(0xFF1E1F21))
            .pointerInput(Unit) { detectTapGestures { } }
            .then(if (onMain) Modifier else Modifier.height(360.dp))
            .padding(vertical = 6.dp),
    ) {
        if (onMain) {
            TrackRow(Icons.Outlined.Subtitles, "Subtitles", textName) { onPage(TracksPage.Subtitles) }
            TrackRow(Icons.Filled.Notifications, "Audio", audioName) { onPage(TracksPage.Audio) }
            TrackRow(Icons.Filled.RecordVoiceOver, "Audio description", "Not available", enabled = false) {}
            TrackRow(Icons.Filled.GraphicEq, "Dialogue Boost", "Not available", enabled = false) {}
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.ChevronRight, "Back", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable { onPage(TracksPage.Main) }
                        .rotate(180f).padding(6.dp).size(22.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (page == TracksPage.Audio) "Audio" else "Subtitles",
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                )
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(Color.White.copy(alpha = 0.14f)))
            val options = if (page == TracksPage.Audio) {
                if (state.audio.isEmpty()) listOf(-1 to "Default")
                else state.audio.map { it.index to it.name }
            } else {
                listOf(-1 to "Off") + state.text.filterNot { it.name.equals("off", true) }.map { it.index to it.name }
            }
            val selected = if (page == TracksPage.Audio) state.curAudio
            else if (state.curText < 0) -1 else state.curText
            val enabled = page != TracksPage.Audio || state.audio.isNotEmpty()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                options.forEach { (index, label) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = enabled) {
                                if (page == TracksPage.Audio) onAudio(index) else onText(index)
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == index,
                            onClick = {
                                if (enabled) {
                                    if (page == TracksPage.Audio) onAudio(index) else onText(index)
                                }
                            },
                            enabled = enabled,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = Color(0xFF1F80E0),
                                unselectedColor = Color(0xFFB9C2CB),
                            ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, color = Color.White, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = if (enabled) Color.White else Color.White.copy(alpha = 0.45f)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = tint, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(
            value, color = tint.copy(alpha = if (enabled) 0.85f else 0.45f),
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp),
        )
        Icon(Icons.Filled.ChevronRight, null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Panel(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose)) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.42f).heightIn(max = 320.dp)
                .padding(end = 18.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF141A20))
                .padding(16.dp),
            content = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable(onClick = onClose).padding(4.dp).size(20.dp))
                }
                Spacer(Modifier.height(8.dp))
                content()
            },
        )
    }
}

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(if (selected) SB.Accent else Color.Transparent))
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

private val sbGradient = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent))
