package com.netflix.app.prime.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import com.netflix.app.ui.theme.AppFont
import androidx.compose.ui.graphics.Color

object SB {
    val Bg = Color(0xFF00050D)
    val Surface = Color(0xFF1A242F)
    val Surface2 = Color(0xFF232F3E)
    val Outline = Color(0xFF3A4553)
    val Header = Color(0xFFC7D0D9)
    val Accent = Color(0xFF1399FF)
    val Text = Color.White
    val TextDim = Color(0xFF9BA7B4)
    val Gold = Color(0xFFFFC94A)
}

@Composable
fun PrimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SB.Accent,
            onPrimary = Color.Black,
            background = SB.Bg,
            onBackground = SB.Text,
            surface = SB.Bg,
            onSurface = SB.Text,
            surfaceVariant = SB.Surface,
            onSurfaceVariant = SB.TextDim,
            surfaceContainer = SB.Surface,
        ),
    ) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = AppFont)) {
            content()
        }
    }
}
