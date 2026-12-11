package com.netflix.app.prime.ui.library

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Catalog
import com.netflix.app.prime.data.PrimeRepo
import com.netflix.app.prime.ui.components.PortraitCard
import com.netflix.app.prime.ui.theme.SB
import kotlin.math.sin
import kotlin.random.Random

/** Fictional leagues for the Favorites picker. */
private val dummyLeagues = listOf(
    "Metro Cricket League", "Coastal Football Cup", "National Kabaddi Series",
    "City Basketball Association", "Island Hockey League", "Riverside Tennis Open",
)

@Composable
fun ProfileAvatar(size: Dp = 46.dp, name: String = AppState.profileName) {
    val colors = when (name) {
        "Kids" -> listOf(Color(0xFFFFC94A), Color(0xFFE0703A))
        "Family" -> listOf(Color(0xFF8E5CF0), Color(0xFF3E7BFA))
        else -> listOf(Color(0xFF7FD6F2), SB.Accent, Color(0xFF0B5E78))
    }
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(colors)), contentAlignment = Alignment.BottomCenter) {
        Icon(Icons.Filled.Person, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(size * 0.9f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyStuffScreen(onOpen: (String) -> Unit, onSettings: () -> Unit, onBrowse: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var profilesOpen by remember { mutableStateOf(false) }
    var leaguesOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(SB.Bg)) {
        Starfield(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { profilesOpen = true }.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar()
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(AppState.profileName, color = Color.White, fontSize = 19.sp)
                        Text("Switch profiles", color = SB.TextDim, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Filled.Settings, "Settings", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onSettings).padding(8.dp).size(32.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            UnderlineTabs(listOf("Watchlist", "Purchases", "Favorites"), tab) { tab = it }

            AnimatedContent(tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "tab") { t ->
                when (t) {
                    0 -> {
                        val list = AppState.watchlist.map { PrimeRepo.titleOrStub(it) }
                        if (list.isEmpty()) EmptyState(
                            "Save now, watch later",
                            "Add movies and shows to your Watchlist and they'll be waiting here for you.",
                            "Browse titles", onBrowse,
                        ) else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { Text("${list.size} titles", color = SB.TextDim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp)) }
                            items(list.chunked(3), key = { r -> r.joinToString { it.id } }) { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { title -> Box(Modifier.weight(1f)) { PortraitCard(title, width = 400.dp) { onOpen(title.id) } } }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                    1 -> EmptyState(
                        "Buy or rent the ones you love",
                        "Anything you buy or rent shows up here, ready to play on every device.",
                    )
                    else -> if (AppState.leagues.isEmpty()) EmptyState(
                        "Follow your teams",
                        "Choose the leagues and teams you care about and we'll let you know when they're playing.",
                        "Choose leagues and teams", { leaguesOpen = true }, filled = true,
                    ) else LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        items(AppState.leagues.toList(), key = { it }) { l ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(SB.Surface2), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.SportsSoccer, null, tint = SB.Accent)
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(l, color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.Close, "Remove", tint = SB.TextDim, modifier = Modifier.clip(CircleShape).clickable { AppState.leagues.remove(l) }.padding(6.dp))
                            }
                        }
                        item {
                            Text(
                                "Edit leagues and teams", color = Color.Black, fontSize = 17.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White)
                                    .clickable { leaguesOpen = true }.padding(vertical = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (profilesOpen) ProfilesSheet { profilesOpen = false }
    if (leaguesOpen) LeaguesSheet { leaguesOpen = false }
}

@Composable
fun UnderlineTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val w = maxWidth / tabs.size
        val x by animateDpAsState(w * selected, label = "tabx")
        Column {
            Row {
                tabs.forEachIndexed { i, label ->
                    Text(
                        label,
                        color = if (i == selected) Color.White else SB.Header,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        // Custom system fonts can be much wider than Roboto; step
                        // the size down instead of breaking "Watchlist" mid-word.
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 11.sp,
                            maxFontSize = 22.sp,
                            stepSize = 1.sp,
                        ),
                        modifier = Modifier.width(w).clickable { onSelect(i) }.padding(vertical = 10.dp),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.dp).background(SB.Surface2))
                Box(Modifier.offset(x = x).width(w).height(3.dp).background(Color.White))
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String, action: String? = null, onAction: () -> Unit = {}, filled: Boolean = false) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 36.sp)
        Spacer(Modifier.height(14.dp))
        Text(body, color = if (filled) Color.White else SB.TextDim, fontSize = 17.sp, textAlign = TextAlign.Center, lineHeight = 22.sp)
        if (action != null) {
            Spacer(Modifier.height(22.dp))
            Text(
                action, color = if (filled) Color.Black else Color.White, fontSize = 18.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .then(if (filled) Modifier.background(Color.White) else Modifier.border(1.dp, SB.Outline, RoundedCornerShape(12.dp)))
                    .clickable(onClick = onAction).padding(vertical = 14.dp),
            )
        }
    }
}

/** Faint twinkling stars in the lower half of the screen. */
@Composable
private fun Starfield(modifier: Modifier) {
    val stars = remember {
        val r = Random(7)
        List(46) { Triple(Offset(0.45f + r.nextFloat() * 0.55f, 0.3f + r.nextFloat() * 0.6f), r.nextFloat() * 6.28f, 1f + r.nextFloat() * 2.5f) }
    }
    val t = rememberInfiniteTransition(label = "stars")
    val phase by t.animateFloat(0f, 6.28f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(modifier) {
        stars.forEach { (p, ph, r) ->
            val a = 0.15f + 0.35f * ((sin(phase + ph) + 1f) / 2f)
            drawCircle(Color.White.copy(alpha = a), radius = r, center = Offset(p.x * size.width, p.y * size.height))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilesSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SB.Bg) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Who's watching?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            val profiles = com.netflix.app.data.Repository.profiles
            val currentId = com.netflix.app.data.AppState.profile.value?.id
            profiles.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        com.netflix.app.data.AppState.selectProfile(p)
                        onDismiss()
                    }.padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileAvatar(44.dp, p.name)
                    Spacer(Modifier.width(16.dp))
                    Text(p.name, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (p.id == currentId) Icon(Icons.Filled.Check, null, tint = SB.Accent)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaguesSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SB.Bg) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Pick leagues and teams", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Text("All leagues here are fictional demo data.", color = SB.TextDim, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            dummyLeagues.forEach { l ->
                val on = l in AppState.leagues
                Row(
                    Modifier.fillMaxWidth().clickable { if (on) AppState.leagues.remove(l) else AppState.leagues.add(l) }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(l, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(26.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (on) SB.Accent else Color.Transparent)
                            .border(1.5.dp, if (on) SB.Accent else SB.Outline, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size(18.dp)) }
                }
            }
            Text(
                "Done", color = Color.Black, fontSize = 18.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable(onClick = onDismiss).padding(vertical = 14.dp),
            )
        }
    }
}
