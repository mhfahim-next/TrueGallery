package com.truegallery.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Near-neutral surfaces so the photos carry the colour; green only marks what can be acted on.
private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4D), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFEBE2), onPrimaryContainer = Color(0xFF05382E),
    secondary = Color(0xFF4B635B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEBE5), onSecondaryContainer = Color(0xFF0B3A30),
    background = Color(0xFFFBFCFB), onBackground = Color(0xFF171C1A),
    surface = Color(0xFFFBFCFB), onSurface = Color(0xFF171C1A),
    surfaceVariant = Color(0xFFE6EBE8), onSurfaceVariant = Color(0xFF4A5450),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F7F6),
    surfaceContainer = Color(0xFFF0F3F1), surfaceContainerHigh = Color(0xFFEAEEEC),
    surfaceContainerHighest = Color(0xFFE4E9E6),
    outline = Color(0xFF75807B), outlineVariant = Color(0xFFCBD2CE),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF86D6C2), onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF14503F), onPrimaryContainer = Color(0xFFCFEBE2),
    secondary = Color(0xFFB2CCC3), onSecondary = Color(0xFF1D352D),
    secondaryContainer = Color(0xFF25443B), onSecondaryContainer = Color(0xFFD3EBE2),
    background = Color(0xFF0E1210), onBackground = Color(0xFFE2E7E4),
    surface = Color(0xFF0E1210), onSurface = Color(0xFFE2E7E4),
    surfaceVariant = Color(0xFF39423E), onSurfaceVariant = Color(0xFFB6C0BB),
    surfaceContainerLowest = Color(0xFF090C0B), surfaceContainerLow = Color(0xFF141917),
    surfaceContainer = Color(0xFF191F1C), surfaceContainerHigh = Color(0xFF232A27),
    surfaceContainerHighest = Color(0xFF2E3532),
    outline = Color(0xFF87918C), outlineVariant = Color(0xFF39423E),
)

@Composable
fun GalleryTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
