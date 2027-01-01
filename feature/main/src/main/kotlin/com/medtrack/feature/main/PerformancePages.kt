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
        Icon(kind.terminalIcon,null,tint=markTint(kind.terminalIcon),modifier=Modifier.size(21.dp))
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
    val parts=remember(rule,rows,d.mode.channels){
        var inside=0L
        var outside=0L
        var orders=0L
        for(row in rows){
            if(rule?.paired==true){
                if(row.pharmacy)outside+=row.quantity else inside+=row.quantity
            }else{
                if(row.order!=null)orders+=row.quantity
                if(row.sale!=null){
                    if(row.shop==null)inside+=row.quantity else outside+=row.quantity
                }
            }
        }
        buildList {
            if(rule?.paired==true){
                if(rule.inside!=2)add(sourceLabel(false,rule.inside) to inside)
                if(d.mode.channels && rule.outside!=2)add(sourceLabel(true,rule.outside) to outside)
            }else{
                if(rule?.inside==0 || rule?.outside==0)add("进货" to orders)
                if(rule==null || rule.inside==1)add("医院纯销" to inside)
                if(rule==null || rule.outside==1)add("药店纯销" to outside)
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        parts.forEach { (label,total)->
            val symbol=when {
                label.startsWith("药店")->PharmacyMark
                label.startsWith("医院")->HospitalMark
                else->Icons.Outlined.Inventory2
            }
            val ink=if(!compact)markTint(symbol) else if(symbol==HospitalMark)Color(0xFFA3EFFF) else Color.White
            val background=if(compact)Color.White.copy(.06f) else MaterialTheme.colorScheme.surface.copy(.58f)
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).background(background)
                .then(if(open!=null)Modifier.heightIn(min=48.dp).clickable {open(label)} else Modifier)
                .padding(horizontal=9.dp,vertical=6.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    Icon(symbol,null,Modifier.size(17.dp),tint=ink)
                    Text(label,color=hint,fontSize=13.sp)
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(d.qty(total),Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=17.sp)
                    if(open!=null)Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=hint)
                }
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
        item {SummaryCard(SummaryKind.Detail) {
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
                android.widget.Toast.makeText(ctx,"进货已保存",android.widget.Toast.LENGTH_SHORT).show()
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
            Selector("归属终端",terminal?.name.orEmpty(),terminal?.kind?.terminalIcon?:HospitalMark){pick=true}
            Selector("进货日期",periodLabel(period),Icons.Outlined.DateRange){calendar=true}
        }}
        item {Paper {Input("进货量 "+p.unit,quantity,decimals=3){quantity=it}}}
        if(months.size in 2..120)items(months){m->Input(m.cn()+"进货量",amounts[m.toString()].orEmpty(),decimals=3){amounts[m.toString()]=it}}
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

private data class BusinessOptions(
    val channels:Boolean,val purchases:Boolean,val tracking:Boolean,
    val links:Set<String>,val excluded:Set<String>
)

@Composable
internal fun BusinessPage(repo:SalesRepository,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    if(p==null){
        Page("业务管理",back){item {Caption("请先在产品管理中新增产品")}}
        return
    }
    key(p.id){
        val context=androidx.compose.ui.platform.LocalContext.current
        val stored=BusinessOptions(d.mode.channels,d.mode.purchases,d.tracking,d.linked,d.excluded)
        var pending by remember {mutableStateOf<BusinessOptions?>(null)}
        var saving by remember {mutableStateOf(false)}
        var leave by remember {mutableStateOf(false)}
        var choosing by remember {mutableStateOf(false)}
        var picker by remember {mutableStateOf("")}
        var error by remember {mutableStateOf("")}
        val scope=rememberCoroutineScope()
        val options=pending?:stored
        val terminals=remember(d.directory,options.channels){d.terminals(options.channels)}
        val visible=remember(terminals){terminals.map {it.id}.toSet()}
        // Keep optimistic edits until the Room snapshot catches up with the last transaction.
        LaunchedEffect(stored,pending,saving){
            if(!saving && stored==pending)pending=null
        }
        fun close(){if(saving)leave=true else back()}
        BackHandler(saving && picker.isEmpty()){leave=true}
        fun update(next:BusinessOptions){
            if(!p.active || next==options)return
            pending=next
            if(saving)return
            saving=true
            scope.launch(Dispatchers.Main.immediate) {
                var saved=options
                try {
                    while(true){
                        val target=pending?:break
                        if(saved==target)break
                        repo.businessSettings(p.id,
                            channels=target.channels.takeIf {it!=saved.channels},
                            purchases=target.purchases.takeIf {it!=saved.purchases},
                            enabled=target.tracking.takeIf {it!=saved.tracking},
                            terminals=target.links.takeIf {it!=saved.links},
                            excluded=target.excluded.takeIf {it!=saved.excluded})
                        saved=target
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){
                    Diagnostics.record(context,"business.save",e)
                    pending=saved
                    leave=false
                    error="设置未保存，已恢复上一次的选择。请重试。"
                }finally{saving=false}
                if(leave)back()
            }
        }
        if(choosing)ProductSheet {choosing=false}
        if(picker.isNotEmpty()){
            val orders=picker=="进货终端"
            val checked=if(orders)visible-options.excluded else options.links
            TerminalChoices(picker,terminals,checked,{picker=""}){ids->
                picker=""
                update(if(orders) options.copy(excluded=(options.excluded-visible)+(visible-ids))
                    else options.copy(links=(options.links-visible)+(ids intersect visible)))
            }
        }
        Page("业务管理",::close){
            item {Line(p.name,p.spec,"",p.symbol){if(!saving)choosing=true}}
            item {Paper {
                ModeToggle("药店销售",options.channels,p.active){update(options.copy(channels=it))}
                HorizontalDivider()
                ModeToggle("进货管理",options.purchases,p.active){update(options.copy(purchases=it))}
                if(options.purchases)Selector("进货终端","已选 "+visible.count {it !in options.excluded}+" 家",Icons.Outlined.Inventory2){if(p.active)picker="进货终端"}
                HorizontalDivider()
                ModeToggle("库存管理",options.tracking,p.active){update(options.copy(tracking=it))}
                if(options.tracking)Selector("盘点终端","已选 "+visible.count {it in options.links}+" 家",Icons.Outlined.Warehouse){if(p.active)picker="盘点终端"}
            }}
            item {Caption("底栏预览")}
            item {
                var selected by rememberSaveable(options.purchases){mutableIntStateOf(0)}
                Box(Modifier.fillMaxWidth().clip(paperShape)){
                    AppDock(options.purchases,selected,preview=true){selected=it}
                }
            }
        }
        Failure(error){error=""}
    }
}

@Composable
private fun ModeToggle(title:String,checked:Boolean,enabled:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().toggleable(checked,enabled,Role.Switch,change),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Column(Modifier.weight(1f).padding(end=12.dp,top=8.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){BadgeIcon(when(title){"药店销售"->PharmacyMark;"库存管理"->Icons.Outlined.Warehouse;else->Icons.Outlined.Inventory2});Text(title,style=MaterialTheme.typography.titleMedium)}
        }
        Switch(checked,null,enabled=enabled)
    }
}
