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
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color

private fun sourceLabel(pharmacy:Boolean,source:Int)=(if(pharmacy)"药店" else "医院")+(if(source==0)"进货" else "纯销")

internal fun PerformanceRule.label(channels:Boolean=true):String {
    if(!channels)return if(inside==0)"按进货考核" else "按纯销考核"
    if(paired)return listOfNotNull(
        sourceLabel(false,inside).takeIf {inside!=2},
        sourceLabel(true,outside).takeIf {outside!=2}
    ).joinToString(" ＋ ")
    return listOfNotNull(
        "进货".takeIf {inside==0 || outside==0},
        "医院纯销".takeIf {inside==1},
        "药店纯销".takeIf {outside==1}
    ).joinToString(" ＋ ")+"（旧规则）"
}

@Composable
private fun SourceRow(pharmacy:Boolean,selected:Int,choose:(Int)->Unit){
    val kind=if(pharmacy)Kind.PHARMACY else Kind.HOSPITAL
    val colors=MaterialTheme.colorScheme
    val ink=if(pharmacy)Color(0xff097c69) else Color(0xff1263cd)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Icon(kind.terminalIcon,null,tint=colors.primary,modifier=Modifier.size(21.dp))
        Text(kind.terminalLabel,fontWeight=FontWeight.SemiBold,modifier=Modifier.widthIn(min=40.dp))
        Row(Modifier.weight(1f).selectableGroup().clip(RoundedCornerShape(13.dp)).background(colors.background).padding(4.dp)){
            listOf("纯销","进货").forEachIndexed {i,label->
                val active=selected==1-i
                Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if(active)ink else Color.Transparent)
                    .testTag(kind.terminalLabel+label).selectable(active,role=Role.RadioButton){choose(1-i)}
                    .heightIn(min=42.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                    if(active)Icon(Icons.Outlined.Check,null,Modifier.size(16.dp),tint=Color.White)
                    Text(label,fontSize=14.sp,color=if(active)Color.White else colors.onSurfaceVariant,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun Sources(rule:PerformanceRule?,rows:List<ActivityRow>,compact:Boolean=false,open:((String)->Unit)?=null){
    val d=LocalDesk.current
    if(!d.mode.channels && !compact)return
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        val parts=buildList {
            if(rule?.paired==true){
                if(rule.inside!=2)add(sourceLabel(false,rule.inside) to rows.filterNot {it.pharmacy})
                if(d.mode.channels && rule.outside!=2)add(sourceLabel(true,rule.outside) to rows.filter {it.pharmacy})
            }else{
            if(rule?.inside==0 || rule?.outside==0)add("进货" to rows.filter {it.order!=null})
            if(rule==null || rule.inside==1)add("医院纯销" to rows.filter {it.sale!=null && it.shop==null})
            if(rule==null || rule.outside==1)add("药店纯销" to rows.filter {it.sale!=null && it.shop!=null})
        }
        }
        parts.forEach { (label,items)->
            val qty=d.qty(items.sumOf {it.quantity})
            val cell=Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                .background(LocalContentColor.current.copy(.045f))
                .then(if(open!=null)Modifier.heightIn(min=48.dp).clickable {open(label)} else Modifier)
                .padding(8.dp,5.dp)
            if(compact)Column(cell){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    val symbol=when {
                        label.startsWith("药店")->Icons.Outlined.Storefront
                        label.startsWith("医院")->Icons.Outlined.Domain
                        else->Icons.Outlined.Inventory2
                    }
                    Icon(symbol,null,Modifier.size(16.dp),tint=if(label.startsWith("医院"))androidx.compose.ui.graphics.Color(0xFFA3EFFF) else LocalContentColor.current)
                    Text(label,fontSize=13.sp)
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(qty,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=17.sp)
                    if(open!=null)Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=hint)
                }
            }else Column(cell){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(label,color=hint,fontSize=13.sp,modifier=Modifier.weight(1f))
                    if(open!=null)Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=hint)
                }
                Text(qty,fontWeight=FontWeight.SemiBold)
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
    val modes=remember(d,p.id){d.settings(p.id)}
    val business=modes.mode()
    val rules=d.rules.filter {it.product==p.id}
    var month by rememberSaveable {mutableStateOf(draft?.start?:YearMonth.now().toString())}
    val base=draft?.takeIf {it.start==month}?:rules.policy(p.id,month)
    var inside by rememberSaveable(month,base){mutableIntStateOf(if(base.inside==0)0 else 1)}
    var outside by rememberSaveable(month,base){mutableIntStateOf(if(base.outside==0)0 else 1)}
    var calendar by remember {mutableStateOf(false)}
    val rule=PerformanceRule(p.id,month,inside,outside)
    val historical=month<business.start
    val periodMode=modes.mode(month)
    val activeRule=periodMode.resolve(if(historical)rules.policy(p.id,month) else rule)
    val rows=remember(d,p.id,month,activeRule){
        val activity=if(d.current?.id==p.id)d.activity else activityRows(p.id,d.all,d.orders,d.pharmacies)
        activity.filter {it.month==month && it.matches(activeRule)}
    }
    BackHandler {back()}
    Page("考核设置",back){
        item {Paper {
            Text(p.full.ifBlank {"新产品"},style=MaterialTheme.typography.titleMedium)
            Selector("生效月份",YearMonth.parse(month).cn(),Icons.Outlined.CalendarMonth){calendar=true}
            Caption(if(month<business.start)"该月份属于历史业务模式，无法在此修改。" else if(rules.any {it.start==month})"保存后替换该月规则，沿用至下一条规则生效。" else "从所选月份起生效，之前的月份保持原规则。")
        }}
        item {Paper {
            Text("考核来源",fontWeight=FontWeight.Bold)
            if(historical)Text(activeRule.label(periodMode.channels)) else {
            SourceRow(false,inside){inside=it}
            if(business.channels){
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.55f))
                SourceRow(true,outside){outside=it}
            }
            }
            if(!historical && !base.paired)Caption("当前沿用旧规则。应用后按上方选择重新计算。")
        }}
        item {Hero {
            Strip("当月试算"){Text(YearMonth.parse(month).cn(),color=hint)}
            BigNumber(amount(rows.sumOf {it.quantity})+" "+p.unit)
            Text(activeRule.label(periodMode.channels),color=hint,fontWeight=FontWeight.SemiBold)
            Text("医生结算只按纯销量和对应结算价计算。",color=hint,fontSize=13.sp)
        }}
        item {Button({apply(rule)},Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=enabled && month>=business.start && rule.label(business.channels).isNotBlank()){Text("应用考核规则")}}
        if(rules.isNotEmpty())item {Caption("历史与计划")}
        items(rules.filter {it.start>=business.start}.sortedByDescending {it.start}){r->Line(business.resolve(r).label(business.channels),r.start+" 起","",Icons.Outlined.Event){month=r.start}}
    }
    if(calendar)Months(month,close={calendar=false}){month=it;calendar=false}
}

