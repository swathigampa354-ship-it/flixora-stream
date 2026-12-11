package com.netflix.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.data.Repository
import com.netflix.app.data.RowStyle
import com.netflix.app.data.Title
import com.netflix.app.ui.Nav
import com.netflix.app.ui.components.AppIcons
import com.netflix.app.ui.components.PosterCard
import com.netflix.app.ui.theme.FxColors

/** New & Hot: titles from the feed's new, trending and top-10 rows. */
@Composable
fun NewHotScreen(nav: Nav) {
    BackHandler { nav.back() }
    LaunchedEffect(Unit) { Repository.loadHome() }

    val items: List<Title> = Repository.rows
        .filter {
            it.style != RowStyle.CONTINUE &&
                (it.title.contains("New", true) || it.title.contains("Trending", true) || it.title.contains("Top 10", true))
        }
        .flatMap { it.items }
        .distinctBy { it.id }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                AppIcons.Back, "Back", tint = Color.White,
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { nav.back() }.padding(8.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("New & Hot", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing new or hot right now.", color = FxColors.TextSecondary, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.id }) { t -> PosterCard(t, 200.dp) { nav.detail(t.id) } }
            }
        }
    }
}
