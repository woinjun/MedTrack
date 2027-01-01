package com.medtrack.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.medtrack.model.ThemeMode
import androidx.compose.foundation.shape.RoundedCornerShape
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
    primary=Color(0xFF2366BF), onPrimary=Color.White,
    primaryContainer=Color(0xFFE5F0FF), onPrimaryContainer=Color(0xFF004FAB),
    secondary=Color(0xFF1E4378),secondaryContainer=Color(0xFFE1EAFE),onSecondaryContainer=Color(0xFF1E4378),
    background=Color(0xFFEEF3FA),onBackground=Color(0xFF1C293E),
    surface=Color.White,onSurface=Color(0xFF1C293E),onSurfaceVariant=Color(0xFF647184),
    surfaceContainer=Color.White,surfaceContainerHigh=Color.White,surfaceContainerHighest=Color.White,
    surfaceVariant=Color(0xFFE5E9EF),outlineVariant=Color(0xFFE5E9EF),outline=Color(0xFF90909B)
)
private val Dark = darkColorScheme(
    primary=Color(0xFF56ABFF),onPrimary=Color(0xFF031F39),
    primaryContainer=Color(0xFF123456),onPrimaryContainer=Color(0xFF56ABFF),
    secondary=Color(0xFFABCAFF),secondaryContainer=Color(0xFF243E65),onSecondaryContainer=Color(0xFFABCAFF),
    background=Color(0xFF000000),onBackground=Color(0xFFF5F5F7),
    surface=Color(0xFF1C1C1E),onSurface=Color(0xFFF5F5F7),onSurfaceVariant=Color(0xFFB6B6C1),
    surfaceContainer=Color(0xFF1C1C1E),surfaceContainerHigh=Color(0xFF1C1C1E),surfaceContainerHighest=Color(0xFF1C1C1E),
    surfaceVariant=Color(0xFF353539),outlineVariant=Color(0xFF353539),outline=Color(0xFF85858E)
)
private val rounded=Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(18.dp),large=RoundedCornerShape(20.dp))

@Composable
fun MedTrackTheme(mode:ThemeMode, content:@Composable ()->Unit) {
    val dark=when(mode){ThemeMode.SYSTEM->isSystemInDarkTheme();ThemeMode.DARK->true;ThemeMode.LIGHT->false}
    // Apply one consistent palette, including components that derive contrast from luminance.
    val scheme=if(dark)Dark else Light
    MaterialTheme(colorScheme=scheme,typography=type,shapes=rounded,content=content)
}
