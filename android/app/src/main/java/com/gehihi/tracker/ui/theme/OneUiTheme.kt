package com.gehihi.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OneUiCanvasDark = Color(0xFF0A0C10)
val OneUiCardDark = Color(0xFF171A21)
val OneUiCardLight = Color(0xFFFFFFFF)
val OneUiCanvasLight = Color(0xFFF2F4F8)
val OneUiBlue = Color(0xFF3B82F6)
val OneUiSky = Color(0xFF38BDF8)
val OneUiIndigo = Color(0xFF818CF8)
val OneUiEmerald = Color(0xFF10B981)
val OneUiAmber = Color(0xFFF59E0B)
val OneUiCoral = Color(0xFFEF4444)

private val DarkScheme = darkColorScheme(
    primary = OneUiBlue,
    onPrimary = Color.White,
    secondary = OneUiSky,
    background = OneUiCanvasDark,
    onBackground = Color(0xFFF5F7FA),
    surface = OneUiCardDark,
    onSurface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFF222733),
    onSurfaceVariant = Color(0xFF9CA8BC),
    outline = Color(0xFF2E3545),
)

private val LightScheme = lightColorScheme(
    primary = OneUiBlue,
    onPrimary = Color.White,
    secondary = OneUiSky,
    background = OneUiCanvasLight,
    onBackground = Color(0xFF111827),
    surface = OneUiCardLight,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE9EEF5),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFD1D9E6),
)

@Composable
fun GehihiOneUiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content,
    )
}
