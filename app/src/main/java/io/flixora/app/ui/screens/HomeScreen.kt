package io.flixora.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.flixora.app.data.AppState
import io.flixora.app.data.Catalogue
import io.flixora.app.data.Row
import io.flixora.app.data.RowStyle
import io.flixora.app.data.Title
import io.flixora.app.data.TitleType
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.*
import io.flixora.app.ui.theme.FxColors
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(nav: Nav, filter: TitleType? = null, genre: String? = null, onBack: (() -> Unit)? = null) {
    val listState = rememberLazyListState()
    var showCategories by remember { mutableStateOf(false) }
    var cwSheet by remember { mutableStateOf<io.flixora.app.data.Title?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        Catalogue.home()
        Unit
    }

    fun inGenre(t: Title, g: String): Boolean =
        if (g.equals("Anime", true)) Catalogue.isAnime(t) else g in t.genres

    val baseRows = Catalogue.rows.mapNotNull { row ->
        if (row.style == RowStyle.CONTINUE) {
            if (filter != null || genre != null) null else row
        } else {
            val items = row.items
                .filter { t -> (filter == null || t.type == filter) && (genre == null || inGenre(t, genre)) }
                .distinctBy { it.id }
            if (items.isEmpty()) null else row.copy(items = items)
        }
    }

    // Curated rails take priority in this order, so the strongest rails keep
    // their titles when the page is de-duplicated.
    fun rank(title: String): Int = when {
        title.startsWith("Top 10", true) -> 0
        title.startsWith("Popular", true) -> 1
        title.startsWith("New", true) -> 2
        title.startsWith("Top Searches", true) -> 3
        title.startsWith("Trending", true) -> 4
        else -> 5
    }
    // The website's home keeps its own running order; the API feed is ranked.
    val ordered = if (Catalogue.fromWebHome) baseRows else baseRows.sortedBy { row ->
        if (row.style == RowStyle.CONTINUE) -1 else rank(row.title)
    }

    // Every title appears once on the page: the first rail that has it keeps it.
    val seenIds = HashSet<String>()
    val deduped = if (Catalogue.fromWebHome) ordered.mapNotNull { row ->
        // The site repeats titles across rows on purpose; keep its rows intact.
        if (row.style == RowStyle.CONTINUE || row.items.size >= 2) row else null
    } else ordered.mapNotNull { row ->
        if (row.style == RowStyle.CONTINUE) row
        else {
            val items = row.items.filter { seenIds.add(it.id) }
            if (items.size >= 4) row.copy(items = items) else null
        }
    }

    // Extra category rails from the catalogue, for genres no rail covers yet.
    val usedTitles = deduped.map { it.title.lowercase() }.toSet()
    val categoryList = (Catalogue.genres + "Anime").distinct().sortedBy { it.lowercase() }
    val genreRows = if (filter != null || genre != null) emptyList() else categoryList
        .asSequence()
        .filter { it.isNotBlank() && it.lowercase() !in usedTitles }
        .mapNotNull { g ->
            val source = if (g.equals("Anime", true)) {
                (Catalogue.catalog + Catalogue.animeSeeds).distinctBy { it.id }
            } else {
                Catalogue.catalog
            }
            val items = source
                .asSequence()
                .filter { inGenre(it, g) }
                .distinctBy { it.id }
                .filter { seenIds.add(it.id) }
                .take(20)
                .toList()
            if (items.size >= 4) Row(g, items, RowStyle.POSTER) else null
        }
        .take(8)
        .toList()

    val rows = if (genre?.equals("Anime", true) == true) {
        val animeItems = (Catalogue.catalog + Catalogue.animeSeeds)
            .distinctBy { it.id }
            .filter { (filter == null || it.type == filter) && Catalogue.isAnime(it) }
        listOf(Row("Anime", animeItems, RowStyle.POSTER))
    } else {
        deduped + genreRows
    }
    val hero = rows.firstOrNull { it.style != RowStyle.CONTINUE }?.items?.firstOrNull()

    var chipsVisible by remember { mutableStateOf(true) }
    var lastIndex by remember { mutableIntStateOf(0) }
    var lastOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }.collect { (i, o) ->
            val down = i > lastIndex || (i == lastIndex && o > lastOffset + 8)
            val up = i < lastIndex || (i == lastIndex && o < lastOffset - 8)
            if (down) chipsVisible = false else if (up || (i == 0 && o == 0)) chipsVisible = true
            lastIndex = i
            lastOffset = o
        }
    }

    if (onBack != null) BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        if (hero == null) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                val loadingNow = Catalogue.loading.value || !Catalogue.loaded.value
                val filtered = filter != null || genre != null
                when {
                    Catalogue.error.value != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Couldn't reach the catalogue", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            Catalogue.error.value.orEmpty(),
                            color = FxColors.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp),
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Retry",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                                    .clickable { scope.launch { Catalogue.home(refresh = true) } }
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Backend settings",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF2A2A2A))
                                    .clickable { nav.backend() }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                    loadingNow -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = FxColors.Red)
                        Spacer(Modifier.height(14.dp))
                        Text("Loading catalogue…", color = FxColors.TextSecondary, fontSize = 14.sp)
                    }
                    filtered -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No titles in this category.", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("Try another genre or go back.", color = FxColors.TextSecondary, fontSize = 13.sp)
                        if (onBack != null) {
                            Spacer(Modifier.height(18.dp))
                            Text(
                                "Back",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                                    .clickable { onBack() }.padding(horizontal = 28.dp, vertical = 10.dp),
                            )
                        }
                    }
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing to watch right now.", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Retry",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                                    .clickable { scope.launch { Catalogue.home(refresh = true) } }
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Backend settings",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF2A2A2A))
                                    .clickable { nav.backend() }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
            TopBar(
                filter = filter, genre = genre, onBack = onBack, nav = nav,
                chipsVisible = chipsVisible, onCategories = { showCategories = true },
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 110.dp),
            ) {
                item {
                    Column {
                        Spacer(Modifier.statusBarsPadding().height(148.dp))
                        HeroCard(hero, nav)
                    }
                }
                items(rows, key = { it.title }) { row ->
                    when (row.style) {
                        RowStyle.CONTINUE -> {
                            val cw = AppState.continueWatching()
                            if (cw.isNotEmpty()) {
                                SectionHeader(row.title)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(cw, key = { it.title.id }) { item ->
                                        ContinueCard(item, { nav.play(item.title.id) }, { nav.detail(item.title.id) }, onMore = { cwSheet = item.title })
                                    }
                                }
                            }
                        }
                        RowStyle.TOP10 -> {
                            SectionHeader(row.title)
                            LazyRow(
                                contentPadding = PaddingValues(start = 0.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(row.items, key = { it.id }) { item -> Top10Card(item) { nav.detail(item.id) } }
                            }
                        }
                        RowStyle.LARGE -> {
                            SectionHeader(row.title)
                            PosterRow(row.items, width = 150.dp) { nav.detail(it.id) }
                        }
                        RowStyle.POSTER -> {
                            SectionHeader(row.title)
                            PosterRow(row.items) { nav.detail(it.id) }
                        }
                    }
                }
            }

            TopBar(
                filter = filter, genre = genre, onBack = onBack, nav = nav,
                chipsVisible = chipsVisible, onCategories = { showCategories = true },
            )
        }
    }

    cwSheet?.let { title ->
        ContinueWatchingSheet(
            title = title.name,
            onDismiss = { cwSheet = null },
            onDetails = { cwSheet = null; nav.detail(title.id) },
            onDownload = { cwSheet = null; nav.detail(title.id, download = true) },
            onNotForMe = {
                io.flixora.app.data.AppState.rate(title.id, -1)
                io.flixora.app.data.AppState.clearProgress(title.id)
                cwSheet = null
            },
            onLike = { io.flixora.app.data.AppState.rate(title.id, 1); cwSheet = null },
            onLove = { io.flixora.app.data.AppState.rate(title.id, 2); cwSheet = null },
            onRemove = { io.flixora.app.data.AppState.clearProgress(title.id); cwSheet = null },
        )
    }

    if (showCategories) {
        CategoriesDialog(
            categoryList,
            onDismiss = { showCategories = false },
            onDownloads = { showCategories = false; nav.downloads() },
        ) { g ->
            showCategories = false
            nav.browse(if (filter == TitleType.MOVIE) "movies" else if (filter == TitleType.SERIES) "tv" else "all", g)
        }
    }
}