@Composable
internal fun PurchaseForm(repo:SalesRepository,go:(String)->Unit,back:()->Unit,old:Purchase?=null){
    val d=LocalDesk.current
    val p=d.current
    if(p==null || !p.active){
        Page("进货录入",back){item {if(p==null)EmptyProducts(go) else Caption("请在看板选择启用的产品")}}
        return
    }
    var period by rememberSaveable {mutableStateOf(old?.period?:LocalDate.now().toString())}
    var hospital by rememberSaveable {mutableStateOf(old?.hospital.orEmpty())}
    var calendar by remember {mutableStateOf(false)}
    var pick by remember {mutableStateOf(false)}
    var quantity by rememberSaveable {mutableStateOf(old?.let {amount(it.quantity)}?:"")}
    var note by rememberSaveable {mutableStateOf(old?.note.orEmpty())}
    var error by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var review by remember {mutableStateOf<ReviewPurchase?>(null)}
    val scope=rememberCoroutineScope()
    val id=rememberSaveable {newId()}
    val monthly=period.length==7
    val start=if(monthly)period+"-01" else period.take(10)
    val end=if(monthly)YearMonth.parse(period).atEndOfMonth().toString() else period.takeLast(10)
    val months=remember(period){
        generateSequence(YearMonth.parse(start.take(7))){it.plusMonths(1)}
            .takeWhile {it.toString()<=end.take(7)}.take(121).toList()
    }
    val amounts=remember(period){mutableStateMapOf<String,String>()}
    val decisions=remember {mutableMapOf<String,Pair<String,Boolean>>()}
    val allowPharmacy=d.mode.channels && months.all {d.modes.mode(it.toString()).channels}
    val terminal=d.directory.find {it.id==hospital && it.active && (it.id !in d.excluded || old?.hospital==it.id) && (it.kind==Kind.HOSPITAL || allowPharmacy && it.kind==Kind.PHARMACY)}
    val ctx=androidx.compose.ui.platform.LocalContext.current
    fun submit(check:ReviewPurchase?=null,use:Boolean=true){
        if(busy)return
        if(check==null)decisions.clear() else decisions[check.row.id]=check.signature to use
        busy=true
        review=null
        scope.launch(Dispatchers.Main.immediate){
            try {
                require(terminal!=null) {"请选择归属终端"}
                require(months.size in 1..120) {"单次最多 120 个月"}
                val total=parseAmount(quantity)
                require(total>0 && total%1000==0L) {"请输入有效的正整数进货量"}
                val parts=months.map {m->
                    val from=maxOf(start,m.atDay(1).toString())
                    val until=minOf(end,m.atEndOfMonth().toString())
                    val qty=if(months.size==1)total else parseAmount(amounts[m.toString()].orEmpty())
                    Purchase(id+"-"+m,p.id,hospital,from,monthly,qty,note=note,through=until.takeIf {!monthly && it>from})
                }
                require(parts.sumOf {it.quantity.toBigDecimal()}==total.toBigDecimal()) {"各月分配之和必须等于总进货量"}
                if(old!=null){
                    require(parts.size==1) {"跨月请按月份分别修改"}
                    repo.changeOrder(old,parts.single(),decisions[old.id])
                }else repo.buyRange(parts.filter {it.quantity>0},decisions)
                Diagnostics.record(ctx,"purchase.saved parts="+parts.size)
                back()
            } catch(e:ReviewPurchase){review=e}
            catch(e:CancellationException){throw e}
            catch(e:IllegalArgumentException){Diagnostics.record(ctx,"purchase.validation",e);error=e.message.orEmpty()}
            catch(e:Exception){Diagnostics.record(ctx,"purchase.failed",e);error="未保存，请检查录入内容"}
            finally {busy=false}
        }
    }
    Page(if(old==null)"进货录入" else "编辑进货",back){
        item {Paper {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                BadgeIcon(p.symbol);Text(p.full,fontWeight=FontWeight.Bold)
            }
            HorizontalDivider()
            Selector("归属终端",terminal?.name.orEmpty(),terminal?.kind?.terminalIcon?:Icons.Outlined.Storefront){pick=true}
            Selector("进货日期",periodLabel(period),Icons.Outlined.DateRange){calendar=true}
        }}
        item {Paper {Input("进货量 "+p.unit,quantity){quantity=it}}}
        if(months.size in 2..120)items(months){m->Input(m.cn()+"进货量",amounts[m.toString()].orEmpty()){amounts[m.toString()]=it}}
        item {Input("备注",note){note=it}}
        item {Button({submit()},Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!busy){Text(if(old==null)"保存进货" else "保存修改")}}
    }
    if(calendar)Months(period,range=true,close={calendar=false}){period=it;calendar=false}
    if(pick)TerminalPicker(false,allowPharmacy,hospital,{pick=false},{kind->
        pick=false
        go(if(kind==Kind.PHARMACY)"pharmacies" else "terminals")
    }){hospital=it;pick=false}
    review?.let {check->
        Sheet("核对进货",{review=null}){
            Caption(periodLabel(check.row.period)+" · 本次 "+amount(check.row.quantity)+" "+p.unit)
            if(check.crossing.isNotEmpty()){
                Text("进货日期交叉，继续将累计以下记录与本次进货。")
                LazyColumn(Modifier.heightIn(max=150.dp)){
                    items(check.crossing){o->
                        Line(periodLabel(o.period),if(o.counted)"查看或修改原记录" else "将恢复的明细",d.qty(o.quantity),Icons.Outlined.Edit){
                            review=null;go("record/order/"+o.id)
                        }
                    }
                }
            }
            if(check.overlap.isNotEmpty()){
                Text("已有重叠记录 · "+d.qty(check.overlap.sumOf {it.quantity}),fontWeight=FontWeight.Bold)
                LazyColumn(Modifier.heightIn(max=190.dp)){
                    items(check.overlap){o->Caption(periodLabel(o.period)+"  "+d.qty(o.quantity))}
                }
                if(check.restore.isNotEmpty())Caption("采用本次后将恢复 "+check.restore.size+" 笔明细，合计 "+d.qty(check.restore.sumOf {it.quantity}))
                OutlinedButton({submit(check,false)},Modifier.fillMaxWidth()){Text("沿用原记录，本次仅留档")}
            }
            Button({submit(check)},Modifier.fillMaxWidth()){Text(if(check.overlap.isEmpty())"确认追加本笔" else "采用本次，重叠记录留档")}
            TextButton({review=null},Modifier.fillMaxWidth()){Text("取消")}
        }
    }
    Failure(error){error=""}
}

