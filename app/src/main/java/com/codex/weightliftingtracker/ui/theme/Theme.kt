package com.codex.weightliftingtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF215E58),
    primaryContainer = Color(0xFFCDEAE1),
    onPrimaryContainer = Color(0xFF103C36),
    secondaryContainer = Color(0xFFCCE7DE),
    onSecondaryContainer = Color(0xFF123B36),
    surfaceContainer = Color(0xFFF8FAF8),
    surfaceVariant = Color(0xFFE3EBE7),
    onSurfaceVariant = Color(0xFF43524E),
    outline = Color(0xFF697B75),
    outlineVariant = Color(0xFFCAD6D0),
    tertiary = Color(0xFF985414),
    onPrimary = Color(0xFFF7F3EC),
    secondary = Color(0xFF5F7D7B),
    onSecondary = Color.White,
    background = Color(0xFFF2F5F3),
    onBackground = Color(0xFF1F2421),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2421),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FD1C6),
    primaryContainer = Color(0xFF204C47),
    onPrimaryContainer = Color(0xFFCEEFE5),
    secondaryContainer = Color(0xFF304F48),
    onSecondaryContainer = Color(0xFFCEEFE5),
    surfaceContainer = Color(0xFF1B241F),
    surfaceVariant = Color(0xFF2B3833),
    onSurfaceVariant = Color(0xFFC3D3CC),
    tertiary = Color(0xFFFFB974),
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
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = TrackerTypography,
        content = content,
    )
}
