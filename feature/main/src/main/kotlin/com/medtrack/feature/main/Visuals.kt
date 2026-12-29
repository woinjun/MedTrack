package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medtrack.data.*
import com.medtrack.database.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import kotlinx.coroutines.*

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign

internal val lake=Color(0xFF007479)
internal val seafoam=Color(0xFF91F2D5)
internal val hint=Color(0xFFD7FBF5)
internal val paperShape=RoundedCornerShape(18.dp)

@Composable
internal fun Segments(labels:List<String>,selected:Int,enabled:Boolean=true,choose:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface,RoundedCornerShape(14.dp)).padding(4.dp)) {
        labels.forEachIndexed {i,label->
            val active=selected==i
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                .background(if(active)colors.primaryContainer else Color.Transparent)
                .selectable(active,enabled,Role.RadioButton){choose(i)}
                .heightIn(min=44.dp).padding(3.dp),contentAlignment=Alignment.Center) {
                Text(label,color=if(active)colors.primary else colors.onSurfaceVariant,fontSize=14.sp,
                    fontWeight=if(active)FontWeight.Bold else FontWeight.Normal,textAlign=TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun Rail(fraction:Float,bright:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(if(bright)7.dp else 5.dp).clip(RoundedCornerShape(10.dp))
        .background(if(bright)Color.White.copy(alpha=.22f) else colors.primaryContainer)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f,1f)).fillMaxHeight()
            .background(if(bright)seafoam else colors.primary,RoundedCornerShape(10.dp)))
    }
}

@Composable
internal fun Caption(text:String)=Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp,lineHeight=20.sp)

internal fun displayMoney(value:Long):String =
    java.text.DecimalFormat("#,##0.##",java.text.DecimalFormatSymbols(java.util.Locale.US))
        .format(value.toBigDecimal().movePointLeft(2)).let {"¥ "+it}
