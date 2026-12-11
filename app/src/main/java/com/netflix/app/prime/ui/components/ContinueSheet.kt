package com.netflix.app.prime.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.DlStatus
import com.netflix.app.prime.data.Kind
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.theme.SB
import kotlinx.coroutines.launch

/** Bottom sheet opened from the ⋮ button on a Continue watching card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinueSheet(
    t: Title,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onPlay: (String) -> Unit,
    onRestart: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(after: () -> Unit = {}) {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); after() }
    }
    val series = t.kind == Kind.Series
    val ep = if (series) " Episode 1" else ""

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = SB.Bg,
        scrimColor = Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp).size(44.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(SB.Outline))
        },
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Icon(
                    Icons.Filled.Close, "Close", tint = SB.Header,
                    modifier = Modifier.clip(CircleShape).clickable { close() }.padding(6.dp).size(30.dp),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(SB.Surface2))
            Text(
                t.maturity, color = Color.White, fontSize = 15.sp,
                modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp).clip(RoundedCornerShape(5.dp))
                    .background(SB.Surface2).padding(horizontal = 9.dp, vertical = 4.dp),
            )
            SheetItem(Icons.Filled.PlayArrow, "Resume$ep") { close { onPlay(t.id) } }
            SheetItem(Icons.Filled.Replay, if (series) "Watch$ep again" else "Watch again") { close { onRestart(t.id) } }

            val inList = t.id in AppState.watchlist
            SheetRow(
                icon = {
                    AnimatedContent(
                        inList,
                        transitionSpec = { scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn() togetherWith fadeOut() },
                        label = "wl",
                    ) { on -> Icon(if (on) Icons.Filled.Check else Icons.Filled.Add, null, tint = if (on) SB.Accent else SB.Header, modifier = Modifier.size(30.dp)) }
                },
                label = if (inList) "Remove from Watchlist" else "Add to Watchlist",
            ) { AppState.toggleWatchlist(t.id) }

            val key = if (series) AppState.epKey(t.id, 1, 1) else t.id
            val d = AppState.downloads[key]
            SheetRow(
                icon = { DownloadIndicator(d, 28.dp, tint = SB.Header) },
                label = when (d?.status) {
                    null -> "Download$ep"
                    DlStatus.Queued -> "Queued…"
                    DlStatus.Downloading -> "Downloading$ep · ${(d.progress * 100).toInt()}%"
                    DlStatus.Paused -> "Paused · Tap to resume"
                    DlStatus.Done -> "Downloaded$ep"
                },
            ) { if (d?.status != DlStatus.Done) AppState.onDownloadTap(key) }

            SheetItem(Icons.Outlined.Share, "Share") { Toast.makeText(ctx, "Share sheet (demo)", Toast.LENGTH_SHORT).show() }
            SheetItem(Icons.Outlined.Info, "View details") { close { onOpen(t.id) } }
            SheetItem(Icons.Outlined.Delete, "Remove from Continue watching") {
                close {
                    AppState.hideContinue(t.id)
                    Toast.makeText(ctx, "Removed from Continue watching", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
private fun SheetItem(icon: ImageVector, label: String, onClick: () -> Unit) =
    SheetRow({ Icon(icon, null, tint = SB.Header, modifier = Modifier.size(30.dp)) }, label, onClick)

@Composable
private fun SheetRow(icon: @Composable () -> Unit, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(18.dp))
        AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lbl") {
            Text(it, color = Color.White, fontSize = 19.sp)
        }
    }
}
