package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(title:String,close:()->Unit,content:@Composable ColumnScope.()->Unit){
    ModalBottomSheet(close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surface,dragHandle=null){
        Column(Modifier.fillMaxWidth().imePadding().padding(16.dp),verticalArrangement=sectionSpacing){
            Strip(title){IconButton(close){Icon(Icons.Outlined.Close,"关闭")}}
            content()
        }
    }
}
@Composable
internal fun ProductSheet(close:()->Unit){
    val d=LocalDesk.current
    var search by remember {mutableStateOf("")}
    var history by remember {mutableStateOf(d.products.none {it.active})}
    val currentMonth=YearMonth.now()
    val totals=remember(d.all,currentMonth){
        val month=currentMonth.toString()
        d.all.asSequence().filter {it.month==month}.groupingBy {it.product}.fold(0L){sum,row->sum+row.quantity}
    }
    Sheet("切换产品",close){
        Strip("产品名称"){Caption(currentMonth.cn()+if(d.mode.purchases)" · 纯销" else " · 销量")}
        if(d.products.any {!it.active})Segments(listOf("在用","已删除"),if(history)1 else 0){history=it==1}
        if(history)Caption("仅查看历史记录。恢复产品后可继续录入。")
        Input("搜索产品名称或规格",search){search=it}
        LazyColumn(Modifier.heightIn(max=420.dp)){
            items(d.products.filter {it.active!=history && it.full.matchesSearch(search)},key={it.id}){p->
                Line(p.name,listOfNotNull(p.spec.takeIf {it.isNotBlank()},"已选".takeIf {p==d.current}).joinToString(" · "),amount(totals[p.id]?:0L)+" "+p.unit,p.symbol){d.select(p.id);close()}
            }
        }
    }
}
@Composable
internal fun Catalog(go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    var search by rememberSaveable {mutableStateOf("")}
    var month by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    var open by remember {mutableStateOf(false)}
    val totals=remember(d.all,month){d.all.asSequence().filter {it.month==month}.groupingBy {it.product}.fold(0L){sum,row->sum+row.quantity}}
    var deleted by rememberSaveable {mutableStateOf(false)}
    val visible=d.products.filter {it.active!=deleted && it.full.matchesSearch(search)}
    val order=orderFor(visible,com.medtrack.data.OrderList.PRODUCTS,!deleted && search.isBlank(),{it.id})
    Page("产品管理",back,order){
        item {ManagementSearch("搜索产品",search){search=it}}
        if(deleted || d.products.any {!it.active})item {Segments(listOf("在用","已删除"),if(deleted)1 else 0){deleted=it==1}}
        item {Strip("产品 · "+visible.size){Button({go("product")}){Icon(Icons.Outlined.Add,null);Text("新增产品")}}}
        item {Strip(if(d.mode.purchases)"当月纯销" else "当月销量"){TextButton({open=true}){Icon(Icons.Outlined.DateRange,null);Text("  "+YearMonth.parse(month).cn())}}}
        if(visible.isEmpty())item {Caption(if(deleted)"没有匹配的已删除产品" else "没有匹配的在用产品")}
        items(order.rows,key={it.id}){p->order.cell(this,p.id){
            Line(p.full+" · "+p.unit,p.note.take(30),amount(totals[p.id]?:0L)+" "+p.unit,p.symbol){go("productEdit/"+p.id)}}
        }
    }
    if(open)Months(month,close={open=false}){month=it;open=false}
}

