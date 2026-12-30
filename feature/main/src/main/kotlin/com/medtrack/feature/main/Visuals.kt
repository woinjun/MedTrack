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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign

internal val lake=Color(0xFF086BE4)
internal val hint:Color @Composable get()=LocalContentColor.current.copy(alpha=.85f)
internal val paperShape=RoundedCornerShape(16.dp)

@Composable
internal fun Segments(labels:List<String>,selected:Int,enabled:Boolean=true,choose:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant,RoundedCornerShape(12.dp)).padding(3.dp)) {
        labels.forEachIndexed {i,label->
            val active=selected==i
            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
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
internal fun Rail(fraction:Float,bright:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(if(bright)7.dp else 5.dp).clip(RoundedCornerShape(10.dp))
        .background(if(bright)LocalContentColor.current.copy(alpha=.12f) else colors.primaryContainer)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight()
            .background(colors.primary,RoundedCornerShape(10.dp)))
    }
}

@Composable
internal fun Caption(text:String)=Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp,lineHeight=20.sp)

internal fun displayMoney(value:Long):String =
    java.text.DecimalFormat("#,##0.##",java.text.DecimalFormatSymbols(java.util.Locale.US))
        .format(value.toBigDecimal().movePointLeft(2)).let {"¥ "+it}
