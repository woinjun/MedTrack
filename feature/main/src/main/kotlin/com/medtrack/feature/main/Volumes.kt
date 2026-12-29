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

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle


@Composable
internal fun Months(period:String,range:Boolean=false,close:()->Unit,choose:(String)->Unit){
    val m=YearMonth.parse(period.take(7))
    var year by remember {mutableIntStateOf(m.year)}
    var start by remember {mutableStateOf(if(period.length==7)m.atDay(1).toString() else period.take(10))}
    var end by remember {mutableStateOf(if(period.length==7)m.atEndOfMonth().toString() else period.takeLast(10))}
    AlertDialog(close,title={Strip("选择月份"){TextButton({choose(YearMonth.now().toString())}){Text("本月")}}},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                IconButton({year--},enabled=year>1900){Icon(Icons.Outlined.Remove,"上一年")}
                Text("$year 年",fontWeight=FontWeight.Bold)
                IconButton({year++},enabled=year<9999){Icon(Icons.Outlined.Add,"下一年")}
            }
            repeat(3){i->Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                repeat(4){j->
                    val date=YearMonth.of(year,i*4+j+1)
                    val selected=date==m && period.length==7
                    Box(Modifier.weight(1f).clip(paperShape).background(if(selected)lake else MaterialTheme.colorScheme.surface)
                        .clickable {choose(date.toString())}.padding(vertical=12.dp),contentAlignment=Alignment.Center){
                        Text("${date.monthValue}月",color=if(selected)Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }}
            if(range){
                Spacer(Modifier.height(6.dp));Caption("或自定义区间")
                DateButton("开始日期",start){start=it}
                DateButton("结束日期",end){end=it}
                if(start>end)Text("结束日期不能早于开始日期")
            }
        }},confirmButton={if(range)TextButton({choose("$start/$end")},enabled=start<=end){Text("应用区间")}},
        dismissButton={TextButton(close){Text("取消")}})
}

@Composable
internal fun Volume(period:String,change:(String)->Unit,go:(String)->Unit){
    val d=LocalDesk.current
    val p=d.current
    var hospital by rememberSaveable(p?.id){mutableStateOf<String?>(null)}
    var dept by rememberSaveable(p?.id){mutableStateOf<String?>(null)}
    var mode by rememberSaveable(p?.id){mutableIntStateOf(0)}
    var choosing by remember {mutableStateOf(false)}
    val month=YearMonth.parse(period.take(7))
    val a=if(period.length==7)month.atDay(1) else LocalDate.parse(period.take(10))
    val b=if(period.length==7)month.atEndOfMonth() else LocalDate.parse(period.takeLast(10))
    val rows=d.rows.filter {it.inside(a,b) && (hospital==null || it.hospital==hospital) && (dept==null || it.department.orEmpty()==dept)}
    val byDept=hospital!=null && mode==1 && dept==null
    val groups=rows.groupBy {when {hospital==null->it.hospital;byDept->it.department.orEmpty();else->it.customer}}
    fun up(){if(dept!=null)dept=null else {hospital=null;mode=0}}
    BackHandler(hospital!=null){up()}
    key(hospital,dept){
        LazyColumn(contentPadding=inset15,verticalArrangement=gaps15){
            if(p==null){item {EmptyProducts(go)};return@LazyColumn}
            if(hospital!=null)item {TextButton({up()}){Text("返回  /  "+(d.names[hospital]?:"医院")+(dept?.let {" · "+(d.names[it]?:"未设科室")}?:""))}}
            item {Hero {
                Strip("期间销量"){
                    Text(if(period.length==7)month.cn() else "$a 至 $b",Modifier.clip(paperShape).background(Color.White.copy(.14f))
                        .clickable {choosing=true}.padding(12.dp,7.dp),fontSize=14.sp)
                }
                BigNumber(d.qty(rows.sumOf {it.quantity}))
                Text(p.full,color=hint)
            }}
            if(hospital!=null && dept==null)item {Segments(listOf("按医生","按科室"),mode){mode=it}}
            item {Text(when {hospital==null->"各医院销量";byDept->"科室销量";else->"医生销量"},fontWeight=FontWeight.Bold)}
            if(groups.isEmpty())item {Caption("暂无销量")}
            items(groups.toList().sortedByDescending {it.second.sumOf {r->r.quantity}}){(id,list)->
                val r=list.first()
                val title=when {hospital==null->r.hospitalName;byDept->r.departmentName.ifBlank {"未设科室"};else->d.name(id)}
                val sub=if(hospital==null || byDept)"${list.distinctBy {it.customer}.size} 位医生" else r.departmentName
                Line(title,sub,d.qty(list.sumOf {it.quantity}),when {hospital==null->Icons.Outlined.Domain;byDept->Icons.Outlined.Groups;else->Icons.Outlined.Person}){
                    when {hospital==null->hospital=id;byDept->dept=id;else->go("account/"+id)}
                }
            }
            if(period.length!=7)item {Caption("仅统计完整落在所选日期内的区间和整月记录。")}
        }
    }
    if(choosing)Months(period,true,{choosing=false}){change(it);choosing=false}
}

