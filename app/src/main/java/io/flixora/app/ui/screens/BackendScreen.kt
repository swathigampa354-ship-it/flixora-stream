package io.flixora.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.flixora.app.BuildConfig
import io.flixora.app.core.config.BackendSettings
import io.flixora.app.data.Catalogue
import io.flixora.app.ui.Nav
import io.flixora.app.ui.components.AppIcons
import io.flixora.app.ui.theme.FxColors
import kotlinx.coroutines.launch

/**
 * Settings → Backend.
 *
 * The app is account-free and ships no credentials, so the only thing that can
 * be "not configured" is the URL of its own Worker. This screen makes that
 * fixable on-device: paste the deployment URL, test it, save it, and the
 * catalogue reloads. Nothing secret is entered here — the TMDB/Wyzie keys live
 * in Worker secrets and never reach the phone.
 */
@Composable
fun BackendScreen(nav: Nav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var field by remember { mutableStateOf(BackendSettings.savedUrl() ?: BackendSettings.compileTimeUrl) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var resultOk by remember { mutableStateOf(false) }

    fun testAndSave() {
        val cleaned = BackendSettings.normalise(field)
        field = cleaned
        if (!BackendSettings.isUsable(cleaned)) {
            resultOk = false
            result = "That isn't a usable URL. Use the https://… address of your Worker."
            return
        }
        testing = true
        result = null
        scope.launch {
            val check = runCatching { io.flixora.app.core.network.BackendClient.healthCheck(cleaned) }
            testing = false
            check.onSuccess { healthy ->
                if (healthy) {
                    BackendSettings.save(cleaned)
                    resultOk = true
                    result = "Saved. Reloading the catalogue…"
                    Catalogue.clear()
                    scope.launch { Catalogue.home(refresh = true) }
                } else {
                    resultOk = false
                    result = "The URL answered, but not like the Flixora Worker. Check /health."
                }
            }.onFailure { error ->
                resultOk = false
                result = "Couldn't reach that URL: ${error.message ?: "unknown error"}"
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable { nav.back() },
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Back, "Back", tint = Color.White, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.width(8.dp))
                Text("Backend", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "Flixora has no accounts and no keys on the device. It reads its catalogue from a small " +
                    "Cloudflare Worker that holds the TMDB and Wyzie credentials. Point the app at your " +
                    "deployment below.",
                color = FxColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )

            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                label = { Text("Worker base URL") },
                placeholder = { Text("https://flixora-api.<you>.workers.dev") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = FxColors.Red,
                    unfocusedBorderColor = Color(0xFF3A3A3A),
                    focusedLabelColor = FxColors.Red,
                    unfocusedLabelColor = FxColors.TextSecondary,
                    cursorColor = FxColors.Red,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (testing) Color(0xFF4A4A4A) else Color.White)
                    .clickable(enabled = !testing) { testAndSave() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (testing) "Testing…" else "Test and save",
                    color = if (testing) Color.White else Color.Black,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            result?.let { message ->
                Spacer(Modifier.height(12.dp))
                Text(
                    message,
                    color = if (resultOk) Color(0xFF81C784) else Color(0xFFFF8A80),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }

            Spacer(Modifier.height(26.dp))
            Text("Current status", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            StatusLine("Using", BackendSettings.effectiveUrl().ifEmpty { "not configured" })
            StatusLine("Source", if (BackendSettings.isOverridden()) "saved on this device" else "build-time default")
            StatusLine("Build", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            StatusLine("Package", BuildConfig.APPLICATION_ID)

            if (BackendSettings.isOverridden()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "Reset to build default",
                    color = FxColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                        .clickable {
                            BackendSettings.clear()
                            field = BackendSettings.compileTimeUrl
                            resultOk = true
                            result = "Reset. The build-time default is now in use."
                        }
                        .padding(vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                "Why no key field? The TMDB access token and the Wyzie key live only inside the Worker's " +
                    "encrypted secrets. Putting them in the APK would hand them to anyone who unzips it, " +
                    "so the app deliberately cannot store them.",
                color = FxColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(60.dp))
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = FxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.width(84.dp))
        Text(value, color = Color.White, fontSize = 13.sp)
    }
}
