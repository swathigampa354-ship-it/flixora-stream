package com.netflix.app.prime.ui.details

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Catalog
import com.netflix.app.prime.data.PrimeRepo
import com.netflix.app.prime.data.DlStatus
import com.netflix.app.prime.data.Episode
import com.netflix.app.prime.data.Kind
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.components.BadgeRankRow
import com.netflix.app.prime.ui.components.BannerArt
import com.netflix.app.prime.ui.components.BrandMark
import com.netflix.app.prime.ui.components.DownloadIndicator
import com.netflix.app.prime.ui.components.IncludedTag
import com.netflix.app.prime.ui.components.PersonAvatar
import com.netflix.app.prime.ui.components.PortraitCard
import com.netflix.app.prime.ui.components.PosterArt
import com.netflix.app.prime.ui.theme.SB

@Composable
fun DetailsScreen(
    id: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onPlay: (String, Int, Int) -> Unit,
    onRestart: (String) -> Unit = {},
) {
    // The rail card only carries an id and its artwork. The full record (plot,
    // cast, episodes, every season) comes from the site's post.php on open.
    var t by remember(id) { mutableStateOf(PrimeRepo.byId(id)) }
    var loading by remember(id) { mutableStateOf(t == null) }
    LaunchedEffect(id) {
        val full = PrimeRepo.details(id)
        if (full != null) t = full
        loading = false
    }
    val title = t
    if (title == null) {
        Box(Modifier.fillMaxSize().background(SB.Bg), contentAlignment = Alignment.Center) {
            if (loading) androidx.compose.material3.CircularProgressIndicator(color = SB.Accent)
            else Text("Couldn't load this title.", color = Color.White, fontSize = 16.sp)
        }
        return
    }
    val isSeries = title.kind == Kind.Series
    val tabs = if (isSeries) listOf("Details", "Episodes", "Related") else listOf("Details", "Related")
    var tab by rememberSaveable(id) { mutableIntStateOf(0) }
    var tabTouched by rememberSaveable(id) { mutableStateOf(false) }
    var season by rememberSaveable(id) { mutableIntStateOf(1) }
    val related = remember(title.id, title.seasons.size) { PrimeRepo.related(title) }

    // A series opens on its episode list and latest season, the way the site does.
    LaunchedEffect(title.id, title.seasons.size) {
        if (title.seasons.isNotEmpty()) season = title.seasons.last().number
        if (isSeries && !tabTouched) tab = 1
    }

    Box(Modifier.fillMaxSize().background(SB.Bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Header(title) }
            item { Info(title, season, onPlay, onRestart) }
            if (isSeries && title.seasons.isNotEmpty()) item { SeasonRow(title, season) { season = it } }
            item { Tabs(tabs, tab) { tab = it; tabTouched = true } }
            when (tabs[tab]) {
                "Episodes" -> items(
                    title.seasons.firstOrNull { it.number == season }?.episodes.orEmpty(),
                    key = { "${it.season}-${it.number}" },
                ) { ep ->
                    EpisodeRow(title, ep) { onPlay(title.id, ep.season, ep.number) }
                }
                "Related" -> items(related.chunked(3)) { row ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { r -> Box(Modifier.weight(1f)) { PortraitCard(r, width = 400.dp) { onOpen(r.id) } } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                else -> item { DetailsTab(title) }
            }
            item { Spacer(Modifier.navigationBarsPadding()) }
        }
        // Floating back + cast, as in the reference
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", tint = Color.White,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(6.dp).size(36.dp),
            )
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.Cast, "Cast", tint = Color.White, modifier = Modifier.padding(10.dp).size(28.dp))
        }
    }
}

@Composable
private fun Header(t: Title) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9.6f)) {
        BannerArt(t, Modifier.fillMaxSize(), titleSize = 32.sp, logoHeight = 82)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to SB.Bg)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.25f to Color.Transparent)))
        BrandMark(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 14.dp), size = 15.sp)
    }
}

