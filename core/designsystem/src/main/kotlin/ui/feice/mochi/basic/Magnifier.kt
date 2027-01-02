// Copyright 2026, mochi-compose contributors
// SPDX-License-Identifier: Apache-2.0

// Extracted for MedTrack
package ui.feice.mochi.basic
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.*
import ui.feice.mochi.theme.MochiIcon
@Composable
internal fun MagnifierGlyph(color: Color, glyphSize: Dp = 18.dp) {
    MochiIcon("search", Modifier.size(glyphSize), tint = color) { slot ->
        Canvas(slot) {
            val s = size.width
            val stroke = Stroke(s * 0.11f, cap = StrokeCap.Round)
            drawCircle(color, radius = s * 0.3f, center = Offset(s * 0.43f, s * 0.43f), style = stroke)
            drawLine(color, Offset(s * 0.66f, s * 0.66f), Offset(s * 0.88f, s * 0.88f), strokeWidth = s * 0.11f, cap = StrokeCap.Round)
        }
    }
}
