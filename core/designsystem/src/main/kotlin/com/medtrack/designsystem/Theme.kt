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
    bodyLarge=TextStyle(fontSize=15.sp,lineHeight=22.sp),
    bodyMedium=TextStyle(fontSize=14.sp,lineHeight=21.sp),
    bodySmall=TextStyle(fontSize=13.sp,lineHeight=19.sp),
    labelLarge=TextStyle(fontSize=15.sp,lineHeight=21.sp,fontWeight=FontWeight.SemiBold)
)
private val Light = lightColorScheme(
    primary=Color(0xFF007479), onPrimary=Color.White,
    primaryContainer=Color(0xFFDBF2ED), onPrimaryContainer=Color(0xFF006468),
    secondary=Color(0xFF365FB6),secondaryContainer=Color(0xFFE1EAFE),onSecondaryContainer=Color(0xFF365FB6),
    background=Color(0xFFF2F6F8),onBackground=Color(0xFF17313F),
    surface=Color.White,onSurface=Color(0xFF17313F),onSurfaceVariant=Color(0xFF587080),
    surfaceContainer=Color.White,surfaceContainerHigh=Color.White,surfaceContainerHighest=Color.White,
    surfaceVariant=Color(0xFFE3EBEF),outlineVariant=Color(0xFFE3EBEF),outline=Color(0xFF829BA4)
)
private val Dark = darkColorScheme(
    primary=Color(0xFF69DDD3),onPrimary=Color(0xFF003B3E),
    primaryContainer=Color(0xFF153D40),onPrimaryContainer=Color(0xFF69DDD3),
    secondary=Color(0xFFABCAFF),secondaryContainer=Color(0xFF243E65),onSecondaryContainer=Color(0xFFABCAFF),
    background=Color(0xFF101A20),onBackground=Color(0xFFEEF6FA),
    surface=Color(0xFF1D2B34),onSurface=Color(0xFFEEF6FA),onSurfaceVariant=Color(0xFFABC1CD),
    surfaceContainer=Color(0xFF1D2B34),surfaceContainerHigh=Color(0xFF1D2B34),surfaceContainerHighest=Color(0xFF1D2B34),
    surfaceVariant=Color(0xFF34444C),outlineVariant=Color(0xFF34444C),outline=Color(0xFF728895)
)
private val rounded=Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(18.dp),large=RoundedCornerShape(20.dp))

@Composable
fun MedTrackTheme(mode:ThemeMode, content:@Composable ()->Unit) {
    val dark=when(mode){ThemeMode.SYSTEM->isSystemInDarkTheme();ThemeMode.DARK->true;ThemeMode.LIGHT->false}
    MaterialTheme(colorScheme=if(dark) Dark else Light,typography=type,shapes=rounded,content=content)
}
