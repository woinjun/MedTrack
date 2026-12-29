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
import androidx.compose.ui.text.withStyle

internal val inset15=PaddingValues(16.dp,4.dp,16.dp,110.dp)
internal val gaps15=Arrangement.spacedBy(12.dp)

@Composable
private fun Hero(content:@Composable ColumnScope.()->Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxWidth().clip(paperShape).background(Brush.linearGradient(listOf(Color(0xFF006468),Color(0xFF087E82)))).padding(20.dp),verticalArrangement=gaps15,content=content)
    }
}

@Composable
internal fun Home15(current:YearMonth,month:List<Sale>,products:List<Product>,repo:SalesRepository?,balance:Overview,go:(String)->Unit) {
    val goals=repo?.goals?.collectAsState(emptyList())?.value.orEmpty()
    val units=(month.map {it.unit}+products.filter {it.active}.map {it.unit}+goals.map {it.unit}).distinct().ifEmpty {listOf("盒")}
    var choice by rememberSaveable {mutableStateOf("")}
    val unit=choice.takeIf {it in units}?:units.first()
    val target=goals.firstOrNull {it.unit==unit && it.month<=current.toString()}?.quantity
    val total=remember(month,unit){month.filter {it.unit==unit}.sumOf {it.quantity.toBigDecimal()}}
    val percent=target?.takeIf {it>0}?.let {total.movePointRight(2).divide(it.toBigDecimal(),2,RoundingMode.HALF_UP)}
    var edit by rememberSaveable {mutableStateOf<String?>(null)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(),contentPadding=inset15,verticalArrangement=gaps15) {
        item {Caption("${current.year} 年 ${current.monthValue} 月")}
        if(units.size>1)item {Choice("销量单位",unit,units.map {it to it}) {choice=it}}
        item {
            Hero {
                Text("本月销量")
                val number=total.movePointLeft(3).stripTrailingZeros().toPlainString()
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontSize=if(number.length<9)44.sp else 29.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp)){
                        append(java.text.DecimalFormat("#,##0.###").format(total.movePointLeft(3)))
                    }
                    append(" "+unit)
                },lineHeight=52.sp)
                Rail((percent?.toFloat()?:0f)/100,true)
                Spacer(Modifier.height(0.dp))
                Row {
                    Column(Modifier.weight(1f).clickable {error="";edit=target?.let {amount(it)}.orEmpty()}.testTag("editGoal")) {
                        Row(verticalAlignment=Alignment.CenterVertically) { Text("本月目标",color=hint,fontSize=13.sp);Spacer(Modifier.width(6.dp));Icon(Icons.Outlined.Edit,null,Modifier.size(14.dp),tint=hint) }
                        Text(target?.let {amount(it)+" "+unit}?:"设置目标",fontSize=22.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                        Text("完成率",color=hint,fontSize=13.sp)
                        Text(percent?.let {it.stripTrailingZeros().toPlainString()+"%"}?:"—",fontSize=22.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold)
                    }
                }
            }
        }
        if(edit!=null)item {
            Input("目标（"+unit+"）",edit.orEmpty()){edit=it}
            if(error.isNotEmpty())Text(error)
            Row {
                Button({scope.launch {
                    try {repo?.target(current,unit,parseAmount(edit.orEmpty()));edit=null}
                    catch(e:CancellationException){throw e}
                    catch(e:Exception){error=e.message?:"保存失败"}
                }}){Text("保存")}
                TextButton({edit=null}){Text("取消")}
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Text("结算",Modifier.padding(start=16.dp,top=16.dp,bottom=4.dp),fontWeight=FontWeight.Bold)
                listOf("应结算" to balance.due,"已结算" to balance.settled,"未结算" to balance.pending).forEachIndexed {i,(label,value)->
                    if(i>0)HorizontalDivider(Modifier.padding(horizontal=16.dp))
                    Row(Modifier.fillMaxWidth().clickable {go("summary/"+i)}.padding(horizontal=16.dp,vertical=14.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        Caption(label);Text(displayMoney(value),fontWeight=FontWeight.Bold,color=if(i==2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }

}

@Composable
internal fun Balance15(sum:Overview,count:Int,go:(String)->Unit) {
    LazyColumn(Modifier.fillMaxSize(),contentPadding=inset15,verticalArrangement=gaps15) {
        item {
            Hero {
                Column(Modifier.fillMaxWidth().clickable {go("summary/2")}) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        Text("未结算")
                        Text("$count 位医生　›",color=hint,fontSize=13.sp)
                    }
                    val pending=displayMoney(sum.pending)
                    Text(pending,fontWeight=FontWeight.Bold,fontSize=if(pending.length<=10)42.sp else 28.sp,lineHeight=56.sp)
                }
                HorizontalDivider(color=Color.White.copy(alpha=.28f))
                Row(Modifier.height(IntrinsicSize.Min)) {
                    listOf("应结算" to sum.due,"已结算" to sum.settled).forEachIndexed {i,(label,v)->
                        if(i==1) VerticalDivider(color=Color.White.copy(alpha=.28f))
                        Column(Modifier.weight(1f).clickable {go("summary/"+i)}.padding(start=if(i==1)16.dp else 0.dp)) {
                            Text(label+"　›",color=hint,fontSize=13.sp);Text(displayMoney(v),fontSize=19.sp,lineHeight=30.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item {MenuRow("结算明细",Icons.Outlined.AccountBalanceWallet){go("summary/3")}}
    }
}

@Composable
internal fun AccountSummary(finance:FinanceRepository,contacts:ContactRepository,type:String,go:(String)->Unit,back:()->Unit) {
    val book by finance.ledger.collectAsState(Ledger())
    val people by contacts.people.collectAsState(emptyList())
    val directory by contacts.directory.collectAsState(emptyList())
    val names=remember(people){people.associateBy {it.id}}
    val hospitals=remember(directory){directory.associate {it.id to it.name}}
    fun key(o:Overview)=when(type){"0"->o.due;"1"->o.settled;else->o.pending}
    val accounts=remember(book,type){
        book.docs.filter {it.valid}.groupBy {it.customer}.mapValues {book.overview(it.value)}
            .filterValues {type=="3" || key(it)>0}.entries.sortedByDescending {key(it.value)}
    }
    Page(listOf("应结算","已结算","未结算","结算明细")[type.toInt()],back) {
        item {Text("共 "+accounts.size+" 人 · "+(if(type=="3") "未结算 " else "")+money(key(book.overview())))}
        if(accounts.isEmpty()) item {Text("暂无记录")}
        items(accounts,key={it.key}) {(id,o)->
            val c=names[id]
            Card({go("account/"+id)},Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Caption((c?.name?:"已归档")+" · "+hospitals[c?.hospital].orEmpty())
                    Text((if(type=="3") "未结算 " else "")+displayMoney(key(o)),color=MaterialTheme.colorScheme.primary,fontSize=20.sp,fontWeight=FontWeight.Bold)
                    if(type=="3") Text("应结 "+money(o.due)+"　已结 "+money(o.settled))
                }
            }
        }
    }
}
