package com.netflix.app.prime.ui.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netflix.app.prime.data.AppState
import com.netflix.app.prime.data.Catalog
import com.netflix.app.prime.ui.library.ProfileAvatar
import com.netflix.app.prime.ui.theme.SB

/** Options for each choice setting, with an optional description shown after the value. */
private val options: Map<String, List<Pair<String, String?>>> = mapOf(
    "Streaming quality" to listOf(
        "Best" to "0.54 GB/hr", "Better" to "0.30 GB/hr",
        "Good" to "0.23 GB/hr", "Data Saver" to "0.13 GB/hr",
    ),
    "Download quality" to listOf(
        "Best" to null, "Better" to null, "Good" to null, "Data Saver" to null, "Always ask" to null,
    ),
    "Download audio language" to listOf("Original language only" to null, "All available languages" to null),
    "Auto Downloads" to listOf("On" to null, "Off" to null),
    "Cast data usage" to listOf("Unlimited" to null, "Limited" to null),
    "Notifications" to listOf("On" to null, "Off" to null),
    "Autoplay" to listOf("On" to null, "Off" to null),
    "Home region" to listOf("India" to null, "United States" to null, "United Kingdom" to null, "Singapore" to null),
    "Languages" to listOf("English" to null, "हिन्दी" to null, "தமிழ்" to null, "తెలుగు" to null, "മലയാളം" to null, "ಕನ್ನಡ" to null),
    "Viewing restrictions" to listOf("U" to null, "U/A 7+" to null, "U/A 13+" to null, "U/A 16+" to null, "A" to "No restrictions"),
)

private fun choiceSubtitle(key: String): String {
    val v = AppState.choices[key] ?: return ""
    val desc = options[key]?.firstOrNull { it.first == v }?.second
    return if (desc != null) "$v; $desc" else v
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    var dialog by remember { mutableStateOf<String?>(null) }
    SettingsPage("Settings", onBack) {
        item { NavRow("Stream & download", "Manage quality and wifi") { onPage("stream") } }
        item { NavRow("Notifications", choiceSubtitle("Notifications")) { dialog = "Notifications" } }
        item { NavRow("Sports") { onPage("sports") } }
        item { NavRow("Autoplay", choiceSubtitle("Autoplay")) { dialog = "Autoplay" } }
        item { NavRow("Permissions", "Control what you can watch") { onPage("permissions") } }
        item { NavRow("Manage profiles") { onPage("profiles") } }
        item { NavRow("Home region", choiceSubtitle("Home region")) { dialog = "Home region" } }
        item { NavRow("Registered devices", "See all registered devices") { onPage("devices") } }
        item { NavRow("My Account") { onPage("account") } }
        item { NavRow("Prime and subscriptions", "Manage your subscriptions") { onPage("subscriptions") } }
        item { NavRow("Languages", choiceSubtitle("Languages")) { dialog = "Languages" } }
        item { NavRow("Help & Feedback") { onPage("help") } }
        item { NavRow("About & Legal") { onPage("about") } }
        item { NavRow("Data and Privacy") { onPage("privacy") } }
    }
    dialog?.let { ChoiceDialog(it) { dialog = null } }
}

