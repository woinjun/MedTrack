package com.medtrack.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.medtrack.model.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF2463EB), onPrimary = Color.White,
    primaryContainer = Color(0xFFE7EFFF), onPrimaryContainer = Color(0xFF163369),
    background = Color(0xFFF3F6FC), surface = Color(0xFFF9FAFE),
    surfaceContainer = Color.White, onSurface = Color(0xFF172D4C),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFAAC7FF), onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF233D64), onPrimaryContainer = Color(0xFFD6E4FF),
    background = Color(0xFF101A2C), surface = Color(0xFF152237),
    surfaceContainer = Color(0xFF1B2940), onSurface = Color(0xFFE7EFFF),
)

@Composable
fun MedTrackTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
