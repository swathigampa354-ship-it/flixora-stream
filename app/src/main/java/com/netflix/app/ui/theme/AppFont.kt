package com.netflix.app.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.netflix.app.R

/**
 * The app's own typeface (Roboto Flex, bundled in res/font).
 *
 * The UI used to fall back to the device's default family, so phones with a
 * custom system font (wider glyphs, different metrics) changed every screen.
 * Rendering from a bundled font keeps the layout identical on every device;
 * each weight is pinned on the variable font's weight axis.
 */
private fun roboto(weight: FontWeight, axis: Int) = Font(
    resId = R.font.roboto_flex,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(axis)),
)

val AppFont = FontFamily(
    roboto(FontWeight.Normal, 400),
    roboto(FontWeight.Medium, 500),
    roboto(FontWeight.SemiBold, 600),
    roboto(FontWeight.Bold, 700),
    roboto(FontWeight.ExtraBold, 800),
    roboto(FontWeight.Black, 900),
)