@Composable
fun SettingsSubScreen(page: String, onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    when (page) {
        "stream" -> SettingsPage("Stream & download", onBack) {
            item { NavRow("Streaming quality", choiceSubtitle("Streaming quality")) { onPage("streaming-quality") } }
            item { NavRow("Download quality", choiceSubtitle("Download quality")) { onPage("download-quality") } }
            item {
                val n = AppState.downloads.size
                NavRow("Manage downloads by device", if (n == 0) "You have no devices with downloads" else "This phone · $n downloads") {
                    Toast.makeText(ctx, "Open the Downloads tab to manage them", Toast.LENGTH_SHORT).show()
                }
            }
            item { NavRow("Download audio language", choiceSubtitle("Download audio language")) { dialog = "Download audio language" } }
            item { NavRow("Auto Downloads", choiceSubtitle("Auto Downloads")) { dialog = "Auto Downloads" } }
            item { NavRow("Cast data usage", choiceSubtitle("Cast data usage")) { dialog = "Cast data usage" } }
            listOf("Download on wifi only", "Stream on wifi only", "Notify when watching on mobile data", "Use hardware acceleration")
                .forEach { k -> item { ToggleRow(k) } }
        }
        "streaming-quality" -> QualityPage(
            title = "Streaming quality",
            intro = "This setting applies only to this device. Estimated data amounts are shown.",
            key = "Streaming quality",
            options = listOf(
                "Best" to "0.54 GB/hr",
                "Better" to "0.30 GB/hr",
                "Good" to "0.23 GB/hr",
                "Data Saver" to "0.13 GB/hr",
            ),
            onBack = onBack,
            footer = { ToggleRow("Use highest quality on wifi") },
        )
        "download-quality" -> QualityPage(
            title = "Download quality",
            intro = null,
            key = "Download quality",
            options = listOf(
                "Best" to "1 hour of video uses about 0.54 GB of data and storage",
                "Better" to "1 hour of video uses about 0.30 GB of data and storage",
                "Good" to "1 hour of video uses about 0.23 GB of data and storage",
                "Data Saver" to "1 hour of video uses about 0.13 GB of data and storage",
                "Always ask" to "Select quality for every download",
            ),
            onBack = onBack,
        )
        "sports" -> SettingsPage("Sports", onBack) {
            item { ToggleRow("Show live scores") }
            item { ToggleRow("Hide spoilers") }
        }
        "permissions" -> SettingsPage("Permissions", onBack) {
            item { NavRow("Viewing restrictions", choiceSubtitle("Viewing restrictions")) { dialog = "Viewing restrictions" } }
            item { ToggleRow("Require PIN for purchases") }
            item { InfoText("Restrictions apply to this device only. Titles above the chosen rating ask for a PIN (demo).") }
        }
        "profiles" -> SettingsPage("Manage profiles", onBack) {
            val profiles = com.netflix.app.data.Repository.profiles
            val currentId = com.netflix.app.data.AppState.profile.value?.id
            profiles.toList().forEach { p ->
                item(key = p.id) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatar(44.dp, p.name)
                        Spacer(Modifier.width(16.dp))
                        Text(p.name, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        if (p.id == currentId) Text("Current", color = SB.TextDim, fontSize = 14.sp)
                        else Icon(
                            Icons.Filled.Delete, "Delete profile", tint = SB.TextDim,
                            modifier = Modifier.clip(CircleShape).clickable {
                                com.netflix.app.data.Repository.deleteProfile(p.id)
                            }.padding(6.dp),
                        )
                    }
                }
            }
            item {
                WhiteButton("Add profile") {
                    val n = profiles.size + 1
                    com.netflix.app.data.Repository.upsertProfile(
                        com.netflix.app.data.Profile(
                            id = "p" + System.currentTimeMillis(),
                            name = "Profile $n",
                            color = Color(0xFF2B7BF5),
                            face = n % 4,
                        ),
                    )
                }
            }
        }
        "devices" -> SettingsPage("Registered devices", onBack) {
            item { DeviceRow(Icons.Filled.PhoneAndroid, "This phone", "Android · registered today") }
            item { DeviceRow(Icons.Filled.Tv, "Living room TV", "Smart TV · last used 3 days ago") }
            item { InfoText("Devices are dummy data for this demo.") }
        }
        "account" -> SettingsPage("My Account", onBack) {
            item { NavRow("Name", AppState.profileName) {} }
            item { NavRow("Email", "guest@example.com") {} }
            item { NavRow("Plan", "Prime Standard (demo)") {} }
            item { WhiteButton("Sign out") { Toast.makeText(ctx, "No account in this demo", Toast.LENGTH_SHORT).show() } }
        }
        "subscriptions" -> SettingsPage("Prime and subscriptions", onBack) {
            item {
                Column(Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SB.Surface).padding(20.dp)) {
                    Text("Prime Standard", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Demo plan · no payment details", color = SB.TextDim, fontSize = 15.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Includes HD streaming, downloads on 2 devices and ad-free viewing.", color = Color.White, fontSize = 15.sp)
                }
            }
            item { InfoText("Add-on channels aren't available in this demo.") }
        }
        "help" -> SettingsPage("Help & Feedback", onBack) {
            listOf(
                "Why won't a video play?" to "Check your connection and try again. On the emulator, playback uses a software decoder.",
                "How do downloads work?" to "Tap the download icon on a title or episode. Tap again to pause, and once more to resume.",
                "How do I add a title to my Watchlist?" to "Open the title and tap Watchlist, or use the ⋮ menu on Continue watching.",
            ).forEach { (q, a) -> item { FaqRow(q, a) } }
            item { WhiteButton("Send feedback") { Toast.makeText(ctx, "Thanks! (demo, nothing is sent)", Toast.LENGTH_SHORT).show() } }
        }
        "about" -> SettingsPage("About & Legal", onBack) {
            item { NavRow("Version", "1.0 (demo)") {} }
            item { NavRow("Terms of use", "Demo app, no real service") {} }
            item { NavRow("Open-source licences", "AndroidX, Jetpack Compose, Media3") {} }
            item { InfoText("All titles, artwork and people in this app are fictional. Sample videos are public test streams.") }
        }
        "privacy" -> SettingsPage("Data and Privacy", onBack) {
            item { ToggleRow("Personalised recommendations") }
            item { ToggleRow("Share usage data (demo, nothing is sent)") }
            item {
                WhiteButton("Clear watch history") {
                    Catalog.titles.filter { it.progress != null }.forEach { AppState.hideContinue(it.id) }
                    Toast.makeText(ctx, "Continue watching cleared", Toast.LENGTH_SHORT).show()
                }
            }
        }
        else -> SettingsPage("Settings", onBack) { item { InfoText("Nothing here yet.") } }
    }
    dialog?.let { ChoiceDialog(it) { dialog = null } }
}

