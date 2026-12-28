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
fun MedTrackTheme(mode: ThemeMode, accent:String="BLUE", font:Int=100, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val base=if(dark) Dark else Light
    val colors=when(accent) {
        "TEAL" -> if(dark) base.copy(primary=Color(0xFF70D6C1),onPrimary=Color(0xFF003831),
            primaryContainer=Color(0xFF054E47),onPrimaryContainer=Color(0xFFB3F5E7))
            else base.copy(primary=Color(0xFF006B5D),primaryContainer=Color(0xFFD4F5EE),onPrimaryContainer=Color(0xFF053E35))
        "VIOLET" -> if(dark) base.copy(primary=Color(0xFFD2BCFF),onPrimary=Color(0xFF35105C),
            primaryContainer=Color(0xFF493263),onPrimaryContainer=Color(0xFFF1DEFF))
            else base.copy(primary=Color(0xFF6941AA),primaryContainer=Color(0xFFEFE5FF),onPrimaryContainer=Color(0xFF40206B))
        else -> base
    }
    val density=androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density,density.fontScale*font/100f)
    ) { MaterialTheme(colorScheme=colors,content=content) }
}
