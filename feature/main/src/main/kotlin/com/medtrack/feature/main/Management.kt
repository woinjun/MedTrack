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
internal fun ProductPricing(repo:SalesRepository,p:Product,submit:SalesSubmit) {
    val all by repo.rates.collectAsState(emptyList())
    val rates=remember(all,p.id){all.filter {it.product==p.id}}
    val lines by repo.lines.collectAsState(emptyList())
    var editing by remember {mutableStateOf<ProductRate?>(null)}
    var month by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    val sales=remember(lines,month,p.id){lines.filter {it.counted && it.sale.product==p.id && it.sale.month==month}.map {it.sale}}
    val sum=remember(sales,rates){sales.map {it.productCents(rates)}}
    Column(verticalArrangement=gaps15) {
        Text("结算单价 · 元 / "+p.unit,fontWeight=FontWeight.Bold)
        rates.forEach {r->
            OutlinedButton({editing=r},Modifier.fillMaxWidth()){Text(r.start+" 至 "+r.end+"　"+money(r.cents)+"　编辑")}
        }
        TextButton({
            val start=rates.lastOrNull()?.let {LocalDate.parse(it.end).plusDays(1)}?:YearMonth.now().atDay(1)
            editing=ProductRate(product=p.id,start=start.toString(),end=YearMonth.from(start).atEndOfMonth().toString(),cents=0)
        }){Text("＋ 新增时段")}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton({month=YearMonth.parse(month).minusMonths(1).toString()}){Text("上月")}
            Text(month)
            TextButton({month=YearMonth.parse(month).plusMonths(1).toString()}){Text("下月")}
        }
        val result=when {
            sales.isEmpty()->"暂无销量"
            sum.any {it==null}->"单价未覆盖完整时段或月中调价，请核对日销量"
            else->"¥"+sum.filterNotNull().fold(BigDecimal.ZERO,BigDecimal::add).movePointLeft(2).setScale(2,RoundingMode.HALF_UP).toPlainString()
        }
        InfoCard("产品月度核算",sales.totals()+"　"+result)
    }
    editing?.let { r->
        var a by remember {mutableStateOf(r.start)}
        var b by remember {mutableStateOf(r.end)}
        var price by remember {mutableStateOf(amount(r.cents,2))}
        AlertDialog({editing=null},title={Text("结算单价")},text={Column(Modifier.verticalScroll(rememberScrollState())) {
            Input("单价（元）",price){price=it}
            DateButton("生效日期",a){a=it}
            DateButton("截止日期",b){b=it}
            Text("含起止当天。修改边界时相邻时段自动衔接，产品金额按新时段重算。")
        }},confirmButton={TextButton({submit {
            repo.price(r.copy(start=a,end=b,cents=parseAmount(price,2)));editing=null
        }}){Text("保存")}},dismissButton={TextButton({editing=null}){Text("取消")}})
    }
}

@Composable
internal fun BatchContacts(exchange:Exchange,contacts:ContactRepository,sheet:()->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var raw by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf<List<List<String>>>(emptyList())}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val people by contacts.people.collectAsState(emptyList())
    val header=columns.getValue("客户")
    fun run(commit:Boolean) {
        if(busy)return
        busy=true
        scope.launch {
            try {
                val names=people.map {it.name}.toMutableSet()
                val phones=people.map {it.phone}.filter {it.isNotBlank()}.toMutableSet()
                val list=raw.lines().filter {it.isNotBlank()}.map {it.split('，',',','\t').map(String::trim)}
                require(list.size in 1..5000){"请输入 1 至 5000 行"}
                val valid=if(commit)preview else list.filter {row->
                    val phone=row.getOrNull(4).orEmpty()
                    require(row.size in 2..6 && row[0]!="" && row[1]!=""){"请核对姓名、医院和列数"}
                    if(row[0] in names || phone!="" && phone in phones) false
                    else {names.add(row[0]);phones.add(phone);true}
                }
                if(valid.isNotEmpty())exchange.importRows("客户",listOf(header)+valid,header.associateWith {it},commit)
                if(commit){raw="";preview=emptyList();message="已新增 "+valid.size+" 位客户"}
                else {preview=valid;message="可新增 "+valid.size+" 人，跳过同名或重复手机号 "+(list.size-valid.size)+" 人"}
            } catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message?:"请检查名单"}
            finally {busy=false}
        }
    }
    Page("批量新增客户",back) {
        item {OutlinedButton(sheet){Text("Excel / CSV 导入")}}
        item {Text("一行一人，逗号或制表符分隔。姓名、医院必填，其余可省略。")}
        item {OutlinedTextField(raw,{raw=it;preview=emptyList();message=""},Modifier.fillMaxWidth(),enabled=!busy,minLines=4,maxLines=8,label={Text(header.joinToString("、"))})}
        item {Text(message);Button({run(preview.isNotEmpty())},enabled=!busy && raw.isNotBlank()){
            Text(if(preview.isEmpty())"检查并预览" else "确认新增 "+preview.size+" 人")
        }}
        items(preview){Text(it.take(4).joinToString(" · "))}
    }
}
