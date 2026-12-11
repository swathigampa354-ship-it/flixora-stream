package com.netflix.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.netflix.app.R
import com.netflix.app.data.AppState
import com.netflix.app.data.ContinueItem
import com.netflix.app.data.Profile
import com.netflix.app.data.Repository
import com.netflix.app.data.Title
import com.netflix.app.ui.theme.FxColors

fun Modifier.noRippleClick(onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, onClick = onClick)

/** Official Netflix letter-N, straight from the brand wordmark (140.803 x 276.742). */
const val N_VIEW_W = 140.803f
const val N_VIEW_H = 276.742f
const val N_ASPECT = N_VIEW_W / N_VIEW_H

/**
 * Netflix N with folded ribbons, traced from the official mark
 * (viewBox 352 x 640): left stem, right stem in deep red; the diagonal ribbon
 * in bright red on top.
 */
const val N_SYM_VIEW_W = 352f
const val N_SYM_VIEW_H = 640f
const val N_SYM_ASPECT = N_SYM_VIEW_W / N_SYM_VIEW_H

private const val N_LEFT_RIBBON = "M 0,0 H 126 V 628 L 0,640 Z"
private const val N_RIGHT_RIBBON = "M 227,0 H 352 V 640 L 227,628 Z"
private const val N_MAIN = "M 0,0 H 126 L 352,640 L 222,626 Z"

val NetflixNLeftRibbon: Path by lazy { PathParser().parsePathString(N_LEFT_RIBBON).toPath() }
val NetflixNRightRibbon: Path by lazy { PathParser().parsePathString(N_RIGHT_RIBBON).toPath() }
val NetflixNMain: Path by lazy { PathParser().parsePathString(N_MAIN).toPath() }
val NetflixNPath: Path by lazy { NetflixNMain }

/** The brand wordmark, exact vector. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, height: Dp = 26.dp) {
    Image(
        painter = painterResource(R.drawable.ic_netflix_wordmark),
        contentDescription = "Netflix",
        contentScale = ContentScale.Fit,
        modifier = modifier.height(height).aspectRatio(1024f / N_VIEW_H),
    )
}

/** Just the N, for tight spots. */
@Composable
fun NMark(modifier: Modifier = Modifier, height: Dp = 16.dp) {
    Canvas(modifier.size(width = height * N_SYM_ASPECT, height = height)) {
        val s = size.height / N_SYM_VIEW_H
        withTransform({ scale(s, s, pivot = Offset.Zero) }) {
            drawPath(NetflixNLeftRibbon, Color(0xFFB1060F))
            drawPath(NetflixNRightRibbon, Color(0xFFB1060F))
            drawPath(NetflixNMain, FxColors.Red)
        }
    }
}

/** Classic smiley avatar, or show/movie artwork when the profile has one. */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, modifier: Modifier = Modifier, corner: Dp = 6.dp) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(profile.color),
    ) {
        if (profile.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = profile.avatarUrl,
                contentDescription = profile.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width
                val eye = w * 0.07f
                val eyeY = w * (if (profile.face == 2) 0.36f else 0.38f)
                if (profile.face == 1) {
                    drawLine(Color.White, Offset(w * 0.28f, eyeY), Offset(w * 0.4f, eyeY), w * 0.05f, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.6f, eyeY), Offset(w * 0.72f, eyeY), w * 0.05f, StrokeCap.Round)
                } else {
                    drawCircle(Color.White, eye, Offset(w * 0.33f, eyeY))
                    drawCircle(Color.White, eye, Offset(w * 0.67f, eyeY))
                }
                val mouthTop = w * 0.48f
                drawArc(
                    Color.White, startAngle = 10f, sweepAngle = 160f, useCenter = profile.face == 3,
                    topLeft = Offset(w * 0.24f, mouthTop), size = Size(w * 0.52f, w * 0.3f),
                    style = if (profile.face == 3) androidx.compose.ui.graphics.drawscope.Fill else Stroke(w * 0.06f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
fun Poster(url: String, modifier: Modifier = Modifier, corner: Dp = 4.dp) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(corner)).background(FxColors.Card),
    )
}

