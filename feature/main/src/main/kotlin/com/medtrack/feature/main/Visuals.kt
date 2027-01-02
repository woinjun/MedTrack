package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import androidx.compose.foundation.selection.selectable
import ui.feice.mochi.shape.MochiRoundedRectangle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign

internal val lake=Color(0xFF305F91)
internal val hint:Color @Composable get()=LocalContentColor.current.copy(alpha=.85f)
internal val paperShape=com.medtrack.designsystem.MedTrackStyle.panel

@Composable
internal fun Segments(labels:List<String>,selected:Int,enabled:Boolean=true,choose:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.2f && labels.all { it.length <= 5 } && selected in labels.indices) {
        ui.feice.mochi.basic.MochiSegmentedControl(selected, choose, labels, Modifier.fillMaxWidth(), enabled,
            colors=ui.feice.mochi.basic.MochiSegmentedDefaults.colors(track=colors.surfaceVariant, thumb=colors.surface, selectedContent=colors.primary,content=colors.onSurfaceVariant),
            behavior=ui.feice.mochi.basic.MochiSegmentedDefaults.behavior(height=46.dp, segmentPadding=4.dp, pressScale=1.02f,gel=.2f))
        return
    }
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant,MochiRoundedRectangle(12.dp)).padding(3.dp)) {
        labels.forEachIndexed {i,label->
            val active=selected==i
            Box(Modifier.weight(1f).clip(MochiRoundedRectangle(9.dp))
                .background(if(active)colors.surface else Color.Transparent)
                .selectable(active,enabled,Role.RadioButton){choose(i)}
                .heightIn(min=40.dp).padding(3.dp),contentAlignment=Alignment.Center) {
                Text(label,color=if(active)colors.onSurface else colors.onSurfaceVariant,fontSize=14.sp,
                    fontWeight=if(active)FontWeight.Bold else FontWeight.Normal,textAlign=TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun Caption(text:String)=Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp,lineHeight=20.sp)

internal fun displayMoney(value:Long):String =
    java.text.DecimalFormat(if(value%100L==0L)"#,##0" else "#,##0.00",java.text.DecimalFormatSymbols(java.util.Locale.US))
        .format(value.toBigDecimal().movePointLeft(2)).let {"¥"+it}

internal fun displayQty(value:Long)=java.text.DecimalFormat("#,##0.###",java.text.DecimalFormatSymbols(java.util.Locale.US)).format(java.math.BigDecimal.valueOf(value,3))
