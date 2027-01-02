package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

internal val mainInsets=PaddingValues(16.dp,4.dp,16.dp,110.dp)
internal val sectionSpacing=Arrangement.spacedBy(12.dp)

internal enum class SummaryKind { Trend, BoardBalance, Sales, Purchase, Inventory, Balance, Performance, Detail }

@Composable
internal fun SummaryCard(kind:SummaryKind,content:@Composable ColumnScope.()->Unit) {
    val colors=MaterialTheme.colorScheme
    val dark=colors.background.luminance()<.45f
    val ink=when {
        kind==SummaryKind.Trend->colors.onSurface
        dark->Color(0xFFF1F6FF)
        kind==SummaryKind.Balance->Color(0xFF323B78)
        kind==SummaryKind.Purchase || kind==SummaryKind.Inventory->Color(0xFF114863)
        else->Color(0xFF163C70)
    }
    val shades=remember(kind,colors.surface,dark){
        when(kind){
            SummaryKind.Trend->SolidColor(colors.surface)
            SummaryKind.BoardBalance->if(dark)SolidColor(Color(0xFF1D395C)) else Brush.linearGradient(listOf(Color(0xFFC0D4FF),Color(0xFFA6BFFF)))
            SummaryKind.Balance->Brush.linearGradient(if(dark)listOf(Color(0xFF262C4B),Color(0xFF353F67)) else listOf(Color(0xFFD1D6FF),Color(0xFFABB6F9)))
            SummaryKind.Purchase,SummaryKind.Inventory->Brush.linearGradient(if(dark)listOf(Color(0xFF123041),Color(0xFF174C60)) else listOf(Color(0xFFB6EDEE),Color(0xFF7DCFDB)))
            else->Brush.linearGradient(if(dark)listOf(Color(0xFF162F50),Color(0xFF204976)) else listOf(Color(0xFFC4E0FF),Color(0xFF8FBEFE)))
        }
    }
    // Keep one baseline for overview cards. Let large accessibility text expand instead of clipping.
    val detail=kind==SummaryKind.Detail
    val scale=LocalDensity.current.fontScale.coerceAtLeast(1f)
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(Modifier.fillMaxWidth().testTag("summary-"+kind.name)
            .heightIn(min=if(detail)0.dp else 208.dp*scale)
            .clip(RoundedCornerShape(22.dp)).background(shades).padding(horizontal=18.dp,vertical=15.dp),
            verticalArrangement=if(detail)Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
            content=content)
    }
}

@Composable
internal fun DateButton(label:String,value:String,change:(String)->Unit) {
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val date=LocalDate.parse(value)
    OutlinedButton({
        android.app.DatePickerDialog(ctx,{_,year,month,day->
            change(LocalDate.of(year,month+1,day).toString())
        },date.year,date.monthValue-1,date.dayOfMonth).show()
    },Modifier.fillMaxWidth()){
        Text(label,Modifier.weight(1f));Text(value)
    }
}
