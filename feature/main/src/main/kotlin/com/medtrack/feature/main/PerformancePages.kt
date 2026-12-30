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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color

private val sources=listOf("进货","纯销","不考核")
internal fun PerformanceRule.label(channels:Boolean=true)=if(!channels)"按"+sources[inside]+"考核" else listOfNotNull(
    if(inside==2)null else "院内"+sources[inside],
    if(outside==2)null else "院外"+sources[outside]).joinToString(" ＋ ")

@Composable
internal fun Sources(rule:PerformanceRule?,rows:List<ActivityRow>){
    val d=LocalDesk.current
    if(!d.mode.channels)return
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        listOf("院内","院外").forEachIndexed {i,side->
            val mode=if(!d.mode.purchases)null else if(i==0)rule?.inside else rule?.outside
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).background(Color.White.copy(.1f)).padding(10.dp,7.dp)){
                Text(side+(mode?.let {sources[it]}?:""),color=hint,fontSize=13.sp)
                Text(if(mode==2)"—" else d.qty(rows.filter {(it.shop==null)==(i==0)}.sumOf {it.quantity}),fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun RulePage(repo:SalesRepository,id:String,back:()->Unit){
    val p=LocalDesk.current.products.find {it.id==id}?:return
    val scope=rememberCoroutineScope()
    var error by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    RuleEditor(p,null,back,!busy){rule->
        busy=true
        scope.launch(Dispatchers.Main.immediate){
            try {repo.saveRule(rule);back()}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="规则未保存，请稍后重试"}
            finally {busy=false}
        }
    }
    Failure(error){error=""}
}

@Composable
internal fun RuleEditor(p:Product,draft:PerformanceRule?,back:()->Unit,enabled:Boolean=true,apply:(PerformanceRule)->Unit){
    val d=LocalDesk.current
    val rules=d.rules.filter {it.product==p.id}
    var month by rememberSaveable {mutableStateOf(draft?.start?:YearMonth.now().toString())}
    val base=d.mode.resolve(draft?.takeIf {it.start==month}?:rules.policy(p.id,month))
    var inside by rememberSaveable(month,base){mutableIntStateOf(base.inside)}
    var outside by rememberSaveable(month,base){mutableIntStateOf(base.outside)}
    var calendar by remember {mutableStateOf(false)}
    val rule=PerformanceRule(p.id,month,inside,if(d.mode.channels)outside else inside)
    val rows=activityRows(p.id,d.all,d.orders).filter {it.month==month && it.matches(rule)}
    BackHandler {back()}
    Page("考核设置",back){
        item {Paper {
            Text(p.full.ifBlank {"新产品"},style=MaterialTheme.typography.titleMedium)
            Selector("生效月份",YearMonth.parse(month).cn(),Icons.Outlined.CalendarMonth){calendar=true}
            Caption(if(month<d.mode.start)"该月份属于历史业务模式，无法在此修改。" else if(rules.any {it.start==month})"保存后替换该月规则，沿用至下一条规则生效。" else "从所选月份起生效，之前的月份保持原规则。")
        }}
        item {Paper {
            if(!d.mode.channels){
                Text("统一考核",fontWeight=FontWeight.Bold)
                Segments(listOf("按进货","按纯销"),inside){inside=it}
            } else {
            Text("院内考核",fontWeight=FontWeight.Bold)
            Segments(sources,inside){inside=it}
            Text("院外考核",fontWeight=FontWeight.Bold)
            Segments(sources,outside){outside=it}
            }
        }}
        item {Paper {
            Strip("当月试算"){Text(amount(rows.sumOf {it.quantity})+" "+p.unit,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)}
            Caption(rule.label(d.mode.channels).ifBlank {"请至少选择一个考核来源"})
            Caption("医生结算只按纯销量和对应结算价计算。")
        }}
        item {Button({apply(rule)},Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=enabled && month>=d.mode.start && rule.label(d.mode.channels).isNotBlank()){Text("应用考核规则")}}
        if(rules.isNotEmpty())item {Caption("历史与计划 · 点击月份调整")}
        items(rules.filter {it.start>=d.mode.start}.sortedByDescending {it.start}){r->Line(d.mode.resolve(r).label(d.mode.channels),r.start+" 起","",Icons.Outlined.Event){month=r.start}}
    }
    if(calendar)Months(month,close={calendar=false}){month=it;calendar=false}
}

@Composable
internal fun Channel(hospital:String?,shop:String?,whole:Boolean=false,set:(String?)->Unit){
    val d=LocalDesk.current
    Segments(listOf("院内","院外"),if(shop==null)0 else 1){set(if(it==0)null else "")}
    if(shop!=null){
        Input("院边药店（选填）",shop){set(it)}
        val names=(d.all.filter {it.hospital==hospital}.mapNotNull {it.shop}+d.orders.filter {it.hospital==hospital}.mapNotNull {it.outlet})
            .distinct().filter {it.isNotBlank() && it.contains(shop.trim(),true) && it!=shop}
        if(names.isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            names.forEach {name->AssistChip({set(name)},{Text(name)})}
        }
        if(shop.isBlank())Caption(if(whole)"留空表示该医院全部院外药店的月合计。" else "留空记为院外未细分，仍归属所选医院。")
    }
}

@Composable
internal fun PurchaseForm(repo:SalesRepository,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    if(p==null || !p.active){
        Page("进货录入",back){item {if(p==null)EmptyProducts(go) else Caption("请在看板选择启用的产品")}}
        return
    }
    var monthly by rememberSaveable {mutableStateOf(false)}
    var hospital by rememberSaveable {mutableStateOf("")}
    var shop by rememberSaveable {mutableStateOf<String?>(null)}
    var date by rememberSaveable {mutableStateOf(LocalDate.now().toString())}
    var month by rememberSaveable {mutableStateOf(date.take(7))}
    var calendar by remember {mutableStateOf(false)}
    var pick by remember {mutableStateOf(false)}
    var quantity by rememberSaveable {mutableStateOf("")}
    var note by rememberSaveable {mutableStateOf("")}
    var error by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var review by remember {mutableStateOf<ReviewPurchase?>(null)}
    val scope=rememberCoroutineScope()
    val id=rememberSaveable {newId()}
    val hospitals=d.directory.filter {it.kind==Kind.HOSPITAL && it.active}
    fun submit(check:ReviewPurchase?=null,use:Boolean=true){
        if(busy)return
        busy=true
        review=null
        scope.launch(Dispatchers.Main.immediate){
            try {
                require(hospitals.any {it.id==hospital}) {"请选择归属医院"}
                repo.buy(Purchase(id,p.id,hospital,if(monthly)month+"-01" else date,monthly,parseAmount(quantity),shop?.trim()?.takeIf {d.mode.channels && d.modes.mode(if(monthly)month else date.take(7)).channels},note),check?.signature,use)
                back()
            } catch(e:ReviewPurchase){review=e}
            catch(e:CancellationException){throw e}
            catch(e:IllegalArgumentException){error=e.message.orEmpty()}
            catch(_:Exception){error="未保存，请检查录入内容"}
            finally {busy=false}
        }
    }
    Page("进货录入",back){
        item {Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            ActionTile("逐笔进货",Icons.Outlined.Inventory2,!monthly){monthly=false}
            ActionTile("整月进货",Icons.Outlined.CalendarMonth,monthly){monthly=true}
        }}
        item {Paper {
            Text(p.full,style=MaterialTheme.typography.titleMedium)
            Selector("归属医院",d.names[hospital].orEmpty(),Icons.Outlined.Domain){pick=true}
            if(hospitals.isEmpty())TextButton({go("customer")}){Text("新增客户与医院")}
            if(d.mode.channels && d.modes.mode(if(monthly)month else date.take(7)).channels)Channel(hospital,shop,monthly){shop=it}
        }}
        item {Paper {
            if(monthly)Selector("进货月份",YearMonth.parse(month).cn(),Icons.Outlined.DateRange){calendar=true}
            else DateButton("进货日期",date){date=it}
            Input("进货量 "+p.unit,quantity){quantity=it}
            Input("备注",note){note=it}
            Caption("进货只用于统计与考核，不生成医生应结算金额。")
        }}
        item {Button({submit()},Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!busy){Text("保存进货")}}
    }
    if(calendar)Months(month,close={calendar=false}){month=it;calendar=false}
    if(pick)Sheet("选择医院",{pick=false}){
        var query by remember {mutableStateOf("")}
        Input("搜索医院",query){query=it}
        LazyColumn(Modifier.heightIn(max=400.dp)){
            items(hospitals.filter {it.name.contains(query.trim(),true)}){h->
                Line(h.name,"",if(h.id==hospital)"已选" else "",Icons.Outlined.Domain){if(hospital!=h.id && shop!=null)shop="";hospital=h.id;pick=false}
            }
        }
    }
    review?.let {check->
        Sheet("核对进货",{review=null}){
            Caption((if(monthly)month else date)+" · 本次 "+quantity+" "+p.unit)
            if(check.overlap.isEmpty())Text("同日已有相同数量，请确认这是一笔新的进货。")
            else {
                Text("已有重叠记录 · "+d.qty(check.overlap.sumOf {it.quantity}),fontWeight=FontWeight.Bold)
                LazyColumn(Modifier.heightIn(max=190.dp)){
                    items(check.overlap){o->Caption((if(o.monthly)o.month else o.date)+"  "+(o.outlet?.ifBlank {"院外"}?:"院内")+"  "+d.qty(o.quantity))}
                }
                if(check.restore.isNotEmpty())Caption("改用逐笔后将恢复 "+check.restore.size+" 笔明细，合计 "+d.qty(check.restore.sumOf {it.quantity}))
                OutlinedButton({submit(check,false)},Modifier.fillMaxWidth()){Text("沿用原记录，本次仅留档")}
            }
            Button({submit(check)},Modifier.fillMaxWidth()){Text(if(check.overlap.isEmpty())"确认追加本笔" else "采用本次，重叠记录留档")}
        }
    }
    Failure(error){error=""}
}

