package com.netflix.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import com.netflix.app.data.AppState
import com.netflix.app.data.DownloadMeta
import com.netflix.app.data.NetMirrorSession
import com.netflix.app.data.OfflineDownloads
import com.netflix.app.data.Profile
import com.netflix.app.data.Repository
import com.netflix.app.prime.ui.components.BrandMark
import com.netflix.app.prime.ui.components.PrimeBlue
import com.netflix.app.ui.Nav
import com.netflix.app.ui.components.*
import com.netflix.app.ui.theme.FxColors
import kotlinx.coroutines.delay

@Composable
fun MyScreen(nav: Nav) {
    val p = currentProfile()
    val context = LocalContext.current
    var profileSheet by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var cwSheet by remember { mutableStateOf<com.netflix.app.data.Title?>(null) }

    BackHandler(enabled = !confirmSignOut) {
        if (profileSheet) profileSheet = false else nav.home()
    }

    LaunchedEffect(Unit) { Repository.loadHome() }
    LaunchedEffect(Unit) {
        while (true) {
            OfflineDownloads.refresh()
            delay(2_000)
        }
    }

    val liked = AppState.liked.filterValues { it > 0 }.keys.mapNotNull { Repository.byId(it) }.distinctBy { it.id }
    val myList = AppState.myList.mapNotNull { Repository.byId(it) }.distinctBy { it.id }

    LazyColumn(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatar(p, 32.dp, corner = 4.dp)
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.weight(1f).clickable { profileSheet = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(p.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Icon(AppIcons.ChevronDown, "Profile menu", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Icon(AppIcons.Cast, "Cast", tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(20.dp))
                Icon(AppIcons.Download, "Downloads", tint = Color.White, modifier = Modifier.size(25.dp).clickable { nav.downloads() })
                Spacer(Modifier.width(20.dp))
                Icon(AppIcons.Bell, "Notifications", tint = Color.White, modifier = Modifier.size(25.dp))
            }
        }
        item { DownloadsCard(nav) }
        item {
            RowHeader("Continue Watching")
            val cw = AppState.continueWatching()
            if (cw.isEmpty()) {
                Text(
                    "Start watching something and it will appear here.",
                    color = FxColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(cw, key = { it.title.id }) { item ->
                        ContinueCard(item, { nav.play(item.title.id) }, { nav.detail(item.title.id) }, onMore = { cwSheet = item.title })
                    }
                }
            }
        }
        item {
            RowHeader("Shows & Movies You have Liked")
            if (liked.isEmpty()) {
                Text(
                    "Rate titles to see them here.",
                    color = FxColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(liked, key = { it.id }) { t -> LandscapeCard(t.backdrop, t.name) { nav.detail(t.id) } }
                }
            }
        }
        item {
            RowHeader("My List") { nav.myList() }
            if (myList.isEmpty()) {
                Text(
                    "Add shows and movies to your list to watch them later.",
                    color = FxColors.TextMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                PosterRow(myList) { nav.detail(it.id) }
            }
        }
        item {
            Spacer(Modifier.height(26.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PrimeLogo { nav.prime() }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    cwSheet?.let { title ->
        ContinueWatchingSheet(
            title = title.name,
            onDismiss = { cwSheet = null },
            onDetails = { cwSheet = null; nav.detail(title.id) },
            onDownload = { cwSheet = null; nav.detail(title.id, download = true) },
            onNotForMe = {
                com.netflix.app.data.AppState.rate(title.id, -1)
                com.netflix.app.data.AppState.clearProgress(title.id)
                cwSheet = null
            },
            onLike = { com.netflix.app.data.AppState.rate(title.id, 1); cwSheet = null },
            onLove = { com.netflix.app.data.AppState.rate(title.id, 2); cwSheet = null },
            onRemove = { com.netflix.app.data.AppState.clearProgress(title.id); cwSheet = null },
        )
    }

    if (profileSheet) {
        ProfileSheet(
            profile = p,
            onDismiss = { profileSheet = false },
            nav = nav,
            onAppSettings = {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                }
                profileSheet = false
            },
            onSignOut = {
                profileSheet = false
                confirmSignOut = true
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = FxColors.Card,
            titleContentColor = Color.White,
            textContentColor = FxColors.TextSecondary,
            title = { Text("Sign out of NetMirror?") },
            text = { Text("Streaming needs a signed-in site session. You'll be asked to sign in again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    NetMirrorSession.clear { nav.signIn() }
                }) { Text("Sign Out", color = FxColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Cancel", color = Color.White) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSheet(
    profile: Profile,
    onDismiss: () -> Unit,
    nav: Nav,
    onAppSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1F1F1F),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(36.dp))
                Text("Profile", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF444444)).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                    .background(Color(0xFF2A2A2A), RoundedCornerShape(16.dp)).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ProfileAvatar(profile, 88.dp, corner = 10.dp)
                Spacer(Modifier.height(10.dp))
                Text(profile.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.clickable { nav.profiles(edit = true); onDismiss() }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Edit, "Edit profile", tint = Color(0xFFB3B3B3), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit", color = Color(0xFFB3B3B3), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            ) {
                val kids = Repository.profiles.firstOrNull { it.isKids }
                if (kids != null) {
                    Column(
                        Modifier.clickable { AppState.selectProfile(kids); onDismiss() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ProfileAvatar(kids, 54.dp, corner = 8.dp)
                        Spacer(Modifier.height(4.dp))
                        Text("Kids", color = Color.White, fontSize = 12.sp)
                    }
                }
                Column(Modifier.clickable { nav.profiles(); onDismiss() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(54.dp).background(Color(0xFF333333), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Add, "Add profile", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    Spacer(Modifier.height(4.dp))
                    Text("Add", color = Color.White, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50))
                    .background(Color(0xFF333333)).clickable { nav.profiles(); onDismiss() }
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                Text("Manage Profiles", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(16.dp))
            SheetRow(AppIcons.Settings, "App Settings", onClick = onAppSettings)
            SheetRow(AppIcons.Account, "Account") {
                onDismiss()
                if (NetMirrorSession.signedIn) nav.web(NetMirrorSession.SITE_HOME) else nav.signIn()
            }
            SheetRow(AppIcons.Help, "Help") {
                onDismiss()
                nav.web(NetMirrorSession.SITE_HOME)
            }
            SheetRow(AppIcons.Logout, "Sign Out", tint = FxColors.Red, onClick = onSignOut)
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, color = tint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronRight, null, tint = Color(0xFFB3B3B3), modifier = Modifier.size(22.dp))
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun DownloadsCard(nav: Nav) {
    val profileId = AppState.profile.value?.id ?: Repository.profiles.firstOrNull()?.id.orEmpty()
    val items = OfflineDownloads.downloads.values.filter { download ->
        val owner = DownloadMeta.from(download.request.data.toString(Charsets.UTF_8))?.profileId
        if (owner.isNullOrBlank()) profileId == Repository.profiles.firstOrNull()?.id else owner == profileId
    }.sortedByDescending { it.startTimeMs }

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { nav.downloads() }.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Download, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text("Downloads", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Icon(AppIcons.ChevronRight, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Box(
            Modifier.fillMaxWidth().background(Color(0xFF1F1F1F), RoundedCornerShape(12.dp)).padding(10.dp),
        ) {
            if (items.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().height(96.dp).background(Color.Black, RoundedCornerShape(8.dp))
                        .clickable { nav.downloads() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Download, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.width(14.dp))
                    Text("See what you can download", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items.take(6), key = { it.request.id }) { download ->
                        val meta = DownloadMeta.from(download.request.data.toString(Charsets.UTF_8))
                        Column(Modifier.width(112.dp).clickable(enabled = download.state == Download.STATE_COMPLETED) {
                            nav.offline(download.request.id)
                        }) {
                            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp))) {
                                Poster(meta?.poster.orEmpty(), Modifier.fillMaxSize(), 8.dp)
                                if (download.state == Download.STATE_COMPLETED) {
                                    Box(
                                        Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(meta?.title ?: "Download", color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when (download.state) {
                                    Download.STATE_COMPLETED -> meta?.resolution?.takeIf { it.isNotBlank() } ?: "Downloaded"
                                    Download.STATE_DOWNLOADING -> "Downloading ${download.percentDownloaded.toInt().coerceAtLeast(0)}%"
                                    else -> "Queued"
                                },
                                color = FxColors.TextMuted,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowHeader(text: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onSeeAll != null) {
            Text("See All", color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onSeeAll))
        }
    }
}

@Composable
private fun LandscapeCard(image: String, title: String, onClick: () -> Unit) {
    Column(Modifier.width(180.dp).clickable(onClick = onClick)) {
        Poster(image, Modifier.fillMaxWidth().aspectRatio(16f / 9f), 4.dp)
        Text(title, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
    }
}

@Composable
fun MyListScreen(nav: Nav) {
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        loading = true
        error = null
        val ids = AppState.myList.toList()
        val failed = ids.count { !Repository.ensure(it) }
        if (failed > 0) error = "Some titles couldn't be loaded."
        loading = false
    }
    val titles = AppState.myList.mapNotNull { Repository.byId(it) }.distinctBy { it.id }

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
            Text("My List", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        when {
            loading && titles.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(color = FxColors.Red)
            }
            error != null && titles.isEmpty() -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(error.orEmpty(), color = FxColors.TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "Retry",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { retry++ }.padding(horizontal = 26.dp, vertical = 10.dp),
                )
            }
            titles.isEmpty() -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(AppIcons.Add, null, tint = FxColors.TextMuted, modifier = Modifier.size(80.dp))
                Text(
                    "Add shows and movies to your list to watch them later.",
                    color = FxColors.TextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(24.dp),
                )
            }
            else -> LazyVerticalGrid(
                GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(titles, key = { it.id }) { t -> PosterCard(t, 200.dp) { nav.detail(t.id) } }
            }
        }
    }
}

/** Amazon Prime wordmark with its smile, opening the Prime front end. */
@Composable
private fun PrimeLogo(onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).noRippleClick(onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BrandMark(color = PrimeBlue, size = 26.sp)
    }
}