@Composable
private fun TopBar(
    filter: TitleType?,
    genre: String?,
    onBack: (() -> Unit)?,
    nav: Nav,
    chipsVisible: Boolean,
    onCategories: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Icon(
                    AppIcons.Back, "Back", tint = Color.White,
                    modifier = Modifier.size(40.dp).clickable { onBack() }.padding(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    genre ?: if (filter == TitleType.MOVIE) "Movies" else "Shows",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            } else {
                NMark(height = 28.dp)
                Spacer(Modifier.width(10.dp))
                Text("Home", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            if (onBack != null) {
                Icon(AppIcons.Cast, "Cast", tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(22.dp))
            }
            Icon(AppIcons.Download, "Downloads", tint = Color.White, modifier = Modifier.size(26.dp).clickable { nav.downloads() })
            Spacer(Modifier.width(22.dp))
            Icon(AppIcons.Bell, "Notifications", tint = Color.White, modifier = Modifier.size(26.dp))
        }
        AnimatedVisibility(chipsVisible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    Chip(if (filter == TitleType.MOVIE) "Movies" else "Shows", selected = true) {}
                    if (genre != null) Chip(genre, selected = true) {}
                    Chip("All Categories", trailing = true) { onCategories() }
                } else {
                    Chip("Shows") { nav.browse("tv") }
                    Chip("Movies") { nav.browse("movies") }
                    Chip("Holidays") { nav.browse("all", "Family") }
                    Chip("New & Hot") { nav.newHot() }
                    Chip("Categories", trailing = true) { onCategories() }
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, trailing: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xFF4D4D4D) else Color(0xFF2B2B2B))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (trailing) Icon(AppIcons.ChevronDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun HeroCard(t: Title, nav: Nav) {
    val inList = t.id in AppState.myList
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(0.66f)
            .shadow(18.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable { nav.detail(t.id) },
    ) {
        Poster(t.poster, Modifier.fillMaxSize(), 0.dp)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.94f)),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            if (t.top10Rank != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Top10Badge()
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "#${t.top10Rank} in ${if (t.type == TitleType.SERIES) "Shows" else "Movies"} Today",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(6.dp)).background(Color.White)
                    .clickable { nav.play(t.id) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Play, null, tint = Color.Black, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (t.type == TitleType.MOVIE) "Play Movie" else "Play",
                    color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF2A2A2A).copy(alpha = 0.9f))
                    .clickable { AppState.toggleMyList(t.id) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (inList) AppIcons.Check else AppIcons.Add, null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("My List", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BrowseScreen(kind: String, genre: String, nav: Nav) {
    val filter = when (kind) {
        "movies" -> TitleType.MOVIE
        "tv" -> TitleType.SERIES
        else -> null
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HomeScreen(nav, filter, genre.takeIf { it != "all" }, onBack = { nav.back() })
    }
}
