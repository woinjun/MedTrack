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
    val t=androidx.compose.animation.core.animateFloatAsState(if(dark)1f else 0f,
        androidx.compose.animation.core.tween(250),label="主题切换").value
    val scheme=when(t){
        0f->Light
        1f->Dark
        else->Light.copy(
            primary=androidx.compose.ui.graphics.lerp(Light.primary,Dark.primary,t),
            onPrimary=androidx.compose.ui.graphics.lerp(Light.onPrimary,Dark.onPrimary,t),
            primaryContainer=androidx.compose.ui.graphics.lerp(Light.primaryContainer,Dark.primaryContainer,t),
            onPrimaryContainer=androidx.compose.ui.graphics.lerp(Light.onPrimaryContainer,Dark.onPrimaryContainer,t),
            inversePrimary=androidx.compose.ui.graphics.lerp(Light.inversePrimary,Dark.inversePrimary,t),
            secondary=androidx.compose.ui.graphics.lerp(Light.secondary,Dark.secondary,t),
            onSecondary=androidx.compose.ui.graphics.lerp(Light.onSecondary,Dark.onSecondary,t),
            secondaryContainer=androidx.compose.ui.graphics.lerp(Light.secondaryContainer,Dark.secondaryContainer,t),
            onSecondaryContainer=androidx.compose.ui.graphics.lerp(Light.onSecondaryContainer,Dark.onSecondaryContainer,t),
            tertiary=androidx.compose.ui.graphics.lerp(Light.tertiary,Dark.tertiary,t),
            onTertiary=androidx.compose.ui.graphics.lerp(Light.onTertiary,Dark.onTertiary,t),
            tertiaryContainer=androidx.compose.ui.graphics.lerp(Light.tertiaryContainer,Dark.tertiaryContainer,t),
            onTertiaryContainer=androidx.compose.ui.graphics.lerp(Light.onTertiaryContainer,Dark.onTertiaryContainer,t),
            background=androidx.compose.ui.graphics.lerp(Light.background,Dark.background,t),
            onBackground=androidx.compose.ui.graphics.lerp(Light.onBackground,Dark.onBackground,t),
            surface=androidx.compose.ui.graphics.lerp(Light.surface,Dark.surface,t),
            onSurface=androidx.compose.ui.graphics.lerp(Light.onSurface,Dark.onSurface,t),
            surfaceVariant=androidx.compose.ui.graphics.lerp(Light.surfaceVariant,Dark.surfaceVariant,t),
            onSurfaceVariant=androidx.compose.ui.graphics.lerp(Light.onSurfaceVariant,Dark.onSurfaceVariant,t),
            surfaceTint=androidx.compose.ui.graphics.lerp(Light.surfaceTint,Dark.surfaceTint,t),
            inverseSurface=androidx.compose.ui.graphics.lerp(Light.inverseSurface,Dark.inverseSurface,t),
            inverseOnSurface=androidx.compose.ui.graphics.lerp(Light.inverseOnSurface,Dark.inverseOnSurface,t),
            error=androidx.compose.ui.graphics.lerp(Light.error,Dark.error,t),
            onError=androidx.compose.ui.graphics.lerp(Light.onError,Dark.onError,t),
            errorContainer=androidx.compose.ui.graphics.lerp(Light.errorContainer,Dark.errorContainer,t),
            onErrorContainer=androidx.compose.ui.graphics.lerp(Light.onErrorContainer,Dark.onErrorContainer,t),
            outline=androidx.compose.ui.graphics.lerp(Light.outline,Dark.outline,t),
            outlineVariant=androidx.compose.ui.graphics.lerp(Light.outlineVariant,Dark.outlineVariant,t),
            scrim=androidx.compose.ui.graphics.lerp(Light.scrim,Dark.scrim,t),
            surfaceBright=androidx.compose.ui.graphics.lerp(Light.surfaceBright,Dark.surfaceBright,t),
            surfaceDim=androidx.compose.ui.graphics.lerp(Light.surfaceDim,Dark.surfaceDim,t),
            surfaceContainer=androidx.compose.ui.graphics.lerp(Light.surfaceContainer,Dark.surfaceContainer,t),
            surfaceContainerHigh=androidx.compose.ui.graphics.lerp(Light.surfaceContainerHigh,Dark.surfaceContainerHigh,t),
            surfaceContainerHighest=androidx.compose.ui.graphics.lerp(Light.surfaceContainerHighest,Dark.surfaceContainerHighest,t),
            surfaceContainerLow=androidx.compose.ui.graphics.lerp(Light.surfaceContainerLow,Dark.surfaceContainerLow,t),
            surfaceContainerLowest=androidx.compose.ui.graphics.lerp(Light.surfaceContainerLowest,Dark.surfaceContainerLowest,t)
        )
    }
    MaterialTheme(colorScheme=scheme,typography=type,shapes=rounded,content=content)
}
