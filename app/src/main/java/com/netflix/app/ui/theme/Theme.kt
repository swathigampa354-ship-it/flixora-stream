package com.netflix.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color

object FxColors {
    val Red = Color(0xFFE50914)
    val RedDark = Color(0xFFB20710)
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF000000)
    val Card = Color(0xFF1F1F1F)
    val Chip = Color(0x33FFFFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    val TextMuted = Color(0xFF808080)
    val Divider = Color(0xFF2A2A2A)
    val Green = Color(0xFF46D369)
    val Blue = Color(0xFF0071EB)
}

private val scheme = darkColorScheme(
    primary = FxColors.Red,
    onPrimary = Color.White,
    background = FxColors.Bg,
    onBackground = Color.White,
    surface = FxColors.Surface,
    onSurface = Color.White,
    surfaceVariant = FxColors.Card,
    onSurfaceVariant = FxColors.TextSecondary,
)

@Composable
fun FlixoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = AppFont)) {
            content()
        }
    }
}