@Composable
internal fun Failure(msg:String,close:()->Unit){
    if(msg.isNotBlank())AlertDialog(close,title={Text("请检查")},text={Text(msg)},confirmButton={TextButton(close){Text("知道了")}})
}
@Composable
internal fun Profile(repo:SalesRepository,id:String,back:()->Unit){
    val products by repo.products.collectAsState(null)
    val stored by repo.rates.collectAsState(null)
    val options by repo.options.collectAsState(emptyList())
    if(products==null || stored==null)return
    val initial=remember(id) {if(id.isEmpty())Product(unit="支") else products!!.find {it.id==id}}?:return
    var p by remember {mutableStateOf(initial)}
    var prices by remember {mutableStateOf(stored!!.filter {it.product==p.id})}
    var editing by remember {mutableStateOf<ProductRate?>(null)}
    var custom by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    var draft by remember {mutableStateOf<PerformanceRule?>(null)}
    var policy by remember {mutableStateOf(false)}
    val business=LocalDesk.current.settings(p.id).mode()
    val currentRule=draft?:LocalDesk.current.rules.policy(p.id,YearMonth.now().toString())
    var confirming by remember {mutableStateOf(false)}
    val action=if(initial.active)"删除产品" else "恢复产品"
    if(confirming)AlertDialog({confirming=false},title={Text(action+"？")},
        text={Text(if(initial.active)"「${initial.name}」将从在用列表移除。价格、业绩、进货、结算和未结余额全部保留。可在「已删除」中恢复。未保存的编辑会放弃。" else "恢复「${initial.name}」后可继续录入，原有记录保持不变。")},
        dismissButton={TextButton({confirming=false}){Text("取消")}},
        confirmButton={TextButton({
            confirming=false
            busy=true
            scope.launch(Dispatchers.Main.immediate) {
                try {repo.setProductActive(id,!initial.active);back()}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="操作失败，请重新打开产品后再试"}
                finally {busy=false}
            }
        },enabled=!busy){Text(if(initial.active)"确认删除" else "确认恢复")}})
    if(!initial.active){
        Page("已删除的产品",back){
            item {Paper {Text(initial.name,style=MaterialTheme.typography.titleLarge);Caption(initial.spec+" · "+initial.unit);Text(initial.note)}}
            item {Button({confirming=true},Modifier.fillMaxWidth(),enabled=!busy){Text(action)}}
            items(prices){r->Paper {Text(r.start+" 至 "+if(r.end=="9999-12-31")"长期" else r.end);Text(displayMoney(r.cents)+" / "+initial.unit)}}
        }
        Failure(error){error=""}
        return
    }
    if(policy){
        RuleEditor(p,draft,{policy=false}){draft=it;policy=false}
        return
    }
    if(editing==null)Page(if(id=="")"新增产品" else "编辑产品",back){
        item {Paper {
            Text("产品资料",fontWeight=FontWeight.Bold)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                glyphs.forEachIndexed {i,icon->
                    val selected=i==(p.glyph?:0)
                    Column(Modifier.weight(1f).clip(paperShape).background(if(selected)MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(selected,role=Role.RadioButton){p=p.copy(glyph=i)}.padding(vertical=11.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Icon(icon,listOf("针剂","胶囊","药片","药瓶","滴剂")[i],tint=if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(28.dp))
                    }
                }
            }
            Input("产品名称",p.name){p=p.copy(name=it)}
            Input("规格",p.spec){p=p.copy(spec=it)}
            Choice("单位",p.unit,options.filter {it.active && !it.channel}.map {it.name to it.name}+("" to "＋ 新增单位")){
                if(it=="")custom="" else p=p.copy(unit=it)
            }
            Input("备注",p.note){p=p.copy(note=it)}
        }}
        if(business.purchases)item {Line("考核设置",business.resolve(currentRule).label(business.channels),draft?.let {it.start+" 起"}.orEmpty(),Icons.Outlined.Tune){policy=true}}
        item {Strip("结算价格"){TextButton({editing=ProductRate(product=p.id,start=YearMonth.now().atDay(1).toString(),end=if(prices.isEmpty())"9999-12-31" else YearMonth.now().atEndOfMonth().toString(),cents=0)}){Text("＋ 添加结算价")}}}
        if(prices.isEmpty())item {Caption("请设置每"+p.unit+"的结算价和生效月份。")}
        items(prices){r->
            Line(r.start.take(7)+" 至 "+if(r.end=="9999-12-31")"长期" else r.end.take(7),if(r.start.endsWith("-01") && r.end==YearMonth.parse(r.end.take(7)).atEndOfMonth().toString())"" else r.start+" 至 "+r.end,
                displayMoney(r.cents)+" / "+p.unit,Icons.Outlined.Event){editing=r}
        }
        prices.forEachIndexed {i,r->
            val next=prices.getOrNull(i+1)
            val after=LocalDate.parse(r.end).plusDays(1)
            if(r.end!="9999-12-31" && (next==null || after<LocalDate.parse(next.start)))item {
                Caption(if(next==null)"$after 起未定价" else "$after 至 "+LocalDate.parse(next.start).minusDays(1)+" 未定价")
            }
        }
        item {Button({if(!busy){busy=true;scope.launch(Dispatchers.Main.immediate) {
            try {repo.saveProfile(p.copy(unit=p.unit.trim()),prices,draft);back()}
            catch(e:IllegalArgumentException){error=e.message.orEmpty()}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="保存失败，请检查产品和单位是否重复"}
            finally {busy=false}
        }}},Modifier.fillMaxWidth(),enabled=!busy){Text("保存产品")}}
        if(id.isNotEmpty())item {
            TextButton({confirming=true},Modifier.fillMaxWidth(),enabled=!busy){Text(action,color=MaterialTheme.colorScheme.error)}
        }
    }
    custom?.let {raw->AlertDialog({custom=null},title={Text("新增单位")},text={Input("单位名称",raw){custom=it}},
        confirmButton={TextButton({p=p.copy(unit=raw.trim());custom=null},enabled=raw.trim().length in 1..12){Text("选用")}})}
    editing?.let {r->PriceEditor(r,p.unit,{editing=null}){new->
        val base=prices.filterNot {it.id==r.id}
        prices=if(new==null)base else replacePeriod(base,new)
        editing=null
    }}
    Failure(error){error=""}
}

