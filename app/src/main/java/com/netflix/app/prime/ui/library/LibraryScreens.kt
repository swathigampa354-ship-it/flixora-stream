package com.netflix.app.prime.ui.library

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Catalog
import com.netflix.app.prime.data.PrimeRepo
import com.netflix.app.prime.data.DlStatus
import com.netflix.app.prime.ui.components.DownloadIndicator
import com.netflix.app.prime.ui.components.LandscapeCard
import com.netflix.app.prime.ui.components.PosterArt
import com.netflix.app.prime.ui.components.dlDetail
import com.netflix.app.prime.ui.theme.SB

@Composable
fun DownloadsScreen(onPlay: (String, Int, Int) -> Unit, onBrowse: () -> Unit) {
    val entries = AppState.downloads.entries.sortedBy { it.key }
    Column(Modifier.fillMaxSize().background(SB.Bg).statusBarsPadding()) {
        Text("Downloads", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
        StorageBar(entries.sumOf { (it.value.sizeMb * it.value.progress).toInt() })
        if (entries.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.FileDownload, null, tint = SB.TextDim, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(12.dp))
                Text("No downloads yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Download movies and episodes to watch offline.", color = SB.TextDim, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Find something to download", color = Color.Black, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(SB.Accent).clickable(onClick = onBrowse).padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(entries, key = { it.key }) { (key, d) ->
                val parts = key.split(":")
                val t = PrimeRepo.titleOrStub(parts[0])
                val s = parts.getOrNull(1)?.toInt() ?: 0
                val e = parts.getOrNull(2)?.toInt() ?: 0
                val ep = if (s > 0) t.seasons.getOrNull(s - 1)?.episodes?.getOrNull(e - 1) else null
                var menu by remember { mutableStateOf(false) }
                val anim by animateFloatAsState(d.progress, label = "p")
                Row(
                    Modifier.fillMaxWidth().animateContentSize()
                        .clickable {
                            if (d.status == DlStatus.Done) onPlay(t.id, s, e) else AppState.onDownloadTap(key)
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(5.dp))) {
                        PosterArt(t, Modifier.fillMaxSize(), titleSize = 11.sp, seed = e)
                        if (d.status == DlStatus.Done) {
                            Box(Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White)
                            }
                        } else {
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
                                Box(Modifier.fillMaxWidth(anim).height(3.dp).background(if (d.status == DlStatus.Paused) SB.TextDim else SB.Accent))
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (ep != null) Text("S$s E$e · ${ep.title}", color = SB.TextDim, fontSize = 12.sp, maxLines = 1)
                        Text(
                            dlDetail(d),
                            color = if (d.status == DlStatus.Downloading) SB.Accent else SB.TextDim,
                            fontSize = 12.sp,
                        )
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable {
                        if (d.status == DlStatus.Done) menu = true else AppState.onDownloadTap(key)
                    }, contentAlignment = Alignment.Center) {
                        DownloadIndicator(d, 26.dp)
                    }
                    Box {
                        Icon(Icons.Filled.MoreVert, "More", tint = SB.TextDim, modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(6.dp))
                        DropdownMenu(menu, { menu = false }, containerColor = SB.Surface2) {
                            if (d.status == DlStatus.Done) {
                                DropdownMenuItem(text = { Text("Play", color = Color.White) }, onClick = { menu = false; onPlay(t.id, s, e) })
                            } else if (d.status == DlStatus.Paused) {
                                DropdownMenuItem(text = { Text("Resume download", color = Color.White) }, onClick = { menu = false; AppState.resume(key) })
                            } else {
                                DropdownMenuItem(text = { Text("Pause download", color = Color.White) }, onClick = { menu = false; AppState.pause(key) })
                            }
                            DropdownMenuItem(
                                text = { Text(if (d.status == DlStatus.Done) "Delete download" else "Cancel download", color = Color.White) },
                                onClick = { menu = false; AppState.delete(key) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageBar(usedMb: Int) {
    val total = 64_000f
    val other = 21_500f
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(SB.Surface2)) {
            Box(Modifier.weight(other / total).height(6.dp).background(SB.TextDim))
            if (usedMb > 0) Box(Modifier.weight(usedMb / total).height(6.dp).background(SB.Accent))
            Box(Modifier.weight((total - other - usedMb).coerceAtLeast(1f) / total).height(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Prime %.1f GB · Free %.1f GB".format(usedMb / 1000f, (total - other - usedMb) / 1000f),
            color = SB.TextDim, fontSize = 12.sp,
        )
    }
}

