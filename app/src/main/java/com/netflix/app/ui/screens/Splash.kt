package com.netflix.app.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asImageBitmap
import com.netflix.app.R
import com.netflix.app.ui.components.N_VIEW_H
import com.netflix.app.ui.components.Wordmark
import com.netflix.app.ui.theme.FxColors

/*
 * Launch splash, matched to the official Netflix app.
 *
 * Geometry was measured from native device screenshots of the official app
 * (fractions of screen width / height):
 *   wordmark   width 0.715 W, left 0.143, vertical centre 0.494 H (red)
 *   ring       centre (0.500 W, 0.630 H), outer radius 0.038 W, stroke 0.011 W (red)
 *
 * Timing was measured from a 10 fps screen recording of the official app,
 * with the animation starting 4.2 s into the recording:
 *   0.0 - 1.5 s   wordmark opens outward from the centre
 *   1.5 - 3.1 s   wordmark holds
 *   3.1 s         red ring appears
 *   5.4 s         cut to black, splash ends
 */
private const val END_MS = 5400f           // total animation length
private const val RING_AT_MS = 3100f       // ring appears
private const val WORDMARK_W = 0.715f      // of screen width
private const val WORDMARK_CY = 0.494f     // vertical centre, of screen height
private const val RING_CY = 0.630f         // of screen height
private const val RING_OUTER_W = 0.0384f   // of screen width
private const val RING_STROKE_W = 0.0105f  // of screen width

/** Visible share of the final wordmark width at each animation time (ms). */
private val WIPE_KEYS = listOf(
    0f to 0.138f,
    200f to 0.292f,
    400f to 0.292f,
    600f to 0.582f,
    700f to 0.666f,
    1100f to 0.666f,
    1200f to 0.961f,
    1400f to 0.995f,
    1500f to 1f,
)

/**
 * Monotone cubic (Fritsch-Carlson) tangents, computed once. Evaluating the curve
 * per frame must not allocate, otherwise the collector shows up as stutter.
 */
private val WIPE_X = FloatArray(WIPE_KEYS.size) { WIPE_KEYS[it].first }
private val WIPE_Y = FloatArray(WIPE_KEYS.size) { WIPE_KEYS[it].second }
private val WIPE_M: FloatArray = run {
    val n = WIPE_KEYS.size
    val d = FloatArray(n - 1) { (WIPE_Y[it + 1] - WIPE_Y[it]) / (WIPE_X[it + 1] - WIPE_X[it]) }
    val m = FloatArray(n)
    m[0] = d[0]
    m[n - 1] = d[n - 2]
    for (i in 1 until n - 1) {
        m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
    }
    for (i in 0 until n - 1) {
        if (d[i] == 0f) {
            m[i] = 0f
            m[i + 1] = 0f
        } else {
            val a = m[i] / d[i]
            val b = m[i + 1] / d[i]
            val h = a * a + b * b
            if (h > 9f) {
                val t = 3f / kotlin.math.sqrt(h)
                m[i] = t * a * d[i]
                m[i + 1] = t * b * d[i]
            }
        }
    }
    m
}

private fun wipeShare(ms: Float): Float {
    val n = WIPE_X.size
    if (ms <= WIPE_X[0]) return WIPE_Y[0]
    if (ms >= WIPE_X[n - 1]) return 1f
    var i = 0
    while (i < n - 2 && ms > WIPE_X[i + 1]) i++
    val h = WIPE_X[i + 1] - WIPE_X[i]
    val t = ((ms - WIPE_X[i]) / h).coerceIn(0f, 1f)
    val t2 = t * t
    val t3 = t2 * t
    val h00 = 2f * t3 - 3f * t2 + 1f
    val h10 = t3 - 2f * t2 + t
    val h01 = -2f * t3 + 3f * t2
    val h11 = t3 - t2
    return h00 * WIPE_Y[i] + h10 * h * WIPE_M[i] + h01 * WIPE_Y[i + 1] + h11 * h * WIPE_M[i + 1]
}

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val hold = LocalActivity.current?.intent?.getFloatExtra("hold_splash", -1f) ?: -1f
    val elapsedMs = remember { mutableFloatStateOf(if (hold in 0f..1f) hold * END_MS else 0f) }
    // Decoded during composition, before the clock is anchored, so the first
    // animation frame never waits on the bitmap.
    val context = androidx.compose.ui.platform.LocalContext.current
    val wordmark = remember {
        // The wordmark is a vector; rasterise it once during composition so the
        // animation never pays for a drawable inflation mid-reveal.
        val d = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_netflix_wordmark)!!
        val dw = d.intrinsicWidth.takeIf { it > 0 } ?: 1024
        val dh = d.intrinsicHeight.takeIf { it > 0 } ?: 277
        val bmp = android.graphics.Bitmap.createBitmap(dw, dh, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, dw, dh)
        d.draw(canvas)
        bmp.asImageBitmap()
    }

    // Anchor to the first presented frame: a slow first draw must not skip a
    // slice of the reveal.
    LaunchedEffect(Unit) {
        if (hold in 0f..1f) return@LaunchedEffect
        var startNs = 0L
        withFrameNanos { startNs = it }
        while (true) {
            var nowNs = 0L
            withFrameNanos { nowNs = it }
            elapsedMs.floatValue = ((nowNs - startNs) / 1_000_000f).coerceAtMost(END_MS)
            if (elapsedMs.floatValue >= END_MS) break
        }
        onDone()
    }

    // Everything is drawn in one canvas and the clock is read in the draw phase,
    // so each frame invalidates the draw only - no recomposition, no allocation.
    Canvas(Modifier.fillMaxSize().background(Color.Black)) {
        val ms = elapsedMs.floatValue
        val w = size.width
        val h = size.height
        val fullW = w * WORDMARK_W
        val fullH = fullW / (1024f / N_VIEW_H)
        val left = (w - fullW) / 2f
        val top = h * WORDMARK_CY - fullH / 2f
        val win = w * WORDMARK_W * wipeShare(ms)
        clipRect(
            left = (w - win) / 2f,
            top = 0f,
            right = (w + win) / 2f,
            bottom = h,
        ) {
            drawImage(
                image = wordmark,
                srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                srcSize = androidx.compose.ui.unit.IntSize(wordmark.width, wordmark.height),
                dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(fullW.toInt(), fullH.toInt()),
            )
        }
        if (ms >= RING_AT_MS) {
            val ringIn = ((ms - RING_AT_MS) / 180f).coerceIn(0f, 1f)
            val stroke = w * RING_STROKE_W
            val outer = w * RING_OUTER_W
            drawCircle(
                color = FxColors.Red,
                radius = outer - stroke / 2f,
                center = Offset(w / 2f, h * RING_CY),
                alpha = ringIn,
                style = Stroke(width = stroke * (0.9f + 0.1f * ringIn)),
            )
        }
    }
}
