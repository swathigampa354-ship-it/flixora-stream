package com.netflix.app.prime.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Kind
import com.netflix.app.prime.data.PrimeRepo
import com.netflix.app.prime.data.Rail
import com.netflix.app.prime.data.RailStyle
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.components.BannerArt
import com.netflix.app.prime.ui.components.BrandMark
import com.netflix.app.prime.ui.components.IncludedTag
import com.netflix.app.prime.ui.components.PrimeSmile
import com.netflix.app.prime.ui.components.RailView
import com.netflix.app.prime.ui.theme.SB
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Prime home, built from the website's own payload: the hero is the site
 * slider (Amazon banner + logo) and every row is a `/pv/homepage.php` rail, in
 * the site's order, rendered with the site's 16:9 artwork.
 */
@Composable
fun HomeScreen(onOpen: (String) -> Unit, onPlay: (String) -> Unit, onRestart: (String) -> Unit = onPlay, browse: Boolean = false) {
    val scope = rememberCoroutineScope()
    var filter by rememberSaveable { mutableIntStateOf(-1) } // -1 all, 0 movies, 1 tv
    LaunchedEffect(Unit) { PrimeRepo.load() }
    val allRails = PrimeRepo.rails
    // The site's rails carry their own kind in the name ("Comedy Movies",
    // "Top 10 Series in Prime", "Binge-worthy TV"). Filtering them keeps the
    // chips useful even though a rail card is just an id + artwork.
    val rails = if (filter == -1) allRails else allRails.filter { rail ->
        val n = rail.title.lowercase()
        if (filter == 0) n.contains("movie") || n.contains("film")
        else n.contains("series") || n.contains("tv") || n.contains("show")
    }.ifEmpty { allRails }
    val hero = PrimeRepo.hero

    // Resume row, built from saved positions and ordered by most recent.
    val resumeRail = AppState.progress.entries
        .sortedByDescending { it.value.updatedAt }
        .take(12)
        .mapNotNull { (id, pr) ->
            val t = PrimeRepo.byId(id) ?: PrimeRepo.titleOrStub(id)
            t.copy(
                progress = pr.fraction,
                resumeSeason = pr.season,
                resumeEpisode = pr.episode,
                kind = if (pr.season > 0) Kind.Series else t.kind,
            )
        }
    val shownRails = buildList {
        if (resumeRail.isNotEmpty()) add(Rail("Continue watching", RailStyle.Continue, resumeRail))
        addAll(rails)
    }

    LazyColumn(
        Modifier.fillMaxSize().background(SB.Bg),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 32.dp, top = 18.dp)) {
                if (browse) Text("Prime", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                else Logo()
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    PrimeChip("Movies", filter == 0) { filter = if (filter == 0) -1 else 0 }
                    PrimeChip("TV shows", filter == 1) { filter = if (filter == 1) -1 else 1 }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (rails.isEmpty() && PrimeRepo.loading) {
            item { LoadingBlock() }
        } else if (rails.isEmpty() && PrimeRepo.error != null) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 60.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Couldn't load Prime", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(PrimeRepo.error.orEmpty(), color = SB.TextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "Retry",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White)
                            .clickable { scope.launch { PrimeRepo.load(force = true) } }
                            .padding(horizontal = 26.dp, vertical = 10.dp),
                    )
                }
            }
        } else {
            if (hero.isNotEmpty()) item(key = "hero") { HeroCarousel(hero, onOpen) }
            items(shownRails, key = { it.title }) { RailView(it, onOpen, onPlay, onRestart) }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = SB.Accent)
        Spacer(Modifier.height(14.dp))
        Text("Loading Prime…", color = SB.TextDim, fontSize = 14.sp)
    }
}

@Composable
fun Logo(modifier: Modifier = Modifier) {
    PrimeSmile(width = 70.dp, modifier = modifier)
}

/** Category chip under the Prime smile, as in the Prime Video home header. */
@Composable
private fun PrimeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.Black else Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White else Color(0xFF0B1218))
            .border(1.dp, if (selected) Color.White else Color(0xFF56687A), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun HeroCarousel(items: List<Title>, onOpen: (String) -> Unit) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    LaunchedEffect(pager) {
        while (true) {
            delay(6000)
            if (!pager.isScrollInProgress && items.size > 1) {
                pager.animateScrollToPage((pager.currentPage + 1) % items.size)
            }
        }
    }
    Column {
        HorizontalPager(state = pager, pageSpacing = 12.dp) { page ->
            val t = items[page]
            Column(Modifier.fillMaxWidth().clickable { onOpen(t.id) }) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f).padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    BannerArt(t, Modifier.fillMaxSize(), titleSize = 34.sp, logoHeight = 74)
                    if (t.tag != null) BrandMark(Modifier.align(Alignment.TopEnd).padding(14.dp), size = 14.sp, suffix = t.tag)
                }
                Spacer(Modifier.height(14.dp))
                IncludedTag(Modifier.padding(horizontal = 18.dp), size = 17)
            }
        }
        Dots(pager, items.size)
    }
}

@Composable
private fun Dots(pager: PagerState, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            val on = pager.currentPage == i
            val w by animateDpAsState(if (on) 18.dp else 8.dp, label = "dot")
            Box(
                Modifier.padding(horizontal = 3.dp).height(8.dp).width(w).clip(CircleShape)
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.35f))
            )
        }
    }
}
