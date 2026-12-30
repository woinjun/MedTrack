package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

internal val mainInsets=PaddingValues(16.dp,4.dp,16.dp,110.dp)
internal val sectionSpacing=Arrangement.spacedBy(12.dp)

@Composable
internal fun Hero(blue:Boolean=false,modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(modifier.fillMaxWidth().clip(paperShape).background(Brush.linearGradient(if(blue)listOf(Color(0xFF264B85),Color(0xFF406AB0)) else listOf(Color(0xFF006468),Color(0xFF087E82)))).padding(horizontal=18.dp,vertical=15.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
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
