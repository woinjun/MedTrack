package com.medtrack.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.medtrack.model.ThemeMode
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.toMochi
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val type=Typography(
    titleLarge=TextStyle(fontSize=21.sp,lineHeight=28.sp,fontWeight=FontWeight.Bold),
    titleMedium=TextStyle(fontSize=17.sp,lineHeight=24.sp,fontWeight=FontWeight.SemiBold),
    bodyLarge=TextStyle(fontSize=16.sp,lineHeight=23.sp),
    bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp),
    bodySmall=TextStyle(fontSize=13.sp,lineHeight=19.sp),
    labelLarge=TextStyle(fontSize=15.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold)
)
private val Light = lightColorScheme(
    primary=Color(0xFF305F91), onPrimary=Color.White,
    primaryContainer=Color(0xFFDCEBF9), onPrimaryContainer=Color(0xFF204D7E),
    secondary=Color(0xFF29577E),secondaryContainer=Color(0xFFDDEBF8),onSecondaryContainer=Color(0xFF29577E),
    background=Color(0xFFF3F6FA),onBackground=Color(0xFF182C42),
    surface=Color.White,onSurface=Color(0xFF182C42),onSurfaceVariant=Color(0xFF54677C),
    surfaceContainer=Color.White,surfaceContainerHigh=Color.White,surfaceContainerHighest=Color.White,
    surfaceVariant=Color(0xFFE3EAF2),outlineVariant=Color(0xFFE3EAF2),outline=Color(0xFF778699)
)
private val Dark = darkColorScheme(
    primary=Color(0xFF9AC9F6),onPrimary=Color(0xFF0A2844),
    primaryContainer=Color(0xFF234766),onPrimaryContainer=Color(0xFF9AC9F6),
    secondary=Color(0xFFABCAFF),secondaryContainer=Color(0xFF243E65),onSecondaryContainer=Color(0xFFABCAFF),
    background=Color(0xFF0D1621),onBackground=Color(0xFFF5F5F7),
    surface=Color(0xFF172534),onSurface=Color(0xFFF5F5F7),onSurfaceVariant=Color(0xFFB4C6D9),
    surfaceContainer=Color(0xFF172534),surfaceContainerHigh=Color(0xFF172534),surfaceContainerHighest=Color(0xFF172534),
    surfaceVariant=Color(0xFF283A4D),outlineVariant=Color(0xFF283A4D),outline=Color(0xFF85858E)
)
object MedTrackStyle {
    val gutter = 16.dp
    val gap = 14.dp
    val panel = MochiRoundedRectangle(22.dp)
    val control = MochiRoundedRectangle(15.dp)
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = .88f, stiffness = 510f)
}
private val rounded=Shapes(extraSmall=MochiRoundedRectangle(10.dp),small=MedTrackStyle.control,medium=MedTrackStyle.panel,large=MochiRoundedRectangle(26.dp),extraLarge=MochiRoundedRectangle(30.dp))

@Composable
fun MedTrackTheme(mode:ThemeMode, content:@Composable ()->Unit) {
    val dark=when(mode){ThemeMode.SYSTEM->isSystemInDarkTheme();ThemeMode.DARK->true;ThemeMode.LIGHT->false}
    // Apply one consistent palette, including components that derive contrast from luminance.
    val scheme=if(dark)Dark else Light
    val palette = androidx.compose.runtime.remember(dark) { scheme.toMochi(dark) }
    MochiTheme(colors = palette, systemBarAppearance = false) {
        MaterialTheme(colorScheme=scheme, typography=type, shapes=rounded, content=content)
    }
}
