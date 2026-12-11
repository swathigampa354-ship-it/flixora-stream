package com.netflix.app.prime.ui.search

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.Catalog
import com.netflix.app.prime.data.PrimeRepo
import kotlinx.coroutines.delay
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.components.PortraitCard
import com.netflix.app.prime.ui.components.PosterArt
import com.netflix.app.prime.ui.theme.SB

@Composable
fun SearchScreen(onOpen: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var browse by rememberSaveable { mutableStateOf<String?>(null) } // collection or genre name
    var results by remember { mutableStateOf<List<Title>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { PrimeRepo.load() }
    LaunchedEffect(q) {
        val query = q.trim()
        if (query.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(350)
        results = runCatching { PrimeRepo.search(query) }.getOrDefault(emptyList())
        searching = false
    }

    browse?.let { name ->
        BackHandler { browse = null }
        val list = PrimeRepo.rails.firstOrNull { it.title == name }?.items.orEmpty()
        BrowseGrid(name, list, onBack = { browse = null }, onOpen = onOpen)
        return
    }

    LazyColumn(Modifier.fillMaxSize().background(SB.Bg).statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text("Search", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 18.dp, top = 20.dp))
        }
        item {
            Row(
                Modifier.padding(18.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF242C36))
                    .border(1.dp, SB.Outline, RoundedCornerShape(6.dp)).padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, null, tint = SB.Header, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("Search by actor, title..", color = SB.TextDim, fontSize = 18.sp)
                    BasicTextField(
                        q, { q = it }, singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 18.sp), cursorBrush = SolidColor(SB.Accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Icon(
                    if (q.isEmpty()) Icons.Filled.Mic else Icons.Filled.Close, null, tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable { q = "" }.size(26.dp),
                )
            }
        }
        if (q.isNotBlank()) {
            if (searching) item {
                Text("Searching?", color = SB.TextDim, fontSize = 16.sp, modifier = Modifier.padding(18.dp))
            } else if (results.isEmpty()) item { Text("No results for \"$q\"", color = SB.TextDim, fontSize = 16.sp, modifier = Modifier.padding(18.dp)) }
            items(results, key = { it.id }) { t -> ResultRow(t) { onOpen(t.id) } }
            return@LazyColumn
        }
        item { SectionTitle("More to explore") }
        items(PrimeRepo.rails.map { it.title }) { name ->
            Column(Modifier.fillMaxWidth().clickable { browse = name }.padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = SB.Header)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(SB.Surface2))
            }
        }
        item { Spacer(Modifier.height(20.dp)); SectionTitle("Genres") }
        items(PrimeRepo.rails.drop(3).map { it.title }.chunked(2)) { pair ->
            Row(Modifier.padding(horizontal = 18.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { name ->
                    Box(
                        Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(4.dp)).background(SB.Surface)
                            .clickable { browse = name }.padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(name, color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, lineHeight = 22.sp) }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 8.dp))
}

@Composable
private fun ResultRow(t: Title, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PosterArt(t, Modifier.width(150.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)), titleSize = 14.sp, brand = false)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("${t.year} · ${t.durationLabel}", color = SB.TextDim, fontSize = 13.sp)
            Text(t.genres.joinToString(" · "), color = SB.TextDim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun BrowseGrid(title: String, list: List<Title>, onBack: () -> Unit, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().background(SB.Bg).statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(6.dp).size(34.dp),
                )
                Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (list.isEmpty()) item { Text("Nothing here yet.", color = SB.TextDim, modifier = Modifier.padding(18.dp)) }
        items(list.chunked(3)) { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> Box(Modifier.weight(1f)) { PortraitCard(t, width = 400.dp) { onOpen(t.id) } } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
