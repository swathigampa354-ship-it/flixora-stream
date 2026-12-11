package com.netflix.app.prime.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Amazon Prime blue. */
val PrimeBlue = Color(0xFF1399FF)

/**
 * The official Amazon smile path (from the Amazon icon SVG, smile layer only).
 * Parsed once and drawn scaled to the canvas, so it is exact at any size.
 */
private const val SMILE_PATH =
    "M221.503,210.324c-105.235,50.083 -170.545,8.18 -212.352,-17.271c-2.587,-1.604 -6.984,0.375 " +
        "-3.169,4.757c13.928,16.888 59.573,57.593 119.153,57.593c59.621,0 95.09,-32.532 " +
        "99.527,-38.207c4.407,-5.627 1.294,-8.731 -3.16,-6.872zM251.058,194.002c-2.826,-3.68 " +
        "-17.184,-4.366 -26.22,-3.256c-9.05,1.078 -22.634,6.609 -21.453,9.93c0.606,1.244 " +
        "1.843,0.686 8.06,0.127c6.234,-0.622 23.698,-2.826 27.337,1.931c3.656,4.79 " +
        "-5.57,27.608 -7.255,31.288c-1.628,3.68 0.622,4.629 3.68,2.178c3.016,-2.45 " +
        "8.476,-8.795 12.14,-17.774c3.639,-9.028 5.858,-21.622 3.71,-24.424z"

private val smilePath by lazy {
    androidx.compose.ui.graphics.vector.PathParser().parsePathString(SMILE_PATH).toPath()
}

/** The blue Prime smile, with its arrow head. */
@Composable
fun PrimeSmile(width: Dp = 46.dp, color: Color = PrimeBlue, modifier: Modifier = Modifier) {
    // Canvas matches the path's own aspect so the curve is never padded or
    // shrunk inside a taller box (that padding was the gap under the word).
    val bounds = smilePath.getBounds()
    val aspect = if (bounds.width > 0f) bounds.height / bounds.width else 0.355f
    Canvas(modifier.width(width).height(width * aspect)) {
        if (bounds.width <= 0f || bounds.height <= 0f) return@Canvas
        val scale = minOf(size.width / bounds.width, size.height / bounds.height)
        val dx = (size.width - bounds.width * scale) / 2f - bounds.left * scale
        val dy = (size.height - bounds.height * scale) / 2f - bounds.top * scale
        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawPath(smilePath, color)
        }
    }
}

/**
 * "prime" wordmark with the smile underneath. Used in the bottom bar, artwork
 * corners and the hero badge.
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: TextUnit = 11.sp,
    color: Color = Color.White,
    suffix: String? = null,
) {
    val density = LocalDensity.current
    // The real smile runs from the p to the e. Measuring the laid-out word
    // instead of guessing a ratio keeps the arrowhead under the last letter at
    // every font size (the old 1.95x estimate stopped under the m).
    var wordPx by remember(size) { mutableIntStateOf(0) }
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Start) {
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "prime",
                color = color,
                fontSize = size,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                onTextLayout = { wordPx = it.size.width },
            )
            val basePx = if (wordPx > 0) wordPx.toFloat() else with(density) { (size.toDp() * 2.35f).toPx() }
            // The smile is a touch narrower than the wordmark with its arrowhead
            // at the e, and it tucks up under the letters instead of floating.
            val smileWidth = with(density) { (basePx * 0.85f).toDp() }
            val lift = with(density) { size.toDp() * 0.14f }
            PrimeSmile(
                width = smileWidth,
                color = color,
                modifier = Modifier.offset(y = -lift),
            )
        }
        if (suffix != null) {
            Text(
                " $suffix",
                color = color,
                fontSize = size * 0.82f,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
