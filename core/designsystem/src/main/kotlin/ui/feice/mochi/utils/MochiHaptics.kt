// MedTrack uses system haptics only, with no Vibrator permission.
// Copyright 2026, mochi-compose contributors
// SPDX-License-Identifier: Apache-2.0

package ui.feice.mochi.utils

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 震动策略。
 * - IosLike（默认）：长按打开（一下清脆的 click）、手指滑过新选项（tick）、确认一个选择（开关拨动、松手选中，轻 click）。
 *   轻点打开、橡皮筋不震，学的是 iOS「少而准」的做法。
 * - Rich：在上面基础上，轻点打开也给一下轻的。
 * - Off：全关。
 */
public enum class MochiHapticProfile { IosLike, Rich, Off }

/** 使用系统触摸反馈，尊重用户的设备设置。 */
public class MochiHaptics internal constructor(private val view: View, private val profile: MochiHapticProfile) {
    private var lastTickAt = 0L

    /** 轻点打开：IosLike 不震 */
    public fun tapOpen() {
        if (profile != MochiHapticProfile.Rich) return
        perform(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** 长按打开：一下 click，像 iOS 的 Haptic Touch */
    public fun longPress() {
        if (profile == MochiHapticProfile.Off) return
        perform(HapticFeedbackConstants.LONG_PRESS)
    }

    /**
     * 手指滑过新选项：一下短促的 tick，24ms 内只震一次，快划时不会连成一串嗡嗡。
     */
    public fun tick() {
        if (profile == MochiHapticProfile.Off) return
        val now = SystemClock.uptimeMillis()
        if (now - lastTickAt < TickGapMillis) return
        lastTickAt = now
        perform(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            },
        )
    }

    /** 确认一个选择（开关拨动、松手选中、选中一个选项）：一下轻 click。IosLike 和 Rich 都震 */
    public fun confirm() {
        if (profile == MochiHapticProfile.Off) return
        perform(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            },
        )
    }

    /**
     * 越过一个「松手就会生效」的阈值：左滑过头会直接删除、下拉面板过头会关闭。
     * 来回越过时每次都震，告诉用户「现在松手会发生什么变了」（iOS 的做法）
     */
    public fun threshold() {
        if (profile == MochiHapticProfile.Off) return
        perform(
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
                else -> HapticFeedbackConstants.VIRTUAL_KEY
            },
        )
    }

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

private const val TickGapMillis = 24L

@Composable
public fun rememberMochiHaptics(profile: MochiHapticProfile = MochiHapticProfile.IosLike): MochiHaptics {
    val view = LocalView.current
    return remember(view, profile) { MochiHaptics(view, profile) }
}
