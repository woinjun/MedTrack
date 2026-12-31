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
        blue->Color(0xFF1E4378)
        purchase->Color(0xFF193E72)
        else->Color(0xFF143965)
    }
    val wash=when {
        blue->if(dark)Color(0xFF1D395C) else Color(0xFFDCEAFF)
        purchase->if(dark)Color(0xFF203E60) else Color(0xFFCDDEFA)
        else->if(dark)Color(0xFF25476B) else Color(0xFFD5EAFF)
    }
    val base=if(dark)Color(0xFF1A304C) else Color.White
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(if(blue)wash else androidx.compose.ui.graphics.lerp(base,wash,.52f),wash)))
            .heightIn(min=if(performance)234.dp else if(summary)196.dp else 0.dp).padding(horizontal=18.dp,vertical=if(performance)16.dp else 12.dp),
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
