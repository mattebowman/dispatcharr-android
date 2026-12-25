package com.dispatcharr.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dispatcharr-ish palette: deep teal primary, warm amber accent.
private val Teal200 = Color(0xFF80CBC4)
private val Teal500 = Color(0xFF00897B)
private val Teal800 = Color(0xFF00574B)
private val Amber700 = Color(0xFFFFB300)
private val DarkSurface = Color(0xFF121C1B)
private val LightSurface = Color(0xFFFBFDFC)

private val DarkColors = darkColorScheme(
    primary = Teal200,
    secondary = Amber700,
    surface = DarkSurface,
)

private val LightColors = lightColorScheme(
    primary = Teal500,
    secondary = Amber700,
    surface = LightSurface,
)

@Composable
fun DispatcharrTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
