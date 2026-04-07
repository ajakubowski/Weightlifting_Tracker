package com.codex.weightliftingtracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2C5F5D),
    onPrimary = Color(0xFFF7F3EC),
    secondary = Color(0xFF5F7D7B),
    onSecondary = Color.White,
    background = Color(0xFFF4EFE6),
    onBackground = Color(0xFF1F2421),
    surface = Color(0xFFFFFAF4),
    onSurface = Color(0xFF1F2421),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FD1C6),
    onPrimary = Color(0xFF0D2A28),
    secondary = Color(0xFFB7CCC8),
    background = Color(0xFF121714),
    onBackground = Color(0xFFE8E1D6),
    surface = Color(0xFF1B211E),
    onSurface = Color(0xFFE8E1D6),
)

@Composable
fun WeightliftingTrackerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (false) DarkColors else LightColors,
        typography = TrackerTypography,
        content = content,
    )
}
