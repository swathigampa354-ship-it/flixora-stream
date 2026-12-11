package com.netflix.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class BottomSection { HOME, SEARCH, MY }

/**
 * The floating Netflix navigation pill: Home, Search, My Netflix.
 * The pill hugs its three tabs instead of stretching across the screen, so the
 * spacing stays dense like the official bar; the selected tab gets a rounded
 * highlight that wraps its icon and label.
 */
@Composable
fun NetflixBottomBar(
    selected: BottomSection,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onMy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val itemWidth = androidx.compose.runtime.remember(measurer, density) {
        val widest = listOf("Home", "Search", "My Netflix").maxOf { label ->
            measurer.measure(
                text = androidx.compose.ui.text.AnnotatedString(label),
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            ).size.width
        }
        with(density) { widest.toDp() } + 32.dp
    }

    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            Modifier
                .wrapContentWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xF2202020))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomItem(itemWidth, "Home", selected == BottomSection.HOME, onHome) {
                Icon(
                    AppIcons.Home, null,
                    tint = if (selected == BottomSection.HOME) Color.White else InactiveTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            BottomItem(itemWidth, "Search", selected == BottomSection.SEARCH, onSearch) {
                Icon(
                    AppIcons.Search, null,
                    tint = if (selected == BottomSection.SEARCH) Color.White else InactiveTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            BottomItem(itemWidth, "My Netflix", selected == BottomSection.MY, onMy) {
                NetflixProfileIcon(22.dp)
            }
        }
    }
}

private val InactiveTint = Color(0xFF9C9C9C)
private val HighlightColor = Color(0xFF454545)

@Composable
private fun BottomItem(
    itemWidth: Dp,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier
            .width(itemWidth)
            .clip(RoundedCornerShape(50))
            .background(if (selected) HighlightColor else Color.Transparent)
            .noRippleClick(onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon()
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = if (selected) Color.White else InactiveTint,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

/** Netflix profile smiley: blue rounded square, two eyes, one smile. */
@Composable
private fun NetflixProfileIcon(iconSize: Dp) {
    Canvas(Modifier.size(iconSize)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF1E6FE8), Color(0xFF55A2F7))),
            cornerRadius = CornerRadius(w * 0.24f),
        )
        val eye = w * 0.07f
        drawCircle(Color.White, eye, Offset(w * 0.33f, h * 0.36f))
        drawCircle(Color.White, eye, Offset(w * 0.67f, h * 0.36f))
        drawArc(
            color = Color.White,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.44f),
            size = Size(w * 0.44f, h * 0.32f),
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round),
        )
    }
}
