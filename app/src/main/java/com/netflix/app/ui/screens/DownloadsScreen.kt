package com.netflix.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import com.netflix.app.data.AppState
import com.netflix.app.data.DownloadMeta
import com.netflix.app.data.OfflineDownloads
import com.netflix.app.data.Repository
import com.netflix.app.ui.Nav
import com.netflix.app.ui.components.AppIcons
import com.netflix.app.ui.components.Poster
import com.netflix.app.ui.theme.FxColors

@OptIn(UnstableApi::class)
@Composable
fun DownloadsScreen(nav: Nav) {
    BackHandler { nav.back() }
    LaunchedEffect(Unit) {
        while (true) {
            OfflineDownloads.refresh()
            kotlinx.coroutines.delay(1_000)
        }
    }

    val profileId = AppState.profile.value?.id ?: Repository.profiles.firstOrNull()?.id.orEmpty()
    val items = OfflineDownloads.downloads.values.filter { download ->
        val owner = DownloadMeta.from(download.request.data.toString(Charsets.UTF_8))?.profileId
        if (owner.isNullOrBlank()) profileId == Repository.profiles.firstOrNull()?.id else owner == profileId
    }.sortedByDescending { it.startTimeMs }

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
            Text("Downloads", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }

        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(AppIcons.Download, null, tint = FxColors.TextMuted, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(12.dp))
                Text("No downloads yet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tap Download while a title is playing, choose audio and subtitles, and it will be saved here.",
                    color = FxColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 36.dp),
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
            ) {
                items(items, key = { it.request.id }) { download -> DownloadRow(download, nav) }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun DownloadRow(download: Download, nav: Nav) {
    val meta = DownloadMeta.from(download.request.data.toString(Charsets.UTF_8))
    val completed = download.state == Download.STATE_COMPLETED
    val percent = download.percentDownloaded
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = completed) { nav.offline(download.request.id) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Box(Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp))) {
            Poster(meta?.poster.orEmpty(), Modifier.fillMaxSize(), 4.dp)
            if (completed) {
                Box(
                    Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Play, "Play", tint = Color.White, modifier = Modifier.size(24.dp)) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                meta?.title ?: "Untitled",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!meta?.episode.isNullOrBlank()) {
                Text(meta.episode, color = FxColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val tracks = listOfNotNull(
                meta?.resolution?.takeIf { it.isNotBlank() },
                meta?.audio?.takeIf { it.isNotBlank() }?.let { "Audio: $it" },
                meta?.subtitle?.takeIf { it.isNotBlank() }?.let { "Subs: $it" },
            ).joinToString("  ·  ")
            if (tracks.isNotBlank()) {
                Text(tracks, color = FxColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            if (completed) {
                Text(
                    "Downloaded · ${formatBytes(if (download.contentLength > 0) download.contentLength else download.bytesDownloaded)}",
                    color = FxColors.Green,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            } else {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF4D4D4D))) {
                    val fraction = if (percent >= 0f) (percent / 100f).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(FxColors.Red))
                }
                Spacer(Modifier.height(4.dp))
                Text(statusText(download, percent), color = FxColors.TextSecondary, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            AppIcons.Delete,
            "Delete download",
            tint = FxColors.TextSecondary,
            modifier = Modifier.size(40.dp).clickable { OfflineDownloads.delete(download.request.id) }.padding(10.dp),
        )
    }
}

@OptIn(UnstableApi::class)
private fun statusText(download: Download, percent: Float): String = when (download.state) {
    Download.STATE_QUEUED -> "Queued"
    Download.STATE_DOWNLOADING -> if (percent >= 0f) "Downloading ${percent.toInt()}%" else "Downloading…"
    Download.STATE_STOPPED -> "Paused"
    Download.STATE_FAILED -> "Failed"
    Download.STATE_REMOVING -> "Removing…"
    else -> "Preparing…"
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes >= (1L shl 30) -> "%.1f GB".format(bytes / (1L shl 30).toFloat())
    else -> "%.0f MB".format(bytes / (1L shl 20).toFloat())
}
