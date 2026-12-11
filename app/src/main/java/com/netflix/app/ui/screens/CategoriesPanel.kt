package com.netflix.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Netflix "Categories" panel: a dimmed scrim on the left, and on the right a
 * full-height list starting with "Available for Download", then every genre.
 */
@Composable
fun CategoriesDialog(
    genres: List<String>,
    onDismiss: () -> Unit,
    onDownloads: () -> Unit,
    onPick: (String) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.weight(0.28f).fillMaxHeight()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onDismiss),
            )
            Column(
                Modifier.weight(0.72f).fillMaxHeight()
                    .background(Color(0xFF232323))
                    .statusBarsPadding(),
            ) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        CategoryRow("Available for Download", onDownloads)
                    }
                    items(genres) { g ->
                        CategoryRow(g) { onPick(g) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Normal,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 18.dp),
    )
}