private data class Event(val date:String,val time:Long,val kind:Int,val label:String,val change:Long?,val detail:String,val note:String)
@Composable
internal fun Doctor(id:String,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    val events=remember(d,id){
        val sales=d.rows.filter {it.customer==id}.map {
            val price=it.lockedPrice?:d.rates.find {r->r.product==it.product && r.start<=(it.day?:it.month+"-01") && r.end>=(it.day?:it.month+"-01")}?.cents
            Event(it.through?:it.day?:YearMonth.parse(it.month).atEndOfMonth().toString(),it.created,0,"销量",it.earned(d.rates),
                (it.day?:it.month)+(it.through?.let {end->" 至 $end"}?:"")+" · "+d.qty(it.quantity)+(price?.let {v->" × "+displayMoney(v)}?:""),it.note)
        }
        val bills=d.bills.filter {it.customer==id || it.recipient==id}.map {
            val inward=it.recipient==id
            val pay=it.recipient==null
            Event(it.date,it.created,if(pay)1 else 2,if(pay)"结算" else if(inward)"转入" else "转出",
                if(inward)it.cents else -it.cents,it.date+" · "+if(pay)it.method else d.name(if(inward)it.customer else it.recipient.orEmpty()),it.note)
        }
        var total=0L
        (sales+bills).sortedWith(compareBy<Event> {it.date}.thenBy {it.time}).map {total+=it.change?:0;it to total}.reversed()
    }
    Page("个人账本",back){
        if(p==null){item {EmptyProducts(go)};return@Page}
        item {Hero {
            Text(d.name(id)+" · "+p.full)
            Text(d.info(id),color=hint)
            BigNumber(balanceText(d.left(id)))
            val v=d.balances[id]?:Position()
            Text("应结算 "+displayMoney(v.due)+"    已结算 "+displayMoney(v.paid),color=hint)
        }}
        if(d.doctors[id]?.archived==false && p.active)item {Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf("销量" to "sales","结算" to "payment","转账" to "move").forEach {(label,path)->
                OutlinedButton({go("$path/$id")},Modifier.weight(1f),enabled=path!="move" || d.left(id)>0){Text(label)}
            }
        }}
        if(events.isEmpty())item {Caption("暂无记录")}
        items(events){(e,total)->
            val ink=listOf(Color(0xff00623c),Color(0xffa01c32),Color(0xff784000))[e.kind]
            val bg=listOf(Color(0xffd6f9e9),Color(0xffffe4e7),Color(0xffffedb1))[e.kind]
            CompositionLocalProvider(LocalContentColor provides ink){
                Column(Modifier.fillMaxWidth().clip(paperShape).background(bg).padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Strip(e.label){Text(e.change?.let {(if(it>=0)"+" else "−")+displayMoney(kotlin.math.abs(it))}?:"待定价",fontWeight=FontWeight.Bold)}
                    Text(e.detail,fontSize=14.sp)
                    if(e.note.isNotBlank())Text(e.note)
                    Text("余额  "+balanceText(total),fontSize=13.sp)
                }
            }
        }
    }
}