/** Radio list page used by Streaming / Download quality, as on the site. */
@Composable
private fun QualityPage(
    title: String,
    intro: String?,
    key: String,
    options: List<Pair<String, String>>,
    onBack: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    val selected = AppState.choices[key]
    LazyColumn(Modifier.fillMaxSize().background(SB.Bg).statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(horizontal = 12.dp).padding(top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(4.dp).size(34.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        if (intro != null) {
            item {
                Text(
                    intro, color = SB.TextDim, fontSize = 14.sp, lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                )
            }
        }
        items(options.size) { i ->
            val (label, desc) = options[i]
            Column(
                Modifier.fillMaxWidth()
                    .clickable { AppState.setChoice(key, label) }
                    .padding(horizontal = 24.dp, vertical = 11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selected == label,
                        onClick = { AppState.setChoice(key, label) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = SB.Accent,
                            unselectedColor = Color(0xFFC7CDD4),
                        ),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    desc, color = SB.TextDim, fontSize = 14.sp, lineHeight = 19.sp,
                    modifier = Modifier.padding(start = 48.dp),
                )
            }
            RowDivider()
        }
        if (footer != null) {
            item {
                Spacer(Modifier.height(8.dp))
                footer()
            }
        }
    }
}

@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize().background(SB.Bg).statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(start = 12.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", tint = Color.White,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(4.dp).size(38.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        content()
    }
}

@Composable
private fun RowDivider() = Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(1.dp).background(SB.Surface2))

@Composable
private fun NavRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = if (subtitle.isNullOrEmpty()) 18.dp else 12.dp)) {
            Text(title, color = Color.White, fontSize = 19.sp)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, color = SB.TextDim, fontSize = 17.sp)
        }
        RowDivider()
    }
}

@Composable
private fun ToggleRow(key: String) {
    val on = AppState.toggles[key] == true
    Column(Modifier.fillMaxWidth().clickable { AppState.setToggle(key, !on) }) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(key, color = Color.White, fontSize = 19.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = on, onCheckedChange = { AppState.setToggle(key, it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = SB.Accent, checkedBorderColor = SB.Accent,
                    uncheckedThumbColor = Color(0xFFE6E6E6), uncheckedTrackColor = SB.Surface2, uncheckedBorderColor = SB.Surface2,
                ),
            )
        }
        RowDivider()
    }
}

@Composable
private fun DeviceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, sub: String) {
    Column {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = SB.Header, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(name, color = Color.White, fontSize = 18.sp)
                Text(sub, color = SB.TextDim, fontSize = 15.sp)
            }
        }
        RowDivider()
    }
}

@Composable
private fun FaqRow(q: String, a: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }) {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(q, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = SB.Header, modifier = Modifier.rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
            Text(a, color = SB.TextDim, fontSize = 16.sp, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp))
        }
        RowDivider()
    }
}

@Composable
private fun InfoText(text: String) {
    Text(text, color = SB.TextDim, fontSize = 15.sp, modifier = Modifier.padding(24.dp))
}

@Composable
private fun WhiteButton(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.Black, fontSize = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
    )
}

@Composable
private fun ChoiceDialog(key: String, onDismiss: () -> Unit) {
    val opts = options[key] ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SB.Surface,
        title = { Text(key, color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                opts.forEach { (o, desc) ->
                    val on = AppState.choices[key] == o
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { AppState.setChoice(key, o); onDismiss() }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(o, color = Color.White, fontSize = 17.sp)
                            if (desc != null) Text(desc, color = SB.TextDim, fontSize = 14.sp)
                        }
                        if (on) Icon(Icons.Filled.Check, null, tint = SB.Accent)
                    }
                }
            }
        },
        confirmButton = { Text("Cancel", color = SB.Accent, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp)) },
    )
}
