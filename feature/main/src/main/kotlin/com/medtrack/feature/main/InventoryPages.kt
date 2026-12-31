package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*

@Composable
internal fun PurchaseStock(go:(String)->Unit,active:Boolean){
    val d=LocalDesk.current
    var index by rememberSaveable(d.current?.id,d.tracking){mutableIntStateOf(0)}
    Column {
        if(d.tracking)Box(Modifier.padding(horizontal=16.dp,vertical=6.dp)){
            Segments(listOf("进货","库存"),index){index=it}
        }
        if(index==0 || !d.tracking)Volume(Report.Purchases,YearMonth.now().toString(),go,active=active)
        else StockPage(go)
    }
}

@Composable
internal fun StockSummary(go:(String)->Unit){
    val d=LocalDesk.current
    Line("终端库存","最近实盘 · 已盘 "+d.latest.size+" / "+d.tracked.size+" 家",
        if(d.latest.isEmpty())"待盘点" else d.qty(d.latest.sumOf {it.quantity}),Icons.Outlined.Inventory2){go("inventory")}
}

@Composable
internal fun StockPage(go:(String)->Unit,back:(()->Unit)?=null){
    val d=LocalDesk.current
    var query by rememberSaveable(d.current?.id){mutableStateOf("")}
    val content:LazyListScope.()->Unit={
        item {Hero(purchase=true){
            Text(d.current?.full.orEmpty(),fontWeight=FontWeight.SemiBold)
            Text("各终端最近实盘合计")
            BigNumber(if(d.latest.isEmpty())"—" else d.qty(d.latest.sumOf {it.quantity}))
            Text("已盘 "+d.latest.size+" 家     待首次盘点 "+(d.tracked.size-d.latest.size)+" 家")
        }}
        item {Button({go(if(d.tracked.isEmpty())"business" else "stocktake")},Modifier.fillMaxWidth().heightIn(min=48.dp)){
            Text(if(d.tracked.isEmpty())"选择盘点终端" else "库存盘点")
        }}
        if(d.tracked.isNotEmpty())item {ManagementSearch("搜索终端",query){query=it}}
        d.tracked.groupBy {it.kind}.forEach {(kind,all)->
            val list=all.filter {it.name.contains(query.trim(),true)}
            val records=all.mapNotNull {d.counts[it.id]?.firstOrNull()}
            if(list.isNotEmpty())item {Strip(kind.terminalLabel+" · "+all.size+" 家"){
                Text(if(records.isEmpty())"待盘点" else d.qty(records.sumOf {it.quantity}),fontWeight=FontWeight.Bold)
            }}
            items(list,key={it.id}){row->
                val last=d.counts[row.id]?.firstOrNull()
                Line(row.name,last?.day?:"待首次盘点",last?.let {d.qty(it.quantity)}?:"—",kind.terminalIcon){
                    go(if(last==null)"stocktake" else "stock/"+row.id)
                }
            }
        }
        if(query.isNotBlank() && d.tracked.none {it.name.contains(query.trim(),true)})item {Caption("未找到匹配的终端")}
    }
    if(back==null)LazyColumn(contentPadding=mainInsets,verticalArrangement=sectionSpacing,content=content)
    else Page("终端库存",back,content)
}

@Composable
internal fun StockHistory(id:String,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val history=d.counts[id].orEmpty()
    val rows=remember(d,id){d.activity.filter {it.stockTerminal()==id}}
    Page("盘点历史",back){
        item {Paper {
            Text(d.names[id].orEmpty(),style=MaterialTheme.typography.titleMedium)
            Caption(d.current?.full.orEmpty())
            history.firstOrNull()?.let {last->
                BigNumber(d.qty(last.quantity))
                val days=rows.supplyDays(last)
                Caption(last.day+" 实盘 · "+(days?.let {"当日预计可用约 "+it+" 天"}?:"暂无法估算可用天数"))
                Caption("按盘点时最近三个完整月的日均纯销估算")
            }
        }}
        itemsIndexed(history,key={_,it->it.day}){i,row->
            Paper {
                Strip(row.day){Text(d.qty(row.quantity),fontWeight=FontWeight.Bold)}
                val prev=history.getOrNull(i+1)
                val check=prev?.let {rows.reconcile(it,row)}
                if(prev==null)Caption("首次盘点")
                else if(check==null)Caption("待核对 · 缺少进货或纯销，或记录跨越盘点日")
                else {
                    Caption("上次 "+amount(prev.quantity)+" ＋ 进货 "+amount(check.received)+" − 纯销 "+amount(check.sold))
                    Text("预计 "+d.qty(check.expected)+"    实盘差异 "+(if(check.difference>0)"+" else "")+d.qty(check.difference))
                }
                TextButton({go("count/"+id+"/"+row.day)}){Text("修改实盘")}
            }
        }
    }
}