@Composable
private fun Info(t: Title, season: Int, onPlay: (String, Int, Int) -> Unit, onRestart: (String) -> Unit) {
    val ctx = LocalContext.current
    val isSeries = t.kind == Kind.Series
    var expanded by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    val downloadKey = if (isSeries) AppState.epKey(t.id, season, 1) else t.id
    Column(Modifier.padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(10.dp))
        BadgeRankRow(t)
        Spacer(Modifier.height(8.dp))
        IncludedTag(size = 14)
        Spacer(Modifier.height(18.dp))

        // White Play button ? resumes the saved episode and position.
        val resume = AppState.progressFor(t.id)
        val p = resume?.fraction ?: t.progress
        val playSeason = if (resume != null && resume.season > 0) resume.season else if (isSeries) season else 0
        val playEpisode = if (resume != null && resume.episode > 0) resume.episode else if (isSeries) 1 else 0
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White)
                .clickable { onPlay(t.id, playSeason, playEpisode) },
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    when {
                        resume != null && isSeries -> "Resume S$playSeason E$playEpisode"
                        resume != null -> "Resume"
                        p != null && isSeries -> "Resume S$season E1"
                        p != null -> "Resume"
                        isSeries -> "Play S$season E1"
                        else -> "Play"
                    },
                    color = Color.Black, fontSize = 16.sp,
                )
            }
        }
        if (p != null) {
            val episodeMinutes = t.seasons.firstOrNull { it.number == playSeason }
                ?.episodes?.firstOrNull { it.number == playEpisode }?.minutes
            val total = if (isSeries) (episodeMinutes ?: 45) else t.minutes
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(SB.Surface2)) {
                    Box(Modifier.fillMaxWidth(p).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                }
                Spacer(Modifier.width(14.dp))
                Text("${(total * (1 - p)).toInt()}min left", color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        // Grey Download button with animated fill
        DownloadBar(
            downloadKey,
            if (isSeries) "Episode 1" else null,
            onDone = { Toast.makeText(ctx, "Downloaded. Find it in Downloads.", Toast.LENGTH_SHORT).show() },
            onStart = { showAudioSheet = true },
        )
        Spacer(Modifier.height(18.dp))

        // Outlined pill actions
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (t.progress != null) Pill(Icons.Filled.Replay, "Start over") { onRestart(t.id) }
            val inList = t.id in AppState.watchlist
            Pill(if (inList) Icons.Filled.Check else Icons.Filled.Add, "Watchlist", active = inList) { AppState.toggleWatchlist(t.id) }
            val liked = t.id in AppState.liked
            Pill(if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Like", active = liked) { AppState.toggleLike(t.id) }
            val disliked = t.id in AppState.disliked
            Pill(if (disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Not for me", active = disliked) { AppState.toggleDislike(t.id) }
            Pill(Icons.Outlined.Share, "Share") { Toast.makeText(ctx, "Share sheet (demo)", Toast.LENGTH_SHORT).show() }
            Pill(Icons.Outlined.Movie, "Trailer") { onPlay(t.id, 0, 0) }
        }
        Spacer(Modifier.height(18.dp))

        // Maturity + genres
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.maturity, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(SB.Surface2).padding(horizontal = 8.dp, vertical = 3.dp),
            )
            t.genres.forEach { Text("   $it", color = SB.Header, fontSize = 14.sp) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            t.synopsis + if (expanded) " Starring ${t.cast.joinToString()}. Directed by ${t.director}." else "",
            color = SB.TextDim, fontSize = 14.sp, lineHeight = 19.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.animateContentSize().clickable { expanded = !expanded },
        )
        Spacer(Modifier.height(18.dp))

        // Stats row between dividers
        Divider()
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Stat("Ratings", Modifier.weight(1f)) {
                Icon(Icons.Filled.Star, null, tint = SB.Gold, modifier = Modifier.size(18.dp))
                Text(" ${"%.1f".format(t.rating / 2)}/5", color = Color.White, fontSize = 15.sp)
            }
            Stat("Releases", Modifier.weight(1f)) { Text("${t.year}", color = Color.White, fontSize = 15.sp) }
            if (isSeries) Stat("Seasons", Modifier.weight(1f)) { Text("${t.seasons.size}", color = Color.White, fontSize = 15.sp) }
            else Stat("Runtime", Modifier.weight(1f)) { Text("${t.minutes / 60}h ${t.minutes % 60}m", color = Color.White, fontSize = 15.sp) }
        }
        Divider()
        Spacer(Modifier.height(18.dp))
    }

    if (showAudioSheet) {
        AudioLanguageSheet(
            primaryLanguage = "Tamil",
            onDismiss = { showAudioSheet = false },
            onStart = { extra, asDefault ->
                if (asDefault) AppState.setChoice("Download audio language", extra ?: "Original language only")
                AppState.beginDownload(downloadKey, extra)
                showAudioSheet = false
            },
        )
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(SB.Surface2))

@Composable
private fun Stat(label: String, modifier: Modifier, value: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = SB.TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { value() }
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(9.dp)).border(1.dp, SB.Outline, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            icon,
            transitionSpec = { scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn() togetherWith fadeOut() },
            label = "pill",
        ) { ic -> Icon(ic, null, tint = if (active) SB.Accent else Color.White, modifier = Modifier.size(19.dp)) }
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

/** Full-width grey download button whose background fills as the download progresses. */
@Composable
private fun DownloadBar(key: String, what: String?, onDone: () -> Unit, onStart: () -> Unit) {
    val d = AppState.downloads[key]
    val fill by animateFloatAsState(d?.progress ?: 0f, label = "fill")
    val label = when (d?.status) {
        null -> "Download" + (what?.let { " $it" } ?: "")
        DlStatus.Queued -> "Queued…"
        DlStatus.Downloading -> "Downloading  ${(d.progress * 100).toInt()}%"
        DlStatus.Paused -> "Paused · Tap to resume"
        DlStatus.Done -> "Downloaded" + (what?.let { " $it" } ?: "")
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(SB.Surface2)
            .clickable {
                when {
                    d?.status == DlStatus.Done -> onDone()
                    d == null -> onStart()
                    else -> AppState.onDownloadTap(key)
                }
            },
    ) {
        if (d != null && d.status != DlStatus.Done) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(fill)
                    .background(if (d.status == DlStatus.Paused) Color.White.copy(alpha = 0.08f) else SB.Accent.copy(alpha = 0.22f))
            )
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            DownloadIndicator(d, 24.dp)
            Spacer(Modifier.width(10.dp))
            AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "dlLabel") { Text(it, color = Color.White, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun SeasonRow(t: Title, season: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val eps = t.seasons[season - 1].episodes
    val keys = eps.map { AppState.epKey(t.id, season, it.number) }
    val states = keys.map { AppState.downloads[it] }
    val done = states.count { it?.status == DlStatus.Done }
    val busy = states.count { it != null && it.status != DlStatus.Done }
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, SB.Outline, RoundedCornerShape(10.dp))
                    .clickable(enabled = t.seasons.size > 1) { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Season $season", color = Color.White, fontSize = 16.sp)
                Text(" (${eps.size} episodes)", color = SB.TextDim, fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White)
            }
            DropdownMenu(open, { open = false }, containerColor = SB.Surface) {
                t.seasons.forEach { s ->
                    DropdownMenuItem(
                        text = { Text("Season ${s.number} (${s.episodes.size} episodes)", color = Color.White) },
                        onClick = { onPick(s.number); open = false },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                if (done < eps.size) AppState.downloadSeason(t.id, season, eps.size)
            }.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val agg = when {
                done == eps.size -> com.netflix.app.prime.data.DlState(1f, DlStatus.Done, 0)
                busy > 0 -> com.netflix.app.prime.data.DlState(states.sumOf { (it?.progress ?: 0f).toDouble() }.toFloat() / eps.size, DlStatus.Downloading, 0)
                else -> null
            }
            DownloadIndicator(agg, 28.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    done == eps.size -> "Downloaded S$season"
                    busy > 0 -> "$done/${eps.size} done"
                    else -> "Download S$season"
                },
                color = Color.White, fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun Tabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
        tabs.forEachIndexed { i, label ->
            val on = i == selected
            Column(Modifier.weight(1f).clickable { onSelect(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = if (on) Color.White else SB.TextDim, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) SB.Accent else SB.Surface2))
            }
        }
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun EpisodeRow(t: Title, ep: Episode, onPlay: () -> Unit) {
    val key = AppState.epKey(t.id, ep.season, ep.number)
    val d = AppState.downloads[key]
    Column(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(SB.Surface2)) {
                // Each episode has its own still at the site's card path, keyed by
                // the episode's play id ? not the series poster.
                AsyncImage(
                    model = com.netflix.app.prime.data.PrimeSite.poster(ep.videoUrl),
                    contentDescription = ep.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${ep.number}. ${ep.title}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (d != null && d.status != DlStatus.Done) "${ep.minutes}min  ${com.netflix.app.prime.ui.components.dlLabel(d)}" else "${ep.minutes}min  ${ep.airDate}",
                    color = SB.TextDim, fontSize = 12.sp,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t.maturity, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(SB.Surface2).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.ClosedCaption, "Subtitles", tint = SB.TextDim, modifier = Modifier.size(18.dp))
                }
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { AppState.onDownloadTap(key) }, contentAlignment = Alignment.Center) {
                DownloadIndicator(d, 28.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(ep.synopsis, color = SB.TextDim, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailsTab(t: Title) {
    Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text("Review ratings", color = SB.Header, fontSize = 16.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column {
                BigScore("%.1f".format(t.rating / 2).removeSuffix(".0"), "5")
                Row { repeat(5) { i -> Icon(Icons.Filled.Star, null, tint = if (i < (t.rating / 2).toInt()) SB.Gold else SB.Surface2, modifier = Modifier.size(18.dp)) } }
                Text("${(t.rating * 137).toInt()} ratings", color = Color.White, fontSize = 12.sp)
            }
            Column {
                BigScore("${t.rating}", "10")
                Text("Critics score", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("${(t.rating * 24_311).toInt()} ratings", color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Cast", color = SB.Header, fontSize = 16.sp)
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) { items(t.cast) { PersonAvatar(it) } }
        Spacer(Modifier.height(20.dp))
        Text("Director", color = SB.Header, fontSize = 16.sp)
        Spacer(Modifier.height(12.dp))
        PersonAvatar(t.director)
        Spacer(Modifier.height(20.dp))
        Text("Audio languages", color = SB.Header, fontSize = 13.sp)
        Text("English, Hindi, Tamil, Telugu, Malayalam, Kannada", color = Color.White, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Text("Subtitles", color = SB.Header, fontSize = 13.sp)
        Text("English [CC], Hindi, Tamil, Telugu", color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun BigScore(score: String, outOf: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(score, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp, softWrap = false)
        Text(" out of ", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp), softWrap = false)
        Text(outOf, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp, textAlign = TextAlign.Start, softWrap = false)
    }
}
