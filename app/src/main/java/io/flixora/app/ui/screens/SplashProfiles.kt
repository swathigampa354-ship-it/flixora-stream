package io.flixora.app.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import io.flixora.app.data.AppState
import io.flixora.app.data.OfflineDownloads
import io.flixora.app.data.Profile
import io.flixora.app.data.Catalogue
import io.flixora.app.data.LocalProfiles
import io.flixora.app.data.Title
import io.flixora.app.ui.components.AppIcons
import io.flixora.app.ui.components.N_SYM_ASPECT
import io.flixora.app.ui.components.N_SYM_VIEW_H
import io.flixora.app.ui.components.NetflixNLeftRibbon
import io.flixora.app.ui.components.NetflixNMain
import io.flixora.app.ui.components.NetflixNRightRibbon
import io.flixora.app.ui.components.ProfileAvatar
import io.flixora.app.ui.components.Wordmark
import io.flixora.app.ui.theme.FxColors
import kotlinx.coroutines.delay

private val PROFILE_COLORS = listOf(
    Color(0xFF2B7BF5), Color(0xFFE5B80B), Color(0xFFD32F2F),
    Color(0xFF7E57C2), Color(0xFF2E7D32), Color(0xFFEF6C00),
)

@Composable
fun ProfilesScreen(startEditing: Boolean = false, onPicked: () -> Unit) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf(startEditing) }
    var loadingId by remember { mutableStateOf<String?>(null) }
    var editorProfile by remember { mutableStateOf<Profile?>(null) }
    var pinTarget by remember { mutableStateOf<Profile?>(null) }

    LaunchedEffect(startEditing) {
        if (!startEditing) return@LaunchedEffect
        val active = AppState.profile.value
        val target = Catalogue.profiles.firstOrNull { it.id == active?.id }
            ?: Catalogue.profiles.firstOrNull()
        if (target != null) editorProfile = target
    }

    LaunchedEffect(loadingId) {
        if (loadingId != null) {
            delay(900)
            Catalogue.profiles.firstOrNull { it.id == loadingId }?.let {
                AppState.selectProfile(it)
                onPicked()
            }
        }
    }
    LaunchedEffect(Unit) { Catalogue.home() }

    var firstRunPrompted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!firstRunPrompted && Catalogue.profiles.isEmpty()) {
            firstRunPrompted = true
            editorProfile = Profile(("p" + System.currentTimeMillis()), "", PROFILE_COLORS.first(), 0)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)) {
            if (editing) {
                Text("Manage Profiles", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
                Text("Done", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.CenterEnd).clickable { editing = false })
            } else {
                Box(Modifier.align(Alignment.Center)) { Wordmark(height = 24.dp) }
                Icon(AppIcons.Edit, "Edit", tint = Color.White,
                    modifier = Modifier.align(Alignment.CenterEnd).clickable { editing = true })
            }
        }

        if (loadingId != null) {
            val p = Catalogue.profiles.firstOrNull { it.id == loadingId } ?: return@Column
            Spacer(Modifier.weight(1f))
            ProfileAvatar(p, 120.dp, corner = 8.dp)
            Spacer(Modifier.height(48.dp))
            CircularProgressIndicator(color = FxColors.Red, strokeWidth = 3.dp, modifier = Modifier.size(48.dp))
            Spacer(Modifier.weight(1.3f))
            return@Column
        }

        Spacer(Modifier.weight(0.6f))
        Text("Who's watching?", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(28.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.width(300.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            userScrollEnabled = false,
        ) {
            items(Catalogue.profiles) { p ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        when {
                            editing -> editorProfile = p
                            p.pin.isNotBlank() -> pinTarget = p
                            else -> loadingId = p.id
                        }
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ProfileAvatar(p, 110.dp, corner = 6.dp)
                        if (editing) {
                            Box(
                                Modifier.size(110.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(44.dp).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(AppIcons.Edit, "Edit profile", tint = Color.White)
                                }
                            }
                        }
                        if (p.isKids && !editing) {
                            Icon(AppIcons.Lock, "Kids profile", tint = Color.White,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(16.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(p.name, color = Color.White, fontSize = 14.sp)
                }
            }
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        if (Catalogue.profiles.size >= 5) {
                            android.widget.Toast.makeText(context, "Netflix allows up to 5 profiles.", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            editorProfile = Profile(("p" + System.currentTimeMillis()), "", PROFILE_COLORS.first(), 0)
                        }
                    },
                ) {
                    Box(
                        Modifier.size(110.dp).border(1.dp, Color(0xFF4D4D4D), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(56.dp).background(Color(0xFF333333), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Add, "Add profile", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Add Profile", color = Color.White, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }

    editorProfile?.let { profile ->
        ProfileEditorDialog(
            profile = profile,
            isNew = Catalogue.profiles.none { it.id == profile.id },
            canDelete = Catalogue.profiles.size > 1,
            onDismiss = { editorProfile = null },
            onSave = { updated ->
                LocalProfiles.upsert(updated)
                if (AppState.profile.value?.id == updated.id) AppState.refreshProfile()
                editorProfile = null
                if (AppState.profile.value == null && Catalogue.profiles.size == 1) {
                    AppState.selectProfile(Catalogue.profiles.first())
                    onPicked()
                }
            },
            onDelete = {
                if (LocalProfiles.delete(profile.id)) {
                    OfflineDownloads.deleteForProfile(profile.id)
                    if (AppState.profile.value?.id == profile.id) {
                        Catalogue.profiles.firstOrNull()?.let { AppState.selectProfile(it) }
                    }
                    editing = false
                }
                editorProfile = null
            },
        )
    }

    pinTarget?.let { locked ->
        UnlockProfileDialog(
            profile = locked,
            onDismiss = { pinTarget = null },
            onUnlocked = { pinTarget = null; loadingId = locked.id },
        )
    }
}

@Composable
private fun ProfileEditorDialog(
    profile: Profile,
    isNew: Boolean,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (Profile) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var color by remember(profile.id) { mutableStateOf(profile.color) }
    var face by remember(profile.id) { mutableIntStateOf(profile.face) }
    var avatarUrl by remember(profile.id) { mutableStateOf(profile.avatarUrl) }
    var autoplayNext by remember(profile.id) { mutableStateOf(profile.autoplayNext) }
    var autoplayPreviews by remember(profile.id) { mutableStateOf(profile.autoplayPreviews) }
    var pin by remember(profile.id) { mutableStateOf(profile.pin) }
    var chooseIcon by remember { mutableStateOf(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val draft = profile.copy(
        name = name.trim(), color = color, face = face, avatarUrl = avatarUrl,
        autoplayNext = autoplayNext, autoplayPreviews = autoplayPreviews, pin = pin,
    )
    val avatarTitles: List<Title> = Catalogue.rows.flatMap { it.items }.distinctBy { it.id }.take(10)

    fun commitAndClose() {
        if (name.isNotBlank()) onSave(draft) else onDismiss()
    }

    Dialog(onDismissRequest = { commitAndClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Back, "Back", tint = Color.White,
                        modifier = Modifier.size(40.dp).clickable { commitAndClose() }.padding(8.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isNew) "Add Profile" else "Edit Profile", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
                Box(contentAlignment = Alignment.BottomEnd) {
                    ProfileAvatar(draft, 110.dp, corner = 8.dp)
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Color(0xFFE5E5E5)).clickable { chooseIcon = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.Edit, "Choose icon", tint = Color.Black, modifier = Modifier.size(18.dp)) }
                }
                Spacer(Modifier.height(18.dp))
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF2A2A2A), RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    decorationBox = { inner ->
                        Box {
                            if (name.isBlank()) Text("Profile name", color = FxColors.TextMuted, fontSize = 18.sp)
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(18.dp))
                EditProfileRow(AppIcons.Shield, "Parental Controls", "No restrictions", onClick = {})
                EditProfileRow(
                    AppIcons.Lock,
                    "Profile lock",
                    if (pin.isBlank()) "Add a 4-digit PIN to this profile" else "PIN is set",
                ) { pinDialog = true }
                EditProfileRow(AppIcons.Translate, "Display Language", "English", onClick = {})
                EditProfileRow(AppIcons.Subtitles, "Audio & Subtitle Languages", "Choose the languages you like to watch shows and movies in.", onClick = {})
                EditProfileRow(AppIcons.TextFields, "Subtitle Appearance", "Change the way subtitles appear on phones and tablets.", onClick = {})
                EditProfileToggle(AppIcons.SkipNext, "Autoplay Next Episode", "On all devices", autoplayNext) { autoplayNext = it }
                EditProfileToggle(AppIcons.Autorenew, "Autoplay Previews", "On all devices", autoplayPreviews) { autoplayPreviews = it }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!isNew && canDelete) {
                        Text("Delete Profile", color = FxColors.Red, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { confirmDelete = true }.padding(vertical = 12.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (isNew) {
                        Text(
                            "Create Profile",
                            color = if (name.isBlank()) Color.Black.copy(alpha = 0.4f) else Color.Black,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                .background(if (name.isBlank()) Color.White.copy(alpha = 0.4f) else Color.White)
                                .clickable(enabled = name.isNotBlank()) { onSave(draft) }
                                .padding(horizontal = 26.dp, vertical = 12.dp),
                        )
                    }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }

    if (chooseIcon) {
        ChooseIconDialog(
            currentAvatar = avatarUrl,
            currentColor = color,
            currentFace = face,
            titles = avatarTitles,
            onDismiss = { chooseIcon = false },
            onPick = { url, c, f -> avatarUrl = url; color = c; face = f; chooseIcon = false },
        )
    }
    if (pinDialog) {
        ProfilePinDialog(current = pin, onDismiss = { pinDialog = false }, onSave = { pin = it; pinDialog = false })
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = FxColors.Card,
            titleContentColor = Color.White,
            textContentColor = FxColors.TextSecondary,
            title = { Text("Delete ${profile.name}?") },
            text = { Text("The profile, its list, ratings and watch progress will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = FxColors.Red) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Color.White) }
            },
        )
    }
}

@Composable
private fun EditProfileRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(Color(0xFF1F1F1F), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = FxColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Icon(AppIcons.ChevronRight, null, tint = Color(0xFFB3B3B3), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun EditProfileToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(Color(0xFF1F1F1F), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = FxColors.TextSecondary, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF1976D2),
                uncheckedThumbColor = Color(0xFFB3B3B3),
                uncheckedTrackColor = Color(0xFF444444),
            ),
        )
    }
}

@Composable
private fun ChooseIconDialog(
    currentAvatar: String,
    currentColor: Color,
    currentFace: Int,
    titles: List<Title>,
    onDismiss: () -> Unit,
    onPick: (url: String, color: Color, face: Int) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Back, "Back", tint = Color.White,
                        modifier = Modifier.size(40.dp).clickable(onClick = onDismiss).padding(8.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Icon", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("The Classics", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(listOf(Color(0xFF2B7BF5) to 0, Color(0xFFD32F2F) to 2, Color(0xFFE5B80B) to 1, Color(0xFF7E57C2) to 3), key = { it.second }) { (c, f) ->
                            val selected = currentAvatar.isBlank() && currentColor == c && currentFace == f
                            Box(
                                Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                                    .border(if (selected) 2.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                                    .clickable { onPick("", c, f) },
                            ) { ProfileAvatar(Profile("preview", "", c, f), 72.dp, corner = 10.dp) }
                        }
                    }
                    Text("History", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp))
                    if (titles.isEmpty()) {
                        Text("Show artwork will appear here once the home feed loads.", color = FxColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    }
                    titles.forEach { title ->
                        Text(title.name.uppercase(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val images = listOf(title.poster, title.backdrop).filter { it.isNotBlank() }.distinct()
                            items(images, key = { it }) { image ->
                                val selected = image == currentAvatar
                                Box(
                                    Modifier.size(78.dp).clip(RoundedCornerShape(8.dp))
                                        .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                                        .clickable { onPick(image, currentColor, currentFace) },
                                ) {
                                    AsyncImage(model = image, contentDescription = title.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

@Composable
private fun ProfilePinDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FxColors.Card,
        titleContentColor = Color.White,
        textContentColor = FxColors.TextSecondary,
        title = { Text("Profile lock") },
        text = {
            Column {
                Text(if (current.isBlank()) "Set a 4-digit PIN for this profile." else "Change the 4-digit PIN.")
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = value,
                    onValueChange = { input -> if (input.length <= 4 && input.all(Char::isDigit)) value = input },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 22.sp, letterSpacing = 8.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF2A2A2A), RoundedCornerShape(4.dp)).padding(12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(value) }, enabled = value.length == 4) {
                Text("Save", color = if (value.length == 4) Color.White else Color(0xFF666666))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color.White) } },
    )
}

@Composable
private fun UnlockProfileDialog(profile: Profile, onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    var value by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FxColors.Card,
        titleContentColor = Color.White,
        textContentColor = FxColors.TextSecondary,
        title = { Text("Profile lock") },
        text = {
            Column {
                Text("Enter the 4-digit PIN for ${profile.name}.")
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = value,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) { value = it; error = false } },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 22.sp, letterSpacing = 8.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF2A2A2A), RoundedCornerShape(4.dp)).padding(12.dp),
                )
                if (error) {
                    Spacer(Modifier.height(8.dp))
                    Text("Wrong PIN. Try again.", color = FxColors.Red, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (value == profile.pin) onUnlocked() else error = true }, enabled = value.length == 4) {
                Text("Enter", color = if (value.length == 4) Color.White else Color(0xFF666666))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Color.White) } },
    )
}
