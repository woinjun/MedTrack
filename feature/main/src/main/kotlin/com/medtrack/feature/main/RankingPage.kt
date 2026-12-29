package com.medtrack.feature.main

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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

@Composable
internal fun Sales15(rows:List<Sale>,names:Map<String,String>,products:List<Product>) {
    var start by rememberSaveable {mutableStateOf(YearMonth.now().atDay(1).toString())}
    var end by rememberSaveable {mutableStateOf(YearMonth.now().atEndOfMonth().toString())}
    var byProduct by rememberSaveable {mutableStateOf(false)}
    var filter by rememberSaveable {mutableStateOf("")}
    var hospital by rememberSaveable {mutableStateOf("")}
    var ascending by rememberSaveable {mutableStateOf(false)}
    var choosing by rememberSaveable {mutableStateOf(false)}
    val range=remember(rows,start,end) {
        val a=LocalDate.parse(start);val b=LocalDate.parse(end)
        rows.filter {it.inside(a,b)}
    }
    val hospitals=remember(rows){rows.associate {it.hospital to it.hospitalName}}
    val labels=remember(products){products.associate {it.id to it.label()}}
    val choices=if(byProduct)hospitals else labels
    val selected=remember(range,filter,hospital,byProduct) {
        range.filter {(hospital=="" || it.hospital==hospital) && (filter=="" || filter==if(byProduct)it.hospital else it.product)}
    }
    val groups=remember(selected,ascending,hospital,byProduct) {
        selected.groupBy {it.unit}.mapValues {(_,sales)->
            val ranks=sales.groupBy {when {hospital!=""->it.customer;byProduct->it.product;else->it.hospital}}
                .mapValues {(_,list)->list.sumOf {it.quantity.toBigDecimal()}.movePointLeft(3)}
                .entries.sortedByDescending {it.value}
            if(ascending) ranks.reversed() else ranks
        }
    }
    fun change(m:YearMonth){start=m.atDay(1).toString();end=m.atEndOfMonth().toString()}
    BackHandler(hospital!=""){hospital=""}
    val colors=MaterialTheme.colorScheme
    val scroll=rememberLazyListState()
    LaunchedEffect(hospital,byProduct){scroll.scrollToItem(0)}
    LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=inset15) {
        item {
            val month=YearMonth.from(LocalDate.parse(start))
            Row(Modifier.fillMaxWidth().background(colors.surface,RoundedCornerShape(14.dp)),verticalAlignment=Alignment.CenterVertically) {
                IconButton({change(month.minusMonths(1))}){Icon(Icons.Outlined.KeyboardArrowLeft,"上个月",tint=colors.primary)}
                TextButton({choosing=true},Modifier.weight(1f)) {
                    Text(if(start==month.atDay(1).toString() && end==month.atEndOfMonth().toString()) "${month.year} 年 ${month.monthValue} 月 ▾" else start+" 至 "+end)
                }
                IconButton({change(month.plusMonths(1))}){Icon(Icons.Outlined.KeyboardArrowRight,"下个月",tint=colors.primary)}
            }
        }
        if(hospital!="")item {TextButton({hospital=""}){Text("‹ 返回排行　"+hospitals[hospital].orEmpty())}}
        item {
            Spacer(Modifier.height(14.dp))
            Caption(if(hospital=="") "期间销量" else "医生销量")
            Text(selected.totals(),fontSize=25.sp,lineHeight=34.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            if(hospital=="")Segments(listOf("医院销量排行","产品销量排行"),if(byProduct)1 else 0){
                byProduct=it==1;filter=""
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().background(colors.surface,RoundedCornerShape(topStart=18.dp,topEnd=18.dp))
                .padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                var expanded by remember {mutableStateOf(false)}
                Box(Modifier.weight(1f)){
                    OutlinedButton({expanded=true},shape=RoundedCornerShape(10.dp),border=BorderStroke(1.dp,colors.outlineVariant)) {
                        Text(choices[filter]?:if(byProduct)"全部医院" else "全部产品",color=colors.onSurface)
                        Icon(Icons.Outlined.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded,{expanded=false}){
                        (listOf("" to "全部")+choices.toList()).forEach {(key,label)->
                            DropdownMenuItem({Text(label)},{filter=key;expanded=false})
                        }
                    }
                }
                TextButton({ascending=!ascending}){Text(if(ascending)"销量 ↑" else "销量 ↓",fontWeight=FontWeight.Bold)}
            }
        }
        val bottom=RoundedCornerShape(bottomStart=18.dp,bottomEnd=18.dp)
        if(groups.isEmpty()) item {
            Box(Modifier.fillMaxWidth().background(colors.surface,bottom).padding(24.dp),contentAlignment=Alignment.Center){Caption("暂无销量")}
        }
        groups.forEach {(unit,items)->
            val max=items.maxOf {it.value}.toFloat().coerceAtLeast(0.001f)
            itemsIndexed(items) {i,(id,n)->
                val title=when {hospital!=""->names[id];byProduct->labels[id];else->hospitals[id]}
                val drill=hospital=="" && !byProduct
                val last=i==items.lastIndex && unit==groups.keys.last()
                Column(Modifier.fillMaxWidth().clip(if(last)bottom else RoundedCornerShape(0.dp)).background(colors.surface)
                    .then(if(drill)Modifier.clickable {hospital=id} else Modifier).padding(horizontal=16.dp)) {
                    HorizontalDivider()
                    Column(Modifier.padding(vertical=15.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(androidx.compose.ui.text.buildAnnotatedString {
                                pushStyle(androidx.compose.ui.text.SpanStyle(color=colors.primary,fontWeight=FontWeight.Bold))
                                append((i+1).toString()+"　");pop();append(title.orEmpty())
                            },Modifier.weight(1f))
                            Text(n.stripTrailingZeros().toPlainString()+" "+unit,fontWeight=FontWeight.Bold)
                            if(drill)Icon(Icons.Outlined.KeyboardArrowRight,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.padding(start=26.dp,end=if(drill)18.dp else 0.dp)){Rail(n.toFloat()/max)}
                    }
                }
            }
        }
        if(!start.endsWith("-01") || LocalDate.parse(end).plusDays(1).dayOfMonth!=1)
            item {Text("月总量仅在完整选中该月时计入。")}
    }
    if(choosing) {
        var a by remember {mutableStateOf(start)}
        var b by remember {mutableStateOf(end)}
        var error by remember {mutableStateOf(false)}
        AlertDialog({choosing=false},title={Text("选择日期")},text={Column {
            DateButton("开始日期",a){a=it}
            DateButton("结束日期",b){b=it}
            TextButton({change(YearMonth.now());choosing=false}){Text("回到本月")}
            if(error) Text("请检查起止日期")
        }},confirmButton={TextButton({
            if(runCatching {LocalDate.parse(a)<=LocalDate.parse(b) && a.length==10 && b.length==10}.getOrDefault(false)){
                start=a;end=b;choosing=false
            } else error=true
        }){Text("应用")}},dismissButton={TextButton({choosing=false}){Text("取消")}})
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
