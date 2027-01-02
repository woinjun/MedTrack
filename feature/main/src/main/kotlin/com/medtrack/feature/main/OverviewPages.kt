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
import ui.feice.mochi.shape.MochiRoundedRectangle
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

internal val mainInsets=com.medtrack.designsystem.MedTrackStyle.gutter.let { PaddingValues(it,6.dp,it,106.dp) }
internal val sectionSpacing=Arrangement.spacedBy(com.medtrack.designsystem.MedTrackStyle.gap)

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
            SummaryKind.BoardBalance->if(dark)SolidColor(Color(0xFF1D395C)) else Brush.linearGradient(listOf(Color(0xFFEAEDF9),Color(0xFFCFDDF5)))
            SummaryKind.Balance->Brush.linearGradient(if(dark)listOf(Color(0xFF262C4B),Color(0xFF353F67)) else listOf(Color(0xFFE4E9FA),Color(0xFFC7D6F3)))
            SummaryKind.Purchase,SummaryKind.Inventory->Brush.linearGradient(if(dark)listOf(Color(0xFF123041),Color(0xFF174C60)) else listOf(Color(0xFFE1F4F2),Color(0xFFB1E1E2)))
            else->Brush.linearGradient(if(dark)listOf(Color(0xFF162F50),Color(0xFF204976)) else listOf(Color(0xFFE1F0FC),Color(0xFFB8D9F4)))
        }
    }
    // Keep one baseline for overview cards. Let large accessibility text expand instead of clipping.
    val detail=kind==SummaryKind.Detail
    val scale=LocalDensity.current.fontScale.coerceAtLeast(1f)
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(Modifier.fillMaxWidth().testTag("summary-"+kind.name)
            .heightIn(min=if(detail)0.dp else 208.dp*scale)
            .clip(MochiRoundedRectangle(22.dp)).background(shades).padding(horizontal=18.dp,vertical=15.dp),
            verticalArrangement=if(detail)Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween,
            content=content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(label:String,value:String,change:(String)->Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Surface(onClick = { open=true }, shape = com.medtrack.designsystem.MedTrackStyle.control,
        color=MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min=54.dp).padding(horizontal=15.dp),
            horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Icon(Lucide.Event,null,Modifier.size(21.dp),tint=MaterialTheme.colorScheme.primary)
            Text(label,Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
            Text(value,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
            Icon(Lucide.KeyboardArrowRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if(open) {
        // Material represents calendar days at midnight UTC, regardless of the device time zone.
        val date=LocalDate.parse(value)
        val state=rememberDatePickerState(initialSelectedDateMillis=date.toEpochDay()*86_400_000L,
            yearRange=minOf(date.year,1900)..maxOf(date.year,2100))
        DatePickerDialog(onDismissRequest={open=false},confirmButton={
            TextButton({state.selectedDateMillis?.let {change(LocalDate.ofEpochDay(it/86_400_000L).toString())};open=false},
                enabled=state.selectedDateMillis!=null){Text("确定")}
        },dismissButton={TextButton({open=false}){Text("取消")}}) {
            DatePicker(state, title=null, headline=null, showModeToggle=false)
        }
    }
}