@Composable
internal fun StockForm(repo:SalesRepository,back:()->Unit,terminal:String?=null,date:String?=null){
    val d=LocalDesk.current
    val p=d.current?:return
    val scope=rememberCoroutineScope()
    var day by rememberSaveable(p.id){mutableStateOf(date?:LocalDate.now().toString())}
    var query by rememberSaveable(p.id){mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    var discard by remember {mutableStateOf(false)}
    var pending by remember {mutableStateOf<Map<String,Long>?>(null)}
    val values:androidx.compose.runtime.snapshots.SnapshotStateMap<String,String> = rememberSaveable(p.id,terminal,date,saver=androidx.compose.runtime.saveable.mapSaver(
        save={it.toMap()},restore={saved->mutableStateMapOf<String,String>().apply {saved.forEach {(k,v)->put(k,v as String)}}}
    )){mutableStateMapOf<String,String>().apply {
        if(terminal!=null)d.counts[terminal]?.find {it.day==date}?.let {put(terminal,amount(it.quantity))}
    }}
    val rows=d.tracked.filter {terminal==null || terminal==it.id}
    val filled=values.filterValues {it.isNotBlank()}
    val old=remember(d,day){d.stock.counts.filter {it.product==p.id && it.day==day}.associate {it.terminal to it.quantity}}
    fun leave(){if(!busy){if(filled.isEmpty())back() else discard=true}}
    fun submit(approved:Map<String,Long>?=null){
        if(busy)return
        val overlap=old.filterKeys {it in filled}
        if(approved==null && overlap.isNotEmpty()){pending=overlap;return}
        pending=null
        busy=true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                repo.takeStock(p.id,day,filled.mapValues {parseAmount(it.value)},approved.orEmpty())
                back()
            }catch(e:CancellationException){throw e}
            catch(e:IllegalArgumentException){error=e.message.orEmpty()}
            catch(_:Exception){error="保存失败，请重试"}
            finally {busy=false}
        }
    }
    @Composable fun Save(){
        Button({submit()},Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=!busy && filled.isNotEmpty()){
            Text("确认保存 · "+filled.size+" 家")
        }
    }
    BackHandler {leave()}
    PageWithFooter("库存盘点",::leave,{
        if(rows.isNotEmpty())Surface(shadowElevation=3.dp){
            Box(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal=16.dp,vertical=10.dp)){Save()}
        }
    }){
        item {Paper {
            Text(p.full,fontWeight=FontWeight.Bold)
            if(date==null)DateButton("盘点日期",day){day=it} else Text(day)
            Caption("填 0 表示没有库存，留空的终端保持不变")
        }}
        if(rows.isEmpty())item {Caption("请先在业务管理中选择盘点终端")}
        else if(rows.none {it.name.contains(query.trim(),true)})item {Caption("未找到匹配的终端")}
        if(terminal==null && rows.isNotEmpty())item {ManagementSearch("搜索终端",query){query=it}}

        rows.filter {it.name.contains(query.trim(),true)}.groupBy {it.kind}.forEach {(kind,list)->
            item {Text(kind.terminalLabel+" · "+list.size+" 家",fontWeight=FontWeight.SemiBold)}
            items(list,key={it.id}){row->
                Paper {Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Column(Modifier.weight(1f)){
                        Text(row.name,fontWeight=FontWeight.Medium)
                        val prev=d.counts[row.id]?.firstOrNull {it.day<=day}
                        Caption(if(prev==null)"尚未盘点" else (if(prev.day==day)"当日已盘" else prev.day)+" · "+d.qty(prev.quantity))
                    }
                    OutlinedTextField(values[row.id].orEmpty(),{values[row.id]=it},Modifier.width(126.dp).testTag("实盘"+row.name),
                        enabled=!busy,label={Text("实盘 / "+p.unit)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                }}
            }
        }

    }
    if(discard || pending!=null)AlertDialog({discard=false;pending=null},
        title={Text(if(discard)"放弃本次盘点？" else "更新已有盘点？")},
        text={Text(if(discard)"已填写的内容尚未保存。" else day+" 已有 "+pending?.size+" 家记录，确认后将替换对应实盘数量。")},
        confirmButton={TextButton({if(discard)back() else submit(pending)}){Text(if(discard)"放弃" else "确认更新")}},
        dismissButton={TextButton({discard=false;pending=null}){Text("取消")}})
    Failure(error){error=""}
}

@Composable
internal fun StockChoices(rows:List<DirectoryItem>,selected:Set<String>,close:()->Unit,save:(Set<String>)->Unit){
    var query by remember {mutableStateOf("")}
    var draft by remember {mutableStateOf(selected)}
    val list=rows.filter {it.name.contains(query.trim(),true)}.sortedBy {it.kind!=Kind.HOSPITAL}
    Sheet("盘点终端",close){
        ManagementSearch("搜索终端",query){query=it}
        Row {
            TextButton({draft=draft+list.map {it.id}}){Text("全选当前")}
            TextButton({draft=draft-list.map {it.id}.toSet()}){Text("取消当前")}
        }
        LazyColumn(Modifier.heightIn(max=300.dp)){
            if(list.isEmpty())item {Caption("没有可选终端")}
            items(list,key={it.id}){row->
                Line(row.name,row.kind.terminalLabel,"",if(row.id in draft)Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked){
                    draft=if(row.id in draft)draft-row.id else draft+row.id
                }
            }
        }
        Button({save(draft)},Modifier.fillMaxWidth()){Text("确定 · "+rows.count {it.id in draft}+" 家")}
    }
}
