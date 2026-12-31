package com.chess4me.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF16181D)
val Surface = Color(0xFF20232A)
val SurfaceElevated = Color(0xFF2A2E37)
val Accent = Color(0xFF64B5F6)
val AccentSoft = Color(0xFF263746)
val BoardLight = Color(0xFFEBECD0)
val BoardDark = Color(0xFF779556)
val LastMoveHighlight = Color(0xFFF6F669)
val BestMoveHighlight = Color(0xFF66D9E8)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF0A1C2A),
    secondary = AccentSoft,
    background = Background,
    onBackground = Color(0xFFECEEF2),
    surface = Surface,
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = Color(0xFFB4BAC6),
    error = Color(0xFFEF5350),
    onError = Color.White
)

@Composable
fun Chess4MeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
