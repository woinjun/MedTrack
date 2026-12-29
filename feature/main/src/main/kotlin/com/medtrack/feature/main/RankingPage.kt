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
    val scroll=rememberLazyListState()
    LaunchedEffect(hospital,byProduct){scroll.scrollToItem(0)}
    LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=inset15,verticalArrangement=gaps15) {
        item {
            val month=YearMonth.from(LocalDate.parse(start))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton({change(month.minusMonths(1))}){Icon(Icons.Outlined.KeyboardArrowLeft,"上个月")}
                TextButton({choosing=true},Modifier.weight(1f)) {
                    Text(if(start==month.atDay(1).toString() && end==month.atEndOfMonth().toString()) month.toString()+" ▾" else start+" 至 "+end)
                }
                IconButton({change(month.plusMonths(1))}){Icon(Icons.Outlined.KeyboardArrowRight,"下个月")}
            }
        }
        if(hospital!="")item {TextButton({hospital=""}){Text("‹ 返回排行　"+hospitals[hospital].orEmpty())}}
        item {InfoCard(if(hospital=="") "期间销量" else "医生销量",selected.totals())}
        if(hospital=="")item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("医院销量排行","产品销量排行").forEachIndexed {i,title->
                    FilterChip(byProduct==(i==1),{byProduct=i==1;filter=""},{Text(title)})
                }
            }
        }
        item {
            Choice(if(byProduct)"医院" else "产品",choices[filter]?:"全部",listOf("" to "全部")+choices.toList()){filter=it}
            TextButton({ascending=!ascending}){Text(if(ascending)"销量 ↑" else "销量 ↓")}
        }
        if(groups.isEmpty()) item {Text("暂无销量")}
        groups.forEach {(unit,items)->
            val max=items.maxOf {it.value}.toFloat().coerceAtLeast(0.001f)
            itemsIndexed(items) {i,(id,n)->
                val title=when {hospital!=""->names[id];byProduct->labels[id];else->hospitals[id]}
                val drill=hospital=="" && !byProduct
                Card(Modifier.fillMaxWidth().then(if(drill)Modifier.clickable {hospital=id} else Modifier)) {
                    Column(Modifier.padding(16.dp)) {
                        Row {
                            Text((i+1).toString()+"　"+title.orEmpty(),Modifier.weight(1f))
                            Text(n.stripTrailingZeros().toPlainString()+" "+unit+if(drill)"　›" else "")
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress={n.toFloat()/max},modifier=Modifier.fillMaxWidth())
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
