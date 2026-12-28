package com.dispatcharr.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * TiviMate-inspired palette: near-black blue-tinted surfaces, a vivid blue
 * accent for selection/controls, amber kept only for favorites.
 */
val TiviBlue = Color(0xFF2E7CF6) // accent (buttons, selection, seek slider)
val TiviBlueBright = Color(0xFF7BAAFF) // brighter accent for dark backgrounds
private val BgDark = Color(0xFF0B0F16) // app background (near-black, blue-tinted)
private val SurfaceDark = Color(0xFF141B26) // cards, list rows
private val LiftedDark = Color(0xFF1D2735) // nav bar, pressed/selected surfaces
private val BgLight = Color(0xFFF2F6FC)
private val SurfaceLight = Color(0xFFFFFFFF)
private val LiftedLight = Color(0xFFE3EBF5)

private val DarkColors = darkColorScheme(
    primary = TiviBlueBright,
    secondary = Color(0xFFFFB74D),
    background = BgDark,
    surface = SurfaceDark,
    surfaceVariant = LiftedDark,
    onPrimary = Color(0xFF06101F),
    onBackground = Color(0xFFE8EDF5),
    onSurface = Color(0xFFE8EDF5),
)

private val LightColors = lightColorScheme(
    primary = TiviBlue,
    secondary = Color(0xFFE89300),
    background = BgLight,
    surface = SurfaceLight,
    surfaceVariant = LiftedLight,
)

/** Surface tint used for selected/highlighted rows (TiviMate-style selection). */
val SelectionTint = Color(0xFF24344D)

/** Grid row / timeline background (dark-tuned, fine in both modes). */
val SurfaceRow = Color(0xFF10151F)

/** Lifted surface for selected rows and detail headers. */
val SurfaceHigh = Color(0xFF1D2735)

@Composable
fun DispatcharrTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val colors = if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
