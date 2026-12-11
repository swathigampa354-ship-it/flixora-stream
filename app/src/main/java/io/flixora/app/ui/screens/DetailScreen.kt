package io.flixora.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.flixora.app.data.AppState
import io.flixora.app.data.DownloadMeta
import io.flixora.app.data.OfflineDownloads
import io.flixora.app.data.Episode
import io.flixora.app.data.Catalogue
import io.flixora.app.data.Title
import io.flixora.app.data.TitleType
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.*
import io.flixora.app.ui.theme.FxColors
import io.flixora.app.util.runCatchingCancellable
import kotlinx.coroutines.delay

private enum class DetailTab(val label: String) {
    EPISODES("Episodes"),
    MORE("More Like This"),
}

@Composable
fun DetailScreen(id: String, nav: Nav, autoDownload: Boolean = false) {
    var title by remember(id) { mutableStateOf(Catalogue.byId(id)) }
    var similar by remember(id) { mutableStateOf<List<Title>>(emptyList()) }
    var episodes by remember(id) { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember(id) { mutableStateOf(true) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var episodesLoading by remember(id) { mutableStateOf(false) }
    var episodesError by remember(id) { mutableStateOf(false) }
    var episodeRetry by remember(id) { mutableIntStateOf(0) }
    var similarLoading by remember(id) { mutableStateOf(false) }
    var similarError by remember(id) { mutableStateOf(false) }
    var similarRetry by remember(id) { mutableIntStateOf(0) }
    var tab by remember { mutableStateOf(DetailTab.MORE) }
    var season by remember { mutableIntStateOf(0) }
    var seasonPicker by remember { mutableStateOf(false) }
    var rateOpen by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }

    BackHandler { nav.back() }

    LaunchedEffect(Unit) {
        while (true) {
            OfflineDownloads.refresh()
            delay(1_000)
        }
    }

    LaunchedEffect(id, retry) {
        loading = true
        error = null
        runCatchingCancellable { Catalogue.detailTitle(id) }
            .onSuccess { loaded ->
                title = loaded
                val t = loaded
                if (t == null) {
                    error = "Couldn't load this title. Tap Retry."
                    loading = false
                    return@onSuccess
                }
                if (t.type == TitleType.SERIES) {
                    val first = t.seasons.firstOrNull { it.number == t.defaultSeason }
                        ?: t.seasons.firstOrNull()
                    if (first != null) {
                        season = first.number
                        episodes = first.episodes
                        tab = DetailTab.EPISODES
                    } else {
                        tab = DetailTab.MORE
                    }
                } else {
                    tab = DetailTab.MORE
                }
                loading = false
            }
            .onFailure {
                error = "Couldn't load this title. Tap Retry."
                loading = false
            }
    }

    LaunchedEffect(tab, title?.id, similarRetry) {
        val t = title ?: return@LaunchedEffect
        if (tab != DetailTab.MORE || similar.isNotEmpty()) return@LaunchedEffect
        similarLoading = true
        similarError = false
        runCatchingCancellable { Catalogue.related(t.id) }
            .onSuccess { similar = it }
            .onFailure { similarError = true }
        similarLoading = false
    }

    LaunchedEffect(season, title?.id, episodeRetry) {
        val t = title ?: return@LaunchedEffect
        if (t.type != TitleType.SERIES || season <= 0) return@LaunchedEffect
        val target = t.seasons.firstOrNull { it.number == season } ?: return@LaunchedEffect
        if (target.episodes.isNotEmpty()) {
            episodes = target.episodes
            episodesLoading = false
            episodesError = false
            return@LaunchedEffect
        }
        episodes = emptyList()
        episodesLoading = true
        episodesError = false
        runCatchingCancellable { Catalogue.seasonEpisodes(t.id, target.id) }
            .onSuccess { episodes = it }
            .onFailure { episodes = emptyList(); episodesError = true }
        episodesLoading = false
    }

    val t = title
    if (loading && t == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = FxColors.Red)
        }
        return
    }
    if (t == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error ?: "Title unavailable", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Retry",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { retry++ }
                        .padding(horizontal = 28.dp, vertical = 10.dp),
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val profileId = AppState.profile.value?.id ?: Catalogue.profiles.firstOrNull()?.id.orEmpty()
    val tabs = if (t.type == TitleType.SERIES) listOf(DetailTab.EPISODES, DetailTab.MORE) else listOf(DetailTab.MORE)
    val inList = t.id in AppState.myList
    val progress = AppState.progress[t.id]?.coerceIn(0f, 1f)
    val displaySeason = if (season > 0) season else t.defaultSeason
    val resumeEpisode = if (t.type == TitleType.SERIES) {
        AppState.resumePlayId(t.id) ?: episodes.firstOrNull()?.id
    } else null
    val downloadEpisode = episodes.firstOrNull { it.id == resumeEpisode } ?: episodes.firstOrNull()
    val mainEpisodeId = downloadEpisode?.id ?: resumeEpisode
    val mainStatus = mainEpisodeId?.let { OfflineDownloads.statusForPlay(it, profileId) }

    // Download without entering the player: a hidden WebView resolves the stream
    // here on the details page, then the episode is queued with default tracks.
    var pendingDownloadId by remember { mutableStateOf<String?>(null) }
    var downloadBusy by remember { mutableStateOf(false) }
    var downloadResolved by remember { mutableStateOf(false) }

    fun startDownload(episodeId: String? = null) {
        if (downloadBusy) return
        // Movies have no episode list: their play id is the title id, exactly what
        // the player passes to the site player.
        val ep = episodeId ?: downloadEpisode?.id ?: resumeEpisode
            ?: if (t.type == TitleType.MOVIE) t.id else null
        if (ep == null) {
            Toast.makeText(context, "No episode to download yet.", Toast.LENGTH_SHORT).show()
            return
        }
        val owner = AppState.profile.value?.id ?: Catalogue.profiles.firstOrNull()?.id.orEmpty()
        if (OfflineDownloads.hasForPlay(ep, owner)) {
            Toast.makeText(context, "Already downloaded", Toast.LENGTH_SHORT).show()
            return
        }
        downloadBusy = true
        downloadResolved = false
        pendingDownloadId = ep
    }

    var autoDownloadDone by remember { mutableStateOf(false) }
    LaunchedEffect(autoDownload, t.id, episodes.size, downloadBusy) {
        if (autoDownload && !autoDownloadDone && !downloadBusy && (t.type != TitleType.SERIES || episodes.isNotEmpty())) {
            autoDownloadDone = true
            startDownload()
        }
    }

    fun finishDownload(url: String, epId: String) {
        val chosen = episodes.firstOrNull { it.id == epId }
        val meta = DownloadMeta(
            titleId = t.id,
            playId = epId,
            title = t.name,
            episode = if (t.type == TitleType.SERIES && chosen != null) {
                "S${displaySeason}:E${chosen.number} \"${chosen.title}\""
            } else if (t.type == TitleType.SERIES && downloadEpisode != null) {
                "S${displaySeason}:E${downloadEpisode.number} \"${downloadEpisode.title}\""
            } else "",
            poster = t.poster,
            audio = "Default",
            subtitle = "Off",
            audioLanguage = "",
            textLanguage = "",
            resolution = "720p",
            profileId = AppState.profile.value?.id ?: Catalogue.profiles.firstOrNull()?.id.orEmpty(),
        )
        OfflineDownloads.enqueue(url, meta, "", "", 720) { result ->
            downloadBusy = false
            pendingDownloadId = null
            result.onSuccess {
                Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Download failed: ${it.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item {
                Box(
                    Modifier.fillMaxWidth().statusBarsPadding().aspectRatio(16f / 9f)
                        .clickable { nav.play(t.id, resumeEpisode) },
                ) {
                    Poster(t.backdrop, Modifier.fillMaxSize(), 0.dp)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black)))
                    Box(
                        Modifier.align(Alignment.Center).size(52.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f)).border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                    if (progress != null) {
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(FxColors.Red))
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(t.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (t.year > 0) Text("${t.year}", color = FxColors.TextSecondary, fontSize = 14.sp)
                        if (t.maturity.isNotBlank()) MaturityBadge(t.maturity)
                        if (t.meta.isNotBlank()) Text(t.meta, color = FxColors.TextSecondary, fontSize = 14.sp)
                        HdBadge()
                        Icon(AppIcons.Subtitles, "Subtitles", tint = FxColors.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    WideButton(
                        if (progress != null) "Resume" else "Play",
                        AppIcons.Play,
                        Color.White,
                        Color.Black,
                    ) { nav.play(t.id, resumeEpisode) }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF2A2A2A))
                            .clickable(enabled = !downloadBusy) { startDownload() },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (mainStatus?.completed == true) {
                            DownloadedBadge(24.dp)
                        } else {
                            Icon(AppIcons.Download, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                mainStatus?.completed == true && t.type == TitleType.SERIES && downloadEpisode != null ->
                                    "Downloaded S${displaySeason}:E${downloadEpisode.number}"
                                mainStatus?.completed == true -> "Downloaded"
                                downloadBusy -> "Preparing download\u2026"
                                t.type != TitleType.SERIES -> "Download"
                                downloadEpisode != null -> "Download S${displaySeason}:E${downloadEpisode.number}"
                                else -> "Download"
                            },
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        t.synopsis,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { expanded = !expanded },
                    )
                    Spacer(Modifier.height(8.dp))
                    if (t.cast.isNotEmpty()) {
                        Text(
                            "Starring: ${t.cast.joinToString(", ")}",
                            color = FxColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "more",
                        color = FxColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp).clickable { showDetails = true },
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconAction(if (inList) AppIcons.Check else AppIcons.Add, "My List") {
                            AppState.toggleMyList(t.id)
                        }
                        IconAction(
                            when (AppState.liked[t.id]) {
                                1 -> AppIcons.ThumbUp
                                2 -> Icons.Filled.Favorite
                                -1 -> AppIcons.ThumbDown
                                else -> AppIcons.ThumbUp
                            },
                            "Rate",
                        ) { rateOpen = true }
                        IconAction(AppIcons.Share, "Share") {
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Watch ${t.name} — ${t.synopsis.take(120)}")
                                        },
                                        "Share ${t.name}",
                                    ),
                                )
                            }
                        }
                        IconActionCustom(
                            if (mainStatus?.completed == true) "Downloaded" else if (t.type == TitleType.SERIES) "Download Season $displaySeason" else "Download",
                            onClick = { startDownload() },
                        ) {
                            if (mainStatus?.completed == true) {
                                DownloadedBadge(24.dp)
                            } else {
                                Icon(AppIcons.Download, "Download", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(FxColors.Divider))
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    tabs.forEach { d ->
                        Column(Modifier.noRippleClick { tab = d }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.height(4.dp).width(IntrinsicSizeWidth(d.label)).background(if (tab == d) FxColors.Red else Color.Transparent))
                            Text(
                                d.label,
                                color = if (tab == d) Color.White else FxColors.TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
            when (tab) {
                DetailTab.EPISODES -> {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF2A2A2A))
                                    .clickable(enabled = t.seasons.size > 1) { seasonPicker = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Season $displaySeason", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                if (t.seasons.size > 1) Icon(AppIcons.ChevronDown, null, tint = Color.White)
                            }
                            Spacer(Modifier.weight(1f))
                            Icon(
                                AppIcons.Info,
                                "More details",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp).clip(CircleShape).clickable { showDetails = true }.padding(8.dp),
                            )
                        }
                    }
                    if (episodesLoading) {
                        item { Text("Loading episodes…", color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
                    } else if (episodesError) {
                        item {
                            Column(Modifier.padding(16.dp)) {
                                Text("Couldn't load episodes.", color = FxColors.TextSecondary, fontSize = 13.sp)
                                Text(
                                    "Retry",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF2A2A2A)).clickable { episodeRetry++ }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    } else if (episodes.isEmpty()) {
                        item { Text("No episodes available.", color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
                    }
                    items(episodes, key = { it.id }) { e ->
                        Column(Modifier.fillMaxWidth().clickable { nav.play(t.id, e.id) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(130.dp).aspectRatio(16f / 9f)) {
                                    Poster(e.still, Modifier.fillMaxSize(), 3.dp)
                                    Box(
                                        Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.5f)).border(1.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${e.number}. ${e.title}",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val st = OfflineDownloads.statusForPlay(e.id, profileId)
                                    when {
                                        st != null && st.paused -> {
                                            Text("Paused", color = Color(0xFF2196F3), fontSize = 12.sp)
                                        }
                                        st != null && !st.completed -> {
                                            Text(
                                                if (st.queued) "Waiting" else "Downloading \u2013 ${st.percent}%",
                                                color = Color(0xFF2196F3), fontSize = 12.sp,
                                            )
                                            if (st.percent >= 95) {
                                                Text("Ready to Play", color = Color(0xFF2196F3), fontSize = 12.sp)
                                            }
                                        }
                                        e.durationMin > 0 -> Text("${e.durationMin}m", color = FxColors.TextSecondary, fontSize = 12.sp)
                                    }
                                }
                                val rowStatus = OfflineDownloads.statusForPlay(e.id, profileId)
                                when {
                                    rowStatus?.completed == true -> DownloadedBadge(28.dp)
                                    rowStatus != null && rowStatus.paused -> Box(
                                        Modifier.size(40.dp).clickable { OfflineDownloads.resume(rowStatus.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        DownloadRing(rowStatus.percent, 28.dp)
                                        Icon(AppIcons.Play, "Resume download", tint = Color.Black, modifier = Modifier.size(11.dp))
                                    }
                                    rowStatus != null && rowStatus.queued -> WaitingBadge(28.dp)
                                    rowStatus != null -> Box(
                                        Modifier.size(40.dp).clickable { OfflineDownloads.pause(rowStatus.id) },
                                        contentAlignment = Alignment.Center,
                                    ) { DownloadRing(rowStatus.percent, 28.dp) }
                                    pendingDownloadId == e.id -> WaitingBadge(28.dp)
                                    else -> Icon(
                                        AppIcons.Download,
                                        "Download episode",
                                        tint = FxColors.TextSecondary,
                                        modifier = Modifier.size(40.dp)
                                            .clickable(enabled = pendingDownloadId == null) { startDownload(e.id) }
                                            .padding(8.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(e.synopsis, color = FxColors.TextSecondary, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3)
                        }
                    }
                }
                DetailTab.MORE -> {
                    if (similarLoading) {
                        item { Text("Loading more titles…", color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
                    } else if (similarError) {
                        item {
                            Column(Modifier.padding(16.dp)) {
                                Text("Couldn't load related titles.", color = FxColors.TextSecondary, fontSize = 13.sp)
                                Text(
                                    "Retry",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF2A2A2A)).clickable { similarRetry++ }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    } else if (similar.isEmpty()) {
                        item { Text("No related titles.", color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
                    }
                    items(similar.chunked(3)) { rowItems ->
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { s -> Box(Modifier.weight(1f)) { PosterCard(s, width = 200.dp) { nav.detail(s.id) } } }
                            repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        Row(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(10.dp)) {
            CircleIcon(AppIcons.Back, "Back") { nav.back() }
        }
        Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(10.dp)) {
            CircleIcon(AppIcons.Cast, "Cast") {}
        }
    }

    pendingDownloadId?.let { epId ->
        Box(Modifier.size(1.dp)) {
            HiddenPlayer(
                playId = epId,
                onState = {},
                onLoginRequired = {
                    downloadBusy = false
                    pendingDownloadId = null
                    Toast.makeText(context, "Sign in to download.", Toast.LENGTH_SHORT).show()
                },
                onTimeout = {
                    if (!downloadResolved) {
                        downloadBusy = false
                        pendingDownloadId = null
                        Toast.makeText(context, "Couldn't prepare the download. Try again.", Toast.LENGTH_SHORT).show()
                    }
                },
                onWebView = {},
                background = true,
                onStream = { url ->
                    val isPlaylist = url.contains(".m3u8", true) || url.contains("master", true)
                    if (!downloadResolved && isPlaylist) {
                        downloadResolved = true
                        finishDownload(url, epId)
                    }
                },
            )
        }
    }

    if (seasonPicker) {
        Dialog(onDismissRequest = { seasonPicker = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    t.seasons.forEach { s ->
                        Text(
                            "Season ${s.number}",
                            color = if (s.number == displaySeason) Color.White else FxColors.TextSecondary,
                            fontSize = if (s.number == displaySeason) 22.sp else 18.sp,
                            fontWeight = if (s.number == displaySeason) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(14.dp).clickable {
                                if (season != s.number) {
                                    season = s.number
                                    episodes = emptyList()
                                }
                                seasonPicker = false
                            },
                        )
                    }
                    Spacer(Modifier.height(40.dp))
                    Box(
                        Modifier.size(60.dp).clip(CircleShape).background(Color.White).clickable { seasonPicker = false },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Close, "Close", tint = Color.Black, modifier = Modifier.size(30.dp)) }
                }
            }
        }
    }

    if (rateOpen) RateDialog(t) { rateOpen = false }
    if (showDetails) DetailsDialog(t) { showDetails = false }
}

/** Netflix's downloaded mark: rounded outlined square with a check, drawn to match. */
@Composable
fun DownloadedBadge(size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(
        Modifier.size(size).semantics { contentDescription = "Downloaded" },
    ) {
        val s = this.size.minDimension
        val border = s * 0.072f
        val radius = s * 0.26f
        drawRoundRect(
            color = Color.White,
            topLeft = androidx.compose.ui.geometry.Offset(border / 2f, border / 2f),
            size = androidx.compose.ui.geometry.Size(s - border, s - border),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = border),
        )
        val check = androidx.compose.ui.graphics.Path().apply {
            moveTo(s * 0.30f, s * 0.52f)
            lineTo(s * 0.44f, s * 0.66f)
            lineTo(s * 0.72f, s * 0.36f)
        }
        drawPath(
            path = check,
            color = Color.White,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = s * 0.085f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

/** Netflix's download indicator: a white disc with the remaining share cut out. */
@Composable
fun DownloadRing(percent: Int, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(
        Modifier.size(size).semantics { contentDescription = "Downloading $percent%" },
    ) {
        val s = this.size.minDimension
        val done = percent.coerceIn(0, 100) / 100f
        drawCircle(color = Color.White, radius = s / 2f, center = center)
        val remaining = 1f - done
        if (remaining > 0f) {
            drawArc(
                color = Color.Black,
                startAngle = -90f,
                sweepAngle = 360f * remaining,
                useCenter = true,
                topLeft = androidx.compose.ui.geometry.Offset.Zero,
                size = androidx.compose.ui.geometry.Size(s, s),
            )
        }
    }
}

/** Netflix's queued mark: dashed circle with a square in the middle. */
@Composable
fun WaitingBadge(size: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.Canvas(
        Modifier.size(size).semantics { contentDescription = "Waiting to download" },
    ) {
        val s = this.size.minDimension
        val stroke = s * 0.075f
        drawCircle(
            color = Color.White,
            radius = s / 2f - stroke / 2f,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * 0.10f, s * 0.08f), 0f),
            ),
        )
        drawRect(
            color = Color.White,
            topLeft = androidx.compose.ui.geometry.Offset(s * 0.40f, s * 0.40f),
            size = androidx.compose.ui.geometry.Size(s * 0.20f, s * 0.20f),
        )
    }
}

@Composable
private fun RateDialog(t: Title, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)).clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(40.dp)).background(Color(0xFF2A2A2A)).padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                listOf(
                    -1 to (AppIcons.ThumbDown to "Not for me"),
                    1 to (AppIcons.ThumbUp to "I like this"),
                    2 to (Icons.Filled.Favorite to "Love this!"),
                ).forEach { (v, p) ->
                    IconAction(p.first, p.second, if (AppState.liked[t.id] == v) FxColors.Red else Color.White) {
                        AppState.rate(t.id, if (AppState.liked[t.id] == v) null else v)
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
fun WideButton(text: String, icon: ImageVector, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(6.dp)).background(bg).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CircleIcon(icon: ImageVector, label: String? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color(0xCC2A2A2A)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

private fun detailOf(t: Title, vararg keys: String): String? =
    t.details.entries.firstOrNull { (k, _) -> keys.any { k.equals(it, ignoreCase = true) } }?.value

private fun aboutRows(t: Title): List<Pair<String, String>> {
    val out = LinkedHashMap<String, String>()
    fun add(label: String, value: String?) {
        if (!value.isNullOrBlank()) out[label] = value
    }
    add("Genres", detailOf(t, "Genre") ?: t.genres.takeIf { it.isNotEmpty() }?.joinToString(", "))
    add("Cast", detailOf(t, "Cast") ?: t.cast.takeIf { it.isNotEmpty() }?.joinToString(", "))
    add("Director", detailOf(t, "Director"))
    add("Creator", detailOf(t, "Creator"))
    add("Writer", detailOf(t, "Writer"))
    if (!out.containsKey("Creator")) add("Creator", t.creators)
    add("Maturity rating", t.maturity)
    add("Type", if (t.type == TitleType.SERIES) "TV Show" else "Movie")
    add("Runtime", t.meta)
    add("Audio", detailOf(t, "Audio", "Audio Languages", "Languages"))
    add("Subtitles", detailOf(t, "Subtitles", "Subtitle"))
    add("This show is", t.tags.takeIf { it.isNotEmpty() }?.joinToString(", "))
    val consumed = setOf(
        "genre", "cast", "director", "creator", "writer",
        "audio", "audio languages", "languages", "subtitles", "subtitle",
        "this movie is", "this show is",
    )
    t.details.forEach { (k, v) ->
        if (k.lowercase() !in consumed && v.isNotBlank() && !out.containsKey(k)) out[k] = v
    }
    return out.entries.map { it.key to it.value }
}

@Composable
private fun DetailsBody(t: Title) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        aboutRows(t).forEach { (label, value) ->
            Text(
                label,
                color = FxColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(value, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun DetailsDialog(t: Title, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(
                        AppIcons.Close, "Close", tint = Color.White,
                        modifier = Modifier.size(36.dp).clickable(onClick = onDismiss).padding(6.dp),
                    )
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DetailsBody(t)
                    Text(
                        "Audio and subtitle tracks are selectable in the player.",
                        color = FxColors.TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun IntrinsicSizeWidth(label: String) = (label.length * 8.2f).dp
