package com.example.pixfx.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFF2563FF), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF12306E), onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFF7FA4FF), onSecondary = Color(0xFF05070D),
    secondaryContainer = Color(0xFF16223F), onSecondaryContainer = Color(0xFFDCE6FF),
    background = Color(0xFF05070D), onBackground = Color(0xFFEAF0FF),
    surface = Color(0xFF05070D), onSurface = Color(0xFFEAF0FF),
    surfaceVariant = Color(0xFF0E1526), onSurfaceVariant = Color(0xFF8A94AD),
    surfaceContainerLowest = Color(0xFF03050A), surfaceContainerLow = Color(0xFF0A0F1C),
    surfaceContainer = Color(0xFF0E1526), surfaceContainerHigh = Color(0xFF141D33),
    surfaceContainerHighest = Color(0xFF1B2744),
    outline = Color(0xFF2A3555), outlineVariant = Color(0xFF18213A),
    error = Color(0xFFFF6B6B),
)

private val Light = lightColorScheme(
    primary = Color(0xFF1F57F0), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF0A1B52),
    secondary = Color(0xFF3B5BD9), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE6FF), onSecondaryContainer = Color(0xFF0A1B52),
    background = Color(0xFFF2F5FC), onBackground = Color(0xFF0A1020),
    surface = Color(0xFFF2F5FC), onSurface = Color(0xFF0A1020),
    surfaceVariant = Color(0xFFE8EDF9), onSurfaceVariant = Color(0xFF5A647C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFE8EDF9), surfaceContainerHigh = Color(0xFFDFE6F6),
    surfaceContainerHighest = Color(0xFFD4DDF2),
    outline = Color(0xFF9AA6C4), outlineVariant = Color(0xFFD4DDF2),
    error = Color(0xFFD32F2F),
)

/** themeMode: 0 = sistem, 1 = terang, 2 = gelap. Palet navy + biru elektrik, selaras dengan ikon PixFX. */
@Composable
fun AppTheme(themeMode: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (dark) Dark else Light
    MaterialTheme(colorScheme = scheme) {
        // Warna teks/ikon default; tanpa ini Compose memakai hitam di luar Surface.
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}
