package com.example.pixfx.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFFFFFFFF), onPrimary = Color(0xFF0B0B0C),
    primaryContainer = Color(0xFF2E2E32), onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFD0D0D6), onSecondary = Color(0xFF0B0B0C),
    secondaryContainer = Color(0xFF2E2E32), onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF0B0B0C), onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF0B0B0C), onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1B1B1E), onSurfaceVariant = Color(0xFFA0A0A8),
    surfaceContainerLowest = Color(0xFF080809), surfaceContainerLow = Color(0xFF121214),
    surfaceContainer = Color(0xFF1A1A1D), surfaceContainerHigh = Color(0xFF242427),
    surfaceContainerHighest = Color(0xFF2E2E32),
    outline = Color(0xFF55555C), outlineVariant = Color(0xFF2E2E32),
    error = Color(0xFFFF6B6B),
)

private val Light = lightColorScheme(
    primary = Color(0xFF0B0B0C), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E4E7), onPrimaryContainer = Color(0xFF0B0B0C),
    secondary = Color(0xFF3A3A40), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E4E7), onSecondaryContainer = Color(0xFF0B0B0C),
    background = Color(0xFFF6F6F7), onBackground = Color(0xFF0B0B0C),
    surface = Color(0xFFF6F6F7), onSurface = Color(0xFF0B0B0C),
    surfaceVariant = Color(0xFFEDEDEF), onSurfaceVariant = Color(0xFF5E5E66),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDEDEF), surfaceContainerHigh = Color(0xFFE4E4E7),
    surfaceContainerHighest = Color(0xFFDADADE),
    outline = Color(0xFF9A9AA2), outlineVariant = Color(0xFFDADADE),
    error = Color(0xFFD32F2F),
)

/** themeMode: 0 = sistem, 1 = terang, 2 = gelap. Palet hitam-putih agar serasi dengan ikon. */
@Composable
fun AppTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