@Composable
private fun PriceEditor(r:ProductRate,unit:String,back:()->Unit,save:(ProductRate?)->Unit){
    var value by remember {mutableStateOf(if(r.cents==0L)"" else amount(r.cents,2))}
    var type by remember {mutableIntStateOf(if(r.end=="9999-12-31")0 else if(r.start.take(7)==r.end.take(7))1 else 2)}
    var start by remember {mutableStateOf(r.start.take(7))}
    var end by remember {mutableStateOf(if(type==0)start else r.end.take(7))}
    var month by remember {mutableIntStateOf(0)}
    val price=runCatching {parseAmount(value,2)}.getOrNull()?:0
    val finish=when(type){0->"9999-12-31";1->YearMonth.parse(start).atEndOfMonth().toString();else->YearMonth.parse(end).atEndOfMonth().toString()}
    Page("结算价",back){
        item {Paper {
            Input("结算价（元 / $unit）",value,decimals=2){value=it}
            Segments(listOf("长期有效","仅当月","指定区间"),type){type=it}
            Selector("生效月份",YearMonth.parse(start).cn(),Icons.Outlined.DateRange){month=1}
            if(type==2)Selector("截止月份",YearMonth.parse(end).cn(),Icons.Outlined.DateRange){month=2}
            Caption("新价格覆盖所选月份，已入账的销量保留原单价。临时调价请使用「添加结算价」。")
        }}
        item {Button({save(r.copy(start="$start-01",end=finish,cents=price))},Modifier.fillMaxWidth(),enabled=price>0 && "$start-01"<=finish){Text("确定")}}
        if(r.cents>0)item {TextButton({save(null)}){Text("移除该时段",color=MaterialTheme.colorScheme.error)}}
    }
    BackHandler {back()}
    if(month!=0)Months(if(month==1)start else end,close={month=0}){if(month==1)start=it else end=it;month=0}
}
