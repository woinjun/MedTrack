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
// Product names are ready before their sales and stock snapshots. Do not block catalog refresh on them.
internal val LocalProducts=compositionLocalOf<List<Product>> {emptyList()}

@Composable
internal fun Catalog(repo:SalesRepository,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val products=LocalProducts.current
    var search by rememberSaveable {mutableStateOf("")}
    var month by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    var open by remember {mutableStateOf(false)}
    val totals by key(month){remember(repo){repo.catalog(month)}.collectAsState(emptyMap())}
    var deleted by rememberSaveable {mutableStateOf(products.isNotEmpty() && products.none {it.active})}
    val visible=products.filter {it.active!=deleted && it.full.matchesSearch(search)}
    val order=orderFor(visible,com.medtrack.data.OrderList.PRODUCTS,!deleted && search.isBlank(),{it.id})
    Page("产品管理",back,order){
        item {ManagementSearch("搜索产品",search){search=it}}
        if(deleted || products.any {!it.active})item {Segments(listOf("在用","已删除"),if(deleted)1 else 0){deleted=it==1}}
        item {Strip("产品 · "+visible.size){Button({go("product")}){Icon(Icons.Outlined.Add,null);Text("新增产品")}}}
        item {Strip(if(d.mode.purchases)"当月纯销" else "当月销量"){TextButton({open=true}){Icon(Icons.Outlined.DateRange,null);Text("  "+YearMonth.parse(month).cn())}}}
        if(visible.isEmpty())item {Caption(if(deleted)"没有匹配的已删除产品" else "没有匹配的在用产品")}
        items(order.rows,key={it.id}){p->order.Cell(this,p.id){
            val q=totals[p.id]?:ProductVolume(p.id,0,0)
            Surface(onClick={d.select(p.id)},shape=paperShape,modifier=Modifier.fillMaxWidth()){
                Row(Modifier.fillMaxWidth().heightIn(min=listRowHeight).padding(start=14.dp,end=4.dp,top=9.dp,bottom=9.dp),verticalAlignment=Alignment.CenterVertically){
                        Box {
                            Icon(p.symbol,null,Modifier.background(MaterialTheme.colorScheme.primary,paperShape).padding(7.dp).size(22.dp),tint=Color.White)
                            if(p.id==d.current?.id)Icon(Icons.Outlined.Check,"已选",Modifier.align(Alignment.BottomEnd).offset(3.dp,3.dp).background(Color(0xff108664),androidx.compose.foundation.shape.CircleShape).padding(2.dp).size(14.dp),tint=Color.White)
                        }
                        Column(Modifier.weight(1f).padding(horizontal=9.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(p.full+" · "+p.unit,fontWeight=FontWeight.SemiBold)
                            Caption("医院 "+displayQty(q.hospital)+" · 药店 "+displayQty(q.shop))
                        }
                        Text(displayQty(q.hospital+q.shop)+" "+p.unit,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                        IconButton({go("productEdit/"+p.id)}){Icon(Icons.Outlined.Edit,"编辑"+p.name,Modifier.size(19.dp))}
                    }
            }}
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
    val desk=LocalDesk.current
    val flags=desk.accounts.flags(p.id)
    val initialRule=desk.accounts.history(p.id).lastOrNull()
    val today=YearMonth.now().toString()
    val default=desk.settings(p.id).mode().resolve(desk.rules.policy(p.id,today))
    var funding by remember(p.id,initialRule){
        mutableStateOf(initialRule?.copy(month=today)?:FundingRule(p.id,today,false,if(default.inside==0)0 else 1,if(default.outside==0)0 else 1,0))
    }
    var companyPrice by remember(p.id,initialRule){mutableStateOf(initialRule?.let {amount(it.price,2)})}
    val fallback=prices.find {it.start.take(7)<=funding.month && it.end.take(7)>=funding.month}?.let {amount(it.cents,2)}.orEmpty()
    var opening by remember {mutableStateOf("0")}
    var editing by remember {mutableStateOf<ProductRate?>(null)}
    var custom by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    var confirming by remember {mutableStateOf(false)}
    val action=if(initial.active)"删除产品" else "恢复产品"
    if(confirming)AlertDialog({confirming=false},title={Text(action+"？")},
        text={Text(if(initial.active)"「${initial.name}」将从在用列表移除。价格、业绩、进货、兑现和未结余额全部保留。可在「已删除」中恢复。未保存的编辑会放弃。" else "恢复「${initial.name}」后可继续录入，原有记录保持不变。")},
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

    var expanded by rememberSaveable(id){mutableStateOf(id.isEmpty() || !flags.company)}
    if(editing==null)PageWithFooter(if(id=="")"新增产品" else "编辑产品",back,footer={
        Button({if(!busy){busy=true;scope.launch(Dispatchers.Main.immediate) {
            try {
                val rule=if(!flags.company)null else funding.copy(price=parseAmount(companyPrice?:fallback,2),
                    opening=if(initialRule==null)parseAmount(opening.removePrefix("-"),2)*(if(opening.startsWith("-"))-1 else 1) else 0)
                repo.saveProfile(p.copy(unit=p.unit.trim()),prices,funding=rule?.takeUnless {it==initialRule?.copy(month=today,opening=0)})
                back()
            }
            catch(e:IllegalArgumentException){error=e.message.orEmpty()}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="保存失败，请检查产品和单位是否重复"}
            finally {busy=false}
        }}},Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal=16.dp,vertical=8.dp).heightIn(min=48.dp),enabled=!busy){Text("保存产品")}
    }){
        if(id.isNotEmpty())item {
            LineWithAction(p.name,"产品资料 · "+p.unit,"",p.symbol,{expanded=!expanded}){
                Icon(if(expanded)Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight,"产品资料")
            }
        }
        if(expanded)item {Paper {
            if(id.isEmpty())Text("产品资料",fontWeight=FontWeight.Bold)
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
        if(flags.payout){
        item {Strip("兑现价格"){TextButton({editing=ProductRate(product=p.id,start=YearMonth.now().atDay(1).toString(),end=if(prices.isEmpty())"9999-12-31" else YearMonth.now().atEndOfMonth().toString(),cents=0)}){Text("＋ 添加兑现价")}}}
        if(prices.isEmpty())item {Caption("请设置每"+p.unit+"的兑现价和生效月份。")}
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
        }
        if(flags.company)item {FundingEditor(funding,initialRule==null,companyPrice?:fallback,opening,p.unit,
            {funding=it},{companyPrice=it},{opening=it})}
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
    Page("兑现价",back){
        item {Paper {
            Input("兑现价（元 / $unit）",value,decimals=2){value=it}
            Segments(listOf("长期有效","仅当月","指定区间"),type){type=it}
            Selector("生效月份",YearMonth.parse(start).cn(),Icons.Outlined.DateRange){month=1}
            if(type==2)Selector("截止月份",YearMonth.parse(end).cn(),Icons.Outlined.DateRange){month=2}
            Caption("新价格覆盖所选月份，已入账的销量保留原单价。临时调价请使用「添加兑现价」。")
        }}
        item {Button({save(r.copy(start="$start-01",end=finish,cents=price))},Modifier.fillMaxWidth(),enabled=price>0 && "$start-01"<=finish){Text("确定")}}
        if(r.cents>0)item {TextButton({save(null)}){Text("移除该时段",color=MaterialTheme.colorScheme.error)}}
    }
    BackHandler {back()}
    if(month!=0)Months(if(month==1)start else end,close={month=0}){if(month==1)start=it else end=it;month=0}
}
