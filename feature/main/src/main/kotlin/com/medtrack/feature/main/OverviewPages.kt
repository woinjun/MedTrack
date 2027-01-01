package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

internal val mainInsets=PaddingValues(16.dp,4.dp,16.dp,110.dp)
internal val sectionSpacing=Arrangement.spacedBy(12.dp)

@Composable
internal fun Hero(modifier:Modifier=Modifier,blue:Boolean=false,purchase:Boolean=false,summary:Boolean=false,performance:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    val dark=MaterialTheme.colorScheme.background.luminance()<.45f
    val ink=when {
        dark->Color(0xFFF1F6FF)
        blue && summary->Color(0xFF323B78)
        purchase->Color(0xFF114863)
        else->Color(0xFF163C70)
    }
    val shades=remember(dark,blue,purchase,summary){
        when {
            blue && !summary->if(dark)listOf(Color(0xFF1D395C),Color(0xFF1D395C)) else listOf(Color(0xFFDCEAFF),Color(0xFFDCEAFF))
            blue->if(dark)listOf(Color(0xFF262C4B),Color(0xFF353F67)) else listOf(Color(0xFFEAEDFF),Color(0xFFD8DFFD))
            purchase->if(dark)listOf(Color(0xFF123041),Color(0xFF174C60)) else listOf(Color(0xFFE0F7FB),Color(0xFFC3E9F5))
            else->if(dark)listOf(Color(0xFF162F50),Color(0xFF204976)) else listOf(Color(0xFFE4F2FF),Color(0xFFCDE5FF))
        }.let {Brush.linearGradient(it)}
    }
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            .background(shades)
            .heightIn(min=if(performance)234.dp else if(summary)196.dp else 0.dp).padding(horizontal=18.dp,vertical=if(summary)15.dp else 12.dp),
            verticalArrangement=if(summary)Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),content=content)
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
