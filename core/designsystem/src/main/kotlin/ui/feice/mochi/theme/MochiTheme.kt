// Adapted for MedTrack: Android SDK 35, host theme and standard collections.
// Copyright 2026, mochi-compose contributors
// SPDX-License-Identifier: Apache-2.0

package ui.feice.mochi.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** 直接给一套配色的版本；[materials]、[shadows] 默认沿用外层提供的 */
@Composable
public fun MochiTheme(
    colors: MochiColorScheme,
    textStyles: MochiTextStyles = defaultTextStyles(),
    shapes: MochiShapes = defaultShapes(),
    motionScheme: MochiMotionScheme = defaultMotionScheme(),
    systemBarAppearance: Boolean = true,
    materials: MochiMaterials = LocalMochiMaterials.current,
    shadows: MochiShadows = LocalMochiShadows.current,
    content: @Composable () -> Unit,
) {
    if (systemBarAppearance) MochiSystemBarsEffect(colors.isDark)
    CompositionLocalProvider(
        LocalMochiColorScheme provides colors,
        LocalMochiTextStyles provides textStyles,
        LocalMochiShapes provides shapes,
        LocalMochiMotionScheme provides motionScheme,
        LocalMochiMaterials provides materials,
        LocalMochiShadows provides shadows,
        LocalContentColor provides colors.onSurface,
        LocalTextStyle provides textStyles.bodyLarge,
        content = content,
    )
}

/** 在组件里读主题：`MochiTheme.colorScheme.primary`、`MochiTheme.textStyles.bodyLarge`… */
public object MochiTheme {
    public val colorScheme: MochiColorScheme
        @Composable @ReadOnlyComposable
        get() = LocalMochiColorScheme.current

    public val textStyles: MochiTextStyles
        @Composable @ReadOnlyComposable
        get() = LocalMochiTextStyles.current

    public val shapes: MochiShapes
        @Composable @ReadOnlyComposable
        get() = LocalMochiShapes.current

    public val motionScheme: MochiMotionScheme
        @Composable @ReadOnlyComposable
        get() = LocalMochiMotionScheme.current

    /** 浮在内容上的栏用纯色还是玻璃，见 [MochiMaterials] */
    public val materials: MochiMaterials
        @Composable @ReadOnlyComposable
        get() = LocalMochiMaterials.current

    /** 阴影档位，见 [MochiShadows] */
    public val shadows: MochiShadows
        @Composable @ReadOnlyComposable
        get() = LocalMochiShadows.current
}

// 没包 MochiTheme 时也能用：默认浅色配色和默认 token
internal val LocalMochiColorScheme = staticCompositionLocalOf { lightColorScheme() }
internal val LocalMochiTextStyles = staticCompositionLocalOf { defaultTextStyles() }
internal val LocalMochiShapes = staticCompositionLocalOf { defaultShapes() }
internal val LocalMochiMotionScheme = staticCompositionLocalOf { defaultMotionScheme() }

/** 当前内容（文字、图标）的颜色，容器组件会按自己的背景色改写它 */
public val LocalContentColor: androidx.compose.runtime.ProvidableCompositionLocal<Color> =
    androidx.compose.runtime.compositionLocalOf { Color.Black }

/** 当前默认文字样式 */
public val LocalTextStyle: androidx.compose.runtime.ProvidableCompositionLocal<TextStyle> =
    androidx.compose.runtime.compositionLocalOf { TextStyle.Default }
