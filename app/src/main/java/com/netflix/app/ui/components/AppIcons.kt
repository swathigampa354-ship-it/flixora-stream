package com.netflix.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One icon vocabulary for every chrome surface, drawn to match the Netflix app
 * screenshots: thin outlined strokes with round caps, solid only for the play
 * triangle, pause bars, dropdown caret and small dots.
 * Player-only controls (replay/forward/speed/quality/episodes) keep the filled set.
 */
object AppIcons {
    val Home: ImageVector = vec("Home") {
        line { moveTo(4f, 10.5f); lineTo(12f, 3.5f); lineTo(20f, 10.5f); lineTo(20f, 19f); quadTo(20f, 20.5f, 18.5f, 20.5f); lineTo(5.5f, 20.5f); quadTo(4f, 20.5f, 4f, 19f); close() }
        line { moveTo(9.5f, 16.5f); lineTo(14.5f, 16.5f) }
    }
    val Mic: ImageVector = vec("Mic") {
        line(1.9f) {
            moveTo(12f, 3.4f)
            curveTo(10.3f, 3.4f, 9.2f, 4.6f, 9.2f, 6.4f)
            lineTo(9.2f, 11.6f)
            curveTo(9.2f, 13.4f, 10.3f, 14.6f, 12f, 14.6f)
            curveTo(13.7f, 14.6f, 14.8f, 13.4f, 14.8f, 11.6f)
            lineTo(14.8f, 6.4f)
            curveTo(14.8f, 4.6f, 13.7f, 3.4f, 12f, 3.4f)
            close()
        }
        line(1.9f) { moveTo(5.8f, 11.4f); curveTo(5.8f, 15.2f, 8.4f, 17.6f, 12f, 17.6f); curveTo(15.6f, 17.6f, 18.2f, 15.2f, 18.2f, 11.4f) }
        line(1.9f) { moveTo(12f, 17.6f); lineTo(12f, 20.8f) }
    }
    val Search: ImageVector = vec("Search") {
        line(2f) { circle(11f, 11f, 6.5f) }
        line(2f) { moveTo(16f, 16f); lineTo(20.5f, 20.5f) }
    }
    val Cast: ImageVector = vec("Cast") {
        line { moveTo(3f, 7f); lineTo(21f, 7f); lineTo(21f, 19f); lineTo(13.5f, 19f) }
        line { moveTo(3f, 11f); quadTo(9f, 11f, 9f, 17f) }
        line { moveTo(3f, 15f); quadTo(5.8f, 15f, 5.8f, 18f) }
        line(2.6f) { moveTo(3f, 18.8f); lineTo(3.02f, 18.8f) }
    }
    /** Netflix download mark: arrow into a double line. */
    val Download: ImageVector = vec("Download") {
        line(2.1f) { moveTo(12f, 3.2f); lineTo(12f, 12.2f) }
        line(2.1f) { moveTo(7f, 8.4f); lineTo(12f, 13.4f); lineTo(17f, 8.4f) }
        line(2.2f) { moveTo(6.6f, 16.6f); lineTo(17.4f, 16.6f) }
        line(2.2f) { moveTo(6.6f, 20f); lineTo(17.4f, 20f) }
    }
    val DownloadSeason: ImageVector = Download
    val Bell: ImageVector = vec("Bell") {
        line { moveTo(6f, 16f); lineTo(6f, 10.5f); curveTo(6f, 7f, 8.7f, 4.5f, 12f, 4.5f); curveTo(15.3f, 4.5f, 18f, 7f, 18f, 10.5f); lineTo(18f, 16f); lineTo(19.5f, 18f); lineTo(4.5f, 18f); close() }
        line { moveTo(10f, 20.5f); lineTo(14f, 20.5f) }
    }
    val Add: ImageVector = vec("Add") {
        line(2f) { moveTo(12f, 4.5f); lineTo(12f, 19.5f) }
        line(2f) { moveTo(4.5f, 12f); lineTo(19.5f, 12f) }
    }
    val Check: ImageVector = vec("Check") {
        line(2.3f) { moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 7f) }
    }
    val ThumbUp: ImageVector = vec("ThumbUp") { thumb() }
    val ThumbDown: ImageVector = vec("ThumbDown") { group(rotate = 180f, pivotX = 12f, pivotY = 12f) { thumb() } }
    val Share: ImageVector = vec("Share") {
        solid { circle(18f, 5f, 2.9f); circle(6f, 12f, 2.9f); circle(18f, 19f, 2.9f) }
        line(1.8f) { moveTo(8.6f, 10.6f); lineTo(15.4f, 6.4f) }
        line(1.8f) { moveTo(8.6f, 13.4f); lineTo(15.4f, 17.6f) }
    }
    val Info: ImageVector = vec("Info") {
        line(1.9f) { circle(12f, 12f, 9.3f) }
        line(2.2f) { moveTo(12f, 11f); lineTo(12f, 17f) }
        solid { circle(12f, 7.8f, 1.35f) }
    }
    val More: ImageVector = vec("More") {
        solid { circle(12f, 5.5f, 1.8f); circle(12f, 12f, 1.8f); circle(12f, 18.5f, 1.8f) }
    }
    val Delete: ImageVector = vec("Delete") {
        line { moveTo(4f, 7f); lineTo(20f, 7f) }
        line { moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f) }
        line { moveTo(6f, 7f); lineTo(7f, 20f); lineTo(17f, 20f); lineTo(18f, 7f) }
    }
    val Edit: ImageVector = vec("Edit") {
        line { moveTo(4f, 20f); lineTo(4.8f, 16f); lineTo(15.5f, 5.3f); lineTo(18.7f, 8.5f); lineTo(8f, 19.2f); close() }
        line { moveTo(13.8f, 7f); lineTo(17f, 10.2f) }
    }
    val Close: ImageVector = vec("Close") {
        line(2f) { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    }
    val Back: ImageVector = vec("Back") {
        line(2.2f) { moveTo(20f, 12f); lineTo(5f, 12f) }
        line(2.2f) { moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) }
    }
    val ChevronRight: ImageVector = vec("ChevronRight") {
        line(2f) { moveTo(9f, 5.5f); lineTo(16f, 12f); lineTo(9f, 18.5f) }
    }
    val ChevronDown: ImageVector = vec("ChevronDown") {
        solid { moveTo(6.5f, 9.5f); lineTo(17.5f, 9.5f); lineTo(12f, 15.5f); close() }
    }
    val Settings: ImageVector = vec("Settings") { gear() }
    val Account: ImageVector = vec("Account") {
        line { circle(12f, 8f, 4f) }
        line { moveTo(4.5f, 21f); curveTo(4.5f, 16.5f, 8f, 14.5f, 12f, 14.5f); curveTo(16f, 14.5f, 19.5f, 16.5f, 19.5f, 21f); close() }
    }
    val Help: ImageVector = vec("Help") {
        line { circle(12f, 12f, 9f) }
        line { moveTo(9.3f, 9.3f); curveTo(9.3f, 7.4f, 10.5f, 6.5f, 12f, 6.5f); curveTo(13.6f, 6.5f, 14.8f, 7.5f, 14.8f, 9f); curveTo(14.8f, 10.6f, 12f, 11f, 12f, 13.5f) }
        solid { circle(12f, 16.8f, 1.15f) }
    }
    val Logout: ImageVector = vec("Logout") {
        line { moveTo(10f, 4f); lineTo(4f, 4f); lineTo(4f, 20f); lineTo(10f, 20f) }
        line { moveTo(14.5f, 8f); lineTo(19f, 12f); lineTo(14.5f, 16f) }
        line { moveTo(19f, 12f); lineTo(9f, 12f) }
    }
    val Lock: ImageVector = vec("Lock") { lock(open = false) }
    val LockOpen: ImageVector = vec("LockOpen") { lock(open = true) }
    val Shield: ImageVector = vec("Shield") {
        line { moveTo(12f, 2.8f); lineTo(20f, 7.2f); lineTo(20f, 16.8f); lineTo(12f, 21.2f); lineTo(4f, 16.8f); lineTo(4f, 7.2f); close() }
        line(2f) { moveTo(12f, 7.5f); lineTo(12f, 13f) }
        solid { circle(12f, 16.2f, 1.2f) }
    }
    val Translate: ImageVector = vec("Translate") {
        line(1.8f) { moveTo(14f, 5f); lineTo(21f, 5f); moveTo(17.5f, 3.5f); lineTo(17.5f, 5f) }
        line(1.8f) { moveTo(15.5f, 5f); curveTo(15.5f, 9f, 14.5f, 11.5f, 13f, 13f) }
        line(1.8f) { moveTo(19.5f, 5f); curveTo(19.5f, 9f, 20.5f, 11f, 21f, 12f) }
        line(1.8f) { moveTo(3f, 20f); lineTo(8.5f, 7f); lineTo(14f, 20f); moveTo(5.2f, 15.5f); lineTo(11.8f, 15.5f) }
    }
    val Subtitles: ImageVector = vec("Subtitles") {
        line(1.8f) { moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 17f); lineTo(13f, 17f); lineTo(9f, 21f); lineTo(9f, 17f); lineTo(3f, 17f); close() }
        line(1.8f) { moveTo(7f, 9f); lineTo(17f, 9f); moveTo(7f, 12.5f); lineTo(13f, 12.5f) }
    }
    val TextFields: ImageVector = vec("TextFields") {
        line(1.8f) { moveTo(3f, 4.5f); lineTo(21f, 4.5f); lineTo(21f, 17f); lineTo(13f, 17f); lineTo(9f, 21f); lineTo(9f, 17f); lineTo(3f, 17f); close() }
        line(1.8f) { moveTo(5.5f, 13.5f); lineTo(7.8f, 7.5f); lineTo(10.1f, 13.5f); moveTo(6.4f, 11.5f); lineTo(9.2f, 11.5f) }
        line(1.8f) { moveTo(13f, 13.5f); lineTo(15.3f, 7.5f); lineTo(17.6f, 13.5f); moveTo(13.9f, 11.5f); lineTo(16.7f, 11.5f) }
    }
    val SkipNext: ImageVector = vec("SkipNext") {
        line(1.8f) { moveTo(3f, 5.5f); lineTo(21f, 5.5f); lineTo(21f, 18.5f); lineTo(3f, 18.5f); close() }
        solid { moveTo(9.5f, 9f); lineTo(15.5f, 12f); lineTo(9.5f, 15f); close() }
    }
    val Autorenew: ImageVector = vec("Autorenew") {
        line(1.8f) { moveTo(19f, 12f); curveTo(19f, 16f, 16f, 19f, 12f, 19f); curveTo(8f, 19f, 5f, 16f, 5f, 12f); curveTo(5f, 8f, 8f, 5f, 12f, 5f); curveTo(14f, 5f, 15.5f, 5.8f, 16.5f, 7f) }
        line(1.8f) { moveTo(17.5f, 4.5f); lineTo(16.5f, 7.6f); lineTo(13.4f, 6.6f) }
        solid { moveTo(10.2f, 9.3f); lineTo(14.8f, 12f); lineTo(10.2f, 14.7f); close() }
    }
    val Refresh: ImageVector = vec("Refresh") {
        line(2f) { moveTo(20f, 12f); curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f); curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); curveTo(14.5f, 4f, 16.7f, 5.2f, 18.1f, 7f) }
        line(2f) { moveTo(18.5f, 2.8f); lineTo(18.5f, 7.5f); lineTo(13.8f, 7.5f) }
    }
    val OpenInBrowser: ImageVector = vec("OpenInBrowser") {
        line(1.9f) { moveTo(13f, 4f); lineTo(20f, 4f); lineTo(20f, 11f) }
        line(1.9f) { moveTo(20f, 4f); lineTo(10f, 14f) }
        line(1.9f) { moveTo(18f, 13.5f); lineTo(18f, 20f); lineTo(4f, 20f); lineTo(4f, 6f); lineTo(11f, 6f) }
    }

    // Filled only where state is the signal.
    val Play: ImageVector = vec("Play") { solid { moveTo(7f, 4.5f); lineTo(20f, 12f); lineTo(7f, 19.5f); close() } }
    val Pause: ImageVector = vec("Pause") {
        solid {
            moveTo(6f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(6f, 19f); close()
            moveTo(14f, 5f); lineTo(18f, 5f); lineTo(18f, 19f); lineTo(14f, 19f); close()
        }
    }
    val Episodes: ImageVector = Icons.Filled.VideoLibrary
    val Replay10: ImageVector = Icons.Filled.Replay10
    val Forward10: ImageVector = Icons.Filled.Forward10
    val Speed: ImageVector = Icons.Filled.Speed
    val HighQuality: ImageVector = Icons.Filled.HighQuality
}