@Composable
internal fun BusinessPage(repo:SalesRepository,back:()->Unit){
    val d=LocalDesk.current
    var channels by rememberSaveable {mutableStateOf(d.mode.channels)}
    var purchases by rememberSaveable {mutableStateOf(d.mode.purchases)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    Page("业务管理",back){
        item {Caption("全局开关 · 对全部产品生效")}
        item {Paper {
            ModeToggle("区分院内外","分别记录院内、院外，可细分院边药店。",channels){channels=it}
            HorizontalDivider()
            ModeToggle("进货管理","启用进货录入、进货报表和产品考核设置。",purchases){purchases=it}
        }}
        item {Hero {
            Text("调整后的界面",style=MaterialTheme.typography.titleMedium)
            Text(if(purchases)"看板  /  纯销  /  进货  /  结算" else "看板  /  销量  /  结算")
            Text(if(purchases)"进货录入、纯销录入、结算录入" else "销量录入、结算录入",color=hint)
            Text(if(channels)"分别显示院内和院外" else "统一统计，不再选择渠道",color=hint)
        }}
        item {Paper {
            Text(YearMonth.now().cn()+" 起生效",fontWeight=FontWeight.Bold)
            Caption("保存后重新计算本月业绩。之前月份、原始记录和医生结算保持不变。")
            Caption(when {
                !purchases->"统一按销量考核。重新启用后按产品规则计算。"
                !channels->"双进货产品沿用进货，其余默认按纯销，可在产品中调整。"
                else->"每个产品可独立设置院内和院外的考核方式。"
            })
        }}
        item {Button({
            busy=true
            scope.launch(Dispatchers.Main.immediate){
                try {repo.setBusiness(channels,purchases);back()}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="保存失败，请重试"}
                finally {busy=false}
            }
        },Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!busy && (channels!=d.mode.channels || purchases!=d.mode.purchases)){Text("保存设置")}}
    }
    Failure(error){error=""}
}

@Composable
private fun ModeToggle(title:String,detail:String,checked:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().clickable {change(!checked)},verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Column(Modifier.weight(1f).padding(end=12.dp,top=8.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Text(title,style=MaterialTheme.typography.titleMedium)
            Caption(detail)
        }
        Switch(checked,change)
    }
}
