package com.netflix.app.prime.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Kind
import com.netflix.app.prime.data.Rail
import com.netflix.app.prime.data.RailStyle
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.theme.SB

private val CardShape = RoundedCornerShape(8.dp)

@Composable
fun RailHeader(title: String, chevron: Boolean = true) {
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = SB.Header, fontSize = 20.sp, fontWeight = FontWeight.Normal)
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = SB.Header, modifier = Modifier.size(26.dp))
    }
}

@Composable
fun RailView(rail: Rail, onOpen: (String) -> Unit, onPlay: (String) -> Unit, onRestart: (String) -> Unit = onPlay) {
    val items = if (rail.style == RailStyle.Continue) rail.items.filter { it.id !in AppState.hiddenContinue } else rail.items
    if (items.isEmpty()) return
    var sheetFor by remember { mutableStateOf<Title?>(null) }
    sheetFor?.let { ContinueSheet(it, onDismiss = { sheetFor = null }, onOpen = onOpen, onPlay = onPlay, onRestart = onRestart) }
    Column(Modifier.padding(top = 24.dp)) {
        RailHeader(rail.title, chevron = rail.style != RailStyle.Continue)
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (rail.style == RailStyle.Top10) 4.dp else 8.dp),
        ) {
            itemsIndexed(items, key = { _, t -> t.id }) { i, t ->
                when (rail.style) {
                    RailStyle.Landscape -> LandscapeCard(t) { onOpen(t.id) }
                    RailStyle.Portrait -> PortraitCard(t) { onOpen(t.id) }
                    RailStyle.Top10 -> Top10Card(i + 1, t) { onOpen(t.id) }
                    RailStyle.Continue -> ContinueCard(t, onMore = { sheetFor = t }, onPlay = { onPlay(t.id) })
                }
            }
        }
    }
}

/** "✓ Included with Prime" line. */
@Composable
fun IncludedTag(modifier: Modifier = Modifier, size: Int = 15) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size((size + 3).dp).clip(CircleShape).background(SB.Accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size((size - 3).dp))
        }
        Spacer(Modifier.width(8.dp))
        Text("Included with Prime", color = Color.White, fontSize = size.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Badge + green rank line, e.g. [NEW MOVIE] #4 in India. */
@Composable
fun BadgeRankRow(t: Title, modifier: Modifier = Modifier) {
    if (t.tag == null && t.rank == null) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (t.tag != null) {
            Text(
                t.tag, color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White).padding(horizontal = 6.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        if (t.rank != null) Text(t.rank, color = SB.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LandscapeCard(t: Title, width: Dp = 220.dp, onClick: () -> Unit) {
    PosterArt(
        t,
        Modifier.width(width).aspectRatio(16f / 9f).clip(CardShape).clickable(onClick = onClick),
        titleSize = 20.sp, tag = t.tag, titlePos = TitlePos.CenterStart,
    )
}

@Composable
fun PortraitCard(t: Title, width: Dp = 128.dp, onClick: () -> Unit) {
    PosterArt(
        t,
        Modifier.width(width).aspectRatio(2f / 3f).clip(CardShape).clickable(onClick = onClick),
        titleSize = 18.sp, tag = t.tag,
    )
}

@Composable
fun Top10Card(rank: Int, t: Title, onClick: () -> Unit) {
    Row(Modifier.height(176.dp).clickable(onClick = onClick), verticalAlignment = Alignment.Bottom) {
        Text(
            "$rank",
            color = SB.Header,
            style = TextStyle(fontSize = 110.sp, fontWeight = FontWeight.Black, drawStyle = Stroke(width = 5f), letterSpacing = (-8).sp),
            modifier = Modifier.offset(y = 22.dp),
        )
        PortraitCard(t, width = 117.dp, onClick = onClick)
    }
}

@Composable
fun ContinueCard(t: Title, onMore: () -> Unit, onPlay: () -> Unit) {
    val p = t.progress ?: 0f
    val season = if (t.resumeSeason > 0) t.resumeSeason else 1
    val episode = if (t.resumeEpisode > 0) t.resumeEpisode else 1
    val epMinutes = t.seasons.firstOrNull { it.number == season }
        ?.episodes?.firstOrNull { it.number == episode }?.minutes
    val total = if (t.kind == Kind.Movie) t.minutes else (epMinutes ?: 40)
    val left = (total * (1 - p)).toInt().coerceAtLeast(0)
    Column(Modifier.width(220.dp)) {
        PosterArt(
            t, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(CardShape).clickable(onClick = onPlay),
            titleSize = 22.sp, tag = t.tag, titlePos = TitlePos.CenterStart,
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(SB.Surface2)) {
            Box(Modifier.fillMaxWidth(p).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (t.kind == Kind.Series) {
                Text("S$season E$episode", color = Color.White, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                if (left >= 60) "${left / 60}h ${left % 60}m left" else "$left min left",
                color = SB.TextDim, fontSize = 15.sp,
            )
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.MoreVert, "More options", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable(onClick = onMore).padding(4.dp))
        }
    }
}

/** Initials avatar standing in for a cast/crew photo. */
@Composable
fun PersonAvatar(name: String, size: Dp = 74.dp) {
    val h = (name.hashCode() and 0x7fffffff)
    val colors = listOf(0xFF3B4A6B, 0xFF6B3B4A, 0xFF3B6B5A, 0xFF6B5A3B, 0xFF4A3B6B, 0xFF2F5E73)
    Column(Modifier.width(size + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(colors[h % colors.size])),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString(""), color = Color.White, fontSize = (size.value * 0.32f).sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
    }
}

@Composable
fun BackFill() = Box(Modifier.fillMaxSize())