@Composable
internal fun BusinessPage(repo:SalesRepository,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    var choosing by remember {mutableStateOf(false)}
    var channels by rememberSaveable(p?.id,d.mode){mutableStateOf(d.mode.channels)}
    var tracking by rememberSaveable(p?.id,d.tracking){mutableStateOf(d.tracking)}
    var links by remember(p?.id,d.linked){mutableStateOf(d.linked)}
    var picking by remember {mutableStateOf(false)}
    val terminals=d.terminals(channels)
    var excluded by remember(p?.id,d.excluded){mutableStateOf(d.excluded)}
    var pickingOrders by remember {mutableStateOf(false)}
    if(pickingOrders)TerminalChoices("进货终端",terminals,terminals.map {it.id}.toSet()-excluded,{pickingOrders=false}){selected->
        val visible=terminals.map {it.id}.toSet()
        excluded=(excluded-visible)+(visible-selected)
        pickingOrders=false
    }
    if(picking)TerminalChoices("盘点终端",terminals,links,{picking=false}){links=it;picking=false}
    var purchases by rememberSaveable(p?.id,d.mode){mutableStateOf(d.mode.purchases)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    if(choosing)ProductSheet {choosing=false}
    Page("业务管理",back){
        if(p==null){item {Caption("请先在产品管理中新增产品")};return@Page}
        item {Line(p.name,p.spec,"",p.symbol){choosing=true}}
        item {Paper {
            ModeToggle("药店销售",channels){channels=it}
            HorizontalDivider()
            ModeToggle("进货管理",purchases){purchases=it}
            if(purchases)Selector("进货终端","已选 "+terminals.count {it.id !in excluded}+" 家",Icons.Outlined.Inventory2){pickingOrders=true}
            HorizontalDivider()
            ModeToggle("库存管理",tracking){tracking=it}
            if(tracking)Selector("盘点终端","已选 "+terminals.count {it.id in links}+" 家",Icons.Outlined.Inventory2){picking=true}
        }}
        item {Caption("底栏预览")}
        item {
            var selected by rememberSaveable(purchases){mutableIntStateOf(0)}
            Box(Modifier.fillMaxWidth().clip(paperShape)){
                AppDock(purchases,selected,preview=true){selected=it}
            }
        }
        item {Paper {
            Text(YearMonth.now().cn()+" 起生效",fontWeight=FontWeight.Bold)
            Caption("保存后重新计算本月业绩。之前月份、原始记录和医生结算保持不变。")
        }}
        item {Button({
            busy=true
            scope.launch(Dispatchers.Main.immediate){
                try {repo.businessSettings(p.id,channels,purchases,tracking,links,excluded.takeIf {purchases && it!=d.excluded});back()}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="保存失败，请重试"}
                finally {busy=false}
            }
        },Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=p.active && !busy && (channels!=d.mode.channels || purchases!=d.mode.purchases || tracking!=d.tracking || tracking && links!=d.linked || purchases && excluded!=d.excluded)){Text("保存设置")}}
    }
    Failure(error){error=""}
}

@Composable
private fun ModeToggle(title:String,checked:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().clickable {change(!checked)},verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Column(Modifier.weight(1f).padding(end=12.dp,top=8.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){BadgeIcon(when(title){"药店销售"->Icons.Outlined.LocalPharmacy;"库存管理"->Icons.Outlined.Warehouse;else->Icons.Outlined.Inventory2});Text(title,style=MaterialTheme.typography.titleMedium)}
        }
        Switch(checked,change)
    }
}