@Composable
fun PosterCard(t: Title, width: Dp = 110.dp, onClick: () -> Unit) {
    Box(
        Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
    ) {
        Poster(t.poster, Modifier.fillMaxSize())
        if (t.top10Rank != null && t.top10Rank <= 10) {
            Top10Badge(Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
fun Top10Badge(modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(FxColors.Red, RoundedCornerShape(bottomStart = 3.dp))
            .padding(horizontal = 3.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("TOP", color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Bold, lineHeight = 7.sp)
        Text("10", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, lineHeight = 10.sp)
    }
}

@Composable
fun Top10Card(t: Title, onClick: () -> Unit) {
    Row(Modifier.height(165.dp).clickable(onClick = onClick), verticalAlignment = Alignment.Bottom) {
        Box(
            Modifier.width(if ((t.top10Rank ?: 0) >= 10) 92.dp else 62.dp).fillMaxHeight(),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Text(
                "${t.top10Rank}",
                style = TextStyle(
                    fontSize = 140.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-10).sp,
                    lineHeight = 140.sp,
                    drawStyle = Stroke(width = 5f),
                ),
                color = Color(0xFF9A9A9A),
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        PosterCard(t, width = 110.dp, onClick = onClick)
    }
}

@Composable
fun ContinueCard(item: ContinueItem, onPlay: () -> Unit, onInfo: () -> Unit, onMore: () -> Unit = onInfo) {
    Column(Modifier.width(112.dp).clip(RoundedCornerShape(4.dp)).background(FxColors.Card)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clickable(onClick = onPlay)) {
            Poster(item.title.poster, Modifier.fillMaxSize(), 0.dp)
            Box(
                Modifier.align(Alignment.Center).size(42.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
            Text(
                item.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF4D4D4D))) {
            Box(Modifier.fillMaxWidth(item.progress).fillMaxHeight().background(FxColors.Red))
        }
        Row(
            Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(AppIcons.Info, null, tint = Color.White, modifier = Modifier.size(26.dp).clickable(onClick = onInfo))
            Icon(AppIcons.More, "More options", tint = Color.White, modifier = Modifier.size(26.dp).clickable(onClick = onMore))
        }
    }
}

/** Netflix's circular play control: thin grey ring with a white triangle. */
@Composable
fun PlayCircleButton(size: Dp = 40.dp, onClick: () -> Unit) {
    Canvas(
        Modifier.size(size).semantics { contentDescription = "Play" }.noRippleClick(onClick),
    ) {
        val s = this.size.minDimension
        drawCircle(
            color = Color(0xFF8A8A8A),
            radius = s / 2f - 1.dp.toPx(),
            style = Stroke(width = 1.4.dp.toPx()),
        )
        val path = Path().apply {
            moveTo(s * 0.40f, s * 0.31f)
            lineTo(s * 0.70f, s * 0.50f)
            lineTo(s * 0.40f, s * 0.69f)
            close()
        }
        drawPath(path, Color.White)
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 8.dp),
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun PosterRow(items: List<Title>, width: Dp = 110.dp, onClick: (Title) -> Unit) {
    LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.id }) { PosterCard(it, width) { onClick(it) } }
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    IconActionCustom(label = label, onClick = onClick) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(26.dp))
    }
}

@Composable
fun IconActionCustom(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier.width(78.dp).noRippleClick(onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = FxColors.TextSecondary,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun MaturityBadge(text: String) {
    Text(
        text, color = Color.White, fontSize = 11.sp,
        modifier = Modifier.background(Color(0xFF4D4D4D), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

/** Netflix's HD mark: a small landscape rectangle with a thick pale border. */
@Composable
fun HdBadge() {
    Box(
        Modifier
            .size(width = 26.dp, height = 17.dp)
            .border(1.5.dp, Color(0xFFBFBFBF), RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "HD",
            color = Color(0xFFBFBFBF),
            fontSize = 9.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
        )
    }
}

@Composable
fun currentProfile(): Profile {
    val stored = AppState.profile.value
    return stored?.let { s -> Repository.profiles.firstOrNull { it.id == s.id } }
        ?: Repository.profiles.firstOrNull()
        ?: Profile("none", "", Color(0xFF2B7BF5), 0)
}
