package com.netflix.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.ui.components.AppIcons

/**
 * Netflix's Continue Watching overflow menu: details, download, ratings and
 * "Remove from row", opened from the three-dot button on a card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinueWatchingSheet(
    title: String,
    onDismiss: () -> Unit,
    onDetails: () -> Unit,
    onDownload: () -> Unit,
    onNotForMe: () -> Unit,
    onLike: () -> Unit,
    onLove: () -> Unit,
    onRemove: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F1F1F),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF3A3A3A)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Close, "Close", tint = Color.White, modifier = Modifier.size(22.dp)) }
            }
            SheetRow(AppIcons.Info, "Details & More", onDetails)
            SheetRow(AppIcons.Download, "Download", onDownload)
            SheetRow(AppIcons.ThumbDown, "Not For Me", onNotForMe)
            SheetRow(AppIcons.ThumbUp, "I Like it", onLike)
            SheetRow(Icons.Filled.Favorite, "Love this", onLove)
            SheetRow(AppIcons.Close, "Remove from row", onRemove)
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(25.dp))
        }
        Spacer(Modifier.width(18.dp))
        Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Normal)
    }
}