private fun vec(name: String, build: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(build).build()

/** Outlined stroke path: round caps and joins, tint supplies the colour. */
private fun ImageVector.Builder.line(w: Float = 1.9f, p: PathBuilder.() -> Unit) {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = w,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = p,
    )
}

/** Solid filled path. */
private fun ImageVector.Builder.solid(p: PathBuilder.() -> Unit) {
    path(fill = SolidColor(Color.Black), pathBuilder = p)
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    val k = 0.5523f * r
    moveTo(cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    close()
}

private fun ImageVector.Builder.thumb() {
    line(1.8f) {
        moveTo(8f, 10f); lineTo(11.5f, 3f); quadTo(13f, 2.4f, 13.5f, 4.5f); lineTo(13f, 9f); lineTo(18.5f, 9f)
        quadTo(20.8f, 9f, 20.4f, 11.2f); lineTo(19f, 19.5f); quadTo(18.6f, 21f, 17f, 21f); lineTo(8f, 21f); close()
    }
    line(1.8f) { moveTo(3f, 10f); lineTo(8f, 10f); lineTo(8f, 21f); lineTo(3f, 21f); close() }
}

private fun ImageVector.Builder.lock(open: Boolean) {
    line { moveTo(5f, 11f); lineTo(19f, 11f); lineTo(19f, 21f); lineTo(5f, 21f); close() }
    line {
        moveTo(8f, 11f); lineTo(8f, 7.5f)
        curveTo(8f, 5.2f, 9.8f, 3.5f, 12f, 3.5f)
        curveTo(14.2f, 3.5f, 16f, 5.2f, 16f, 7.5f)
        if (!open) lineTo(16f, 11f)
    }
    solid { circle(12f, 15.5f, 1.4f) }
}

private fun ImageVector.Builder.gear() {
    line { circle(12f, 12f, 6.8f) }
    line { circle(12f, 12f, 2.6f) }
    line(2.8f) {
        for (i in 0 until 8) {
            val a = (i * PI / 4).toFloat()
            moveTo(12f + 8.2f * cos(a), 12f + 8.2f * sin(a))
            lineTo(12f + 10.4f * cos(a), 12f + 10.4f * sin(a))
        }
    }
}
