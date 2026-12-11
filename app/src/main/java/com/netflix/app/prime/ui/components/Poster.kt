package com.netflix.app.prime.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.Title
import com.netflix.app.prime.ui.theme.SB

enum class TitlePos { BottomCenter, CenterStart }


/** White corner label, e.g. TRENDING / NEW SEASON. */
@Composable
fun CornerTag(text: String, modifier: Modifier = Modifier, size: TextUnit = 11.sp) {
    Text(
        text, color = Color.Black, fontSize = size, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.3.sp,
        modifier = modifier.clip(RoundedCornerShape(bottomStart = 6.dp, topEnd = 6.dp)).background(Color.White)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Stylised "title treatment" text drawn over artwork. */
@Composable
fun TitleTreatment(t: Title, size: TextUnit, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    val serif = t.motif % 2 == 0
    Text(
        t.name.uppercase(),
        color = if (serif) Color(0xFFF3E3B5) else Color.White,
        textAlign = align,
        style = TextStyle(
            fontSize = size,
            fontFamily = com.netflix.app.ui.theme.AppFont,
            fontWeight = FontWeight.Black,
            lineHeight = size * 1.0f,
            letterSpacing = if (serif) 0.5.sp else (-0.5).sp,
            shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 3f), 10f),
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Wide artwork for headers and the hero carousel: the site's backdrop + logo PNG. */
@Composable
fun BannerArt(
    t: Title,
    modifier: Modifier = Modifier,
    titleSize: TextUnit = 32.sp,
    logoHeight: Int = 78,
) {
    Box(modifier.background(Color.Black)) {
        coil.compose.AsyncImage(
            model = t.backdrop.ifBlank { t.poster },
            contentDescription = t.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        if (t.logo.isNotBlank()) {
            coil.compose.AsyncImage(
                model = t.logo,
                contentDescription = t.name,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = 20.dp, end = 96.dp, bottom = 16.dp)
                    .fillMaxWidth(0.68f)
                    .height(logoHeight.dp),
            )
        } else if (t.name.isNotBlank()) {
            Text(
                t.name.uppercase(), color = Color.White, fontSize = titleSize, fontWeight = FontWeight.Black,
                lineHeight = titleSize, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 96.dp, bottom = 18.dp),
            )
        }
    }
}

/** Generated placeholder artwork: gradient + geometric motif + title. No external images. */
@Composable
fun PosterArt(
    t: Title,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    titleSize: TextUnit = 18.sp,
    seed: Int = 0,
    tag: String? = null,
    brand: Boolean = true,
    titlePos: TitlePos = TitlePos.BottomCenter,
) {
    val c1 = Color(t.c1)
    val c2 = Color(t.c2)
    Box(modifier.background(Brush.linearGradient(listOf(c1, c2)))) {
        if (t.poster.isNotBlank()) {
            coil.compose.AsyncImage(
                model = t.poster,
                contentDescription = t.name,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Canvas(Modifier.matchParentSize()) { drawMotif((t.motif + seed) % 6) }
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))
            )
        )
        if (showTitle && t.poster.isBlank()) {
            when (titlePos) {
                TitlePos.BottomCenter -> TitleTreatment(
                    t, titleSize, Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 26.dp),
                )
                TitlePos.CenterStart -> TitleTreatment(
                    t, titleSize, Modifier.align(Alignment.CenterStart).padding(start = 12.dp, end = 40.dp), TextAlign.Start,
                )
            }
        }
        if (brand) BrandMark(Modifier.align(Alignment.BottomEnd).padding(7.dp), size = 12.sp)
        if (tag != null) CornerTag(tag, Modifier.align(Alignment.TopEnd))
    }
}

private fun DrawScope.drawMotif(m: Int) {
    val w = size.width
    val h = size.height
    val light = Color.White
    when (m) {
        0 -> {
            val c = Offset(w * 0.7f, h * 0.42f)
            drawCircle(
                Brush.radialGradient(listOf(light.copy(alpha = 0.55f), Color.Transparent), center = c, radius = h * 0.5f),
                radius = h * 0.5f, center = c,
            )
            for (i in 0 until 6) {
                val y = h * 0.6f + i * h * 0.065f
                drawLine(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Offset(w, y), strokeWidth = h * 0.016f)
            }
        }
        1 -> {
            var x = -h
            while (x < w) {
                drawLine(light.copy(alpha = 0.08f), Offset(x, h), Offset(x + h, 0f), strokeWidth = w * 0.04f)
                x += w * 0.12f
            }
        }
        2 -> {
            val c = Offset(w * 0.28f, h * 0.3f)
            for (i in 1..8) {
                drawCircle(light.copy(alpha = 0.10f), radius = h * 0.12f * i, center = c, style = Stroke(width = 2.dp.toPx()))
            }
        }
        3 -> {
            drawCircle(light.copy(alpha = 0.35f), radius = h * 0.09f, center = Offset(w * 0.8f, h * 0.22f))
            val p = Path().apply {
                moveTo(0f, h); lineTo(w * 0.3f, h * 0.45f); lineTo(w * 0.5f, h * 0.7f)
                lineTo(w * 0.72f, h * 0.35f); lineTo(w, h * 0.8f); lineTo(w, h); close()
            }
            drawPath(p, Color.Black.copy(alpha = 0.35f))
        }
        4 -> {
            val step = w / 14f
            var x = step / 2
            while (x < w) {
                var y = step / 2
                while (y < h) {
                    drawCircle(light.copy(alpha = 0.10f), radius = step * 0.12f, center = Offset(x, y))
                    y += step
                }
                x += step
            }
            drawCircle(light.copy(alpha = 0.12f), radius = h * 0.35f, center = Offset(w * 0.25f, h * 0.75f))
        }
        else -> {
            val n = 12
            val bw = w / n
            for (i in 0 until n) {
                val bh = h * (0.2f + ((i * 37 % 11) / 11f) * 0.45f)
                drawRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(i * bw, h - bh), size = Size(bw * 0.92f, bh))
            }
        }
    }
}
