package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import java.time.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip

internal fun periodLabel(period:String):String {
    val current=YearMonth.now().year
    fun month(m:YearMonth)=(if(m.year==current)"" else "${m.year}年")+"${m.monthValue}月"
    if(period.length==7)return month(YearMonth.parse(period))
    val a=LocalDate.parse(period.take(10))
    val b=LocalDate.parse(period.takeLast(10))
    val left=month(YearMonth.from(a))+"${a.dayOfMonth}日"
    if(a==b)return left
    val right=when {
        a.year!=b.year->"${b.year}年${b.monthValue}月"
        a.month!=b.month->"${b.monthValue}月"
        else->""
    }
    return left+" – "+right+"${b.dayOfMonth}日"
}

internal val Purchase.period get()=if(monthly)month else date+through?.let {"/"+it}.orEmpty()

@Composable
internal fun Months(period:String,range:Boolean=false,close:()->Unit,choose:(String)->Unit){
    val m=YearMonth.parse(period.take(7))
    var year by remember {mutableIntStateOf(m.year)}
    var start by remember {mutableStateOf(if(period.length==7)m.atDay(1).toString() else period.take(10))}
    var end by remember {mutableStateOf(if(period.length==7)m.atEndOfMonth().toString() else period.takeLast(10))}
    AlertDialog(close,title={Text(if(range)"选择日期" else "选择月份")},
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
                Caption("自定义区间")
                DateButton("开始日期",start){start=it}
                DateButton("结束日期",end){end=it}
                if(start>end)Text("结束日期不能早于开始日期")
            }
        }},confirmButton={Column {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(close){Text("取消")}
                if(range)TextButton({choose("$start/$end")},enabled=start<=end){Text("应用区间")}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                val today=LocalDate.now()
                val quick=buildList {
                    if(range){add("今天" to today.toString());add("昨天" to today.minusDays(1).toString())}
                    add("本月" to YearMonth.now().toString());add("上月" to YearMonth.now().minusMonths(1).toString())
                }
                for((label,value) in quick){
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primary.copy(.09f))
                        .clickable {choose(if(value.length==10)value+"/"+value else value)}.heightIn(min=48.dp),contentAlignment=Alignment.Center){
                        Text(label,fontSize=14.sp,color=MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }})
}

internal fun sourcePath(label:String,period:String)="source/"+label+"/"+period.replace("/","~")

private data class VolumeGroup(val id:String,val first:ActivityRow,val count:Int,val total:Long)

private fun List<ActivityRow>.volumeGroups(key:(ActivityRow)->String)=groupBy(key)
    .map { (id,batch)->VolumeGroup(id,batch.first(),batch.size,batch.sumOf {it.quantity}) }
    .sortedByDescending {it.total}

@Composable
internal fun SourcePage(kind:String,initial:String,back:()->Unit){
    val d=LocalDesk.current
    var period by rememberSaveable {mutableStateOf(initial)}
    var choosing by remember {mutableStateOf(false)}
    val order=kind.endsWith("进货")
    val pharmacy=kind.startsWith("药店")
    val month=YearMonth.parse(period.take(7))
    val start=if(period.length==7)month.atDay(1).toString() else period.take(10)
    val end=if(period.length==7)month.atEndOfMonth().toString() else period.takeLast(10)
    val rows=remember(d.activity,kind,period){d.activity.filter {it.start>=start && it.end<=end && (it.order!=null)==order &&
        (kind=="进货" || it.pharmacy==pharmacy)}}
    val groups=remember(rows,pharmacy,order){rows.volumeGroups {r->
        if(pharmacy && !order)r.sale?.pharmacyId?:"legacy:"+r.shop.orEmpty() else r.hospital
    }}
    Page(kind,back){
        item {SummaryCard(if(order)SummaryKind.Purchase else SummaryKind.Sales){
            Strip(if(order)"总进货量" else "总纯销量"){
                TextButton({choosing=true}){Text(periodLabel(period))}
            }
            VolumeNumber(remember(rows){rows.sumOf {it.quantity}})
            Text(d.current?.full.orEmpty(),color=hint,fontSize=14.sp)
        }}
        item {Text(if(kind=="进货")"各终端进货" else "各"+kind,style=MaterialTheme.typography.titleMedium)}
        if(groups.isEmpty())item {Caption("暂无记录")}
        items(groups,key={it.id}){(id,first,_,total)->
            val store=pharmacy || id in d.pharmacies
            val name=d.names[id]?:if(store)id.removePrefix("legacy:").ifBlank {"未指定药店"} else first.sale?.hospitalName?:"历史医院"
            Paper {Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                BadgeIcon(if(store)PharmacyMark else HospitalMark)
                Text(name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                Text(d.qty(total),fontWeight=FontWeight.Bold)
            }}
        }
    }
    if(choosing)Months(period,true,close={choosing=false}){period=it;choosing=false}
}

@Composable
private fun HospitalTabs(mode:Int,choose:(Int)->Unit){
    val colors=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(12.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().background(colors.surfaceVariant,shape).padding(4.dp)){
        val segment=maxWidth/2
        val x=androidx.compose.animation.core.animateDpAsState(if(mode==0)0.dp else segment,androidx.compose.animation.core.tween(150),label="hospitalTab")
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.value.roundToPx(),0) }.width(segment).height(48.dp).background(colors.surface,RoundedCornerShape(9.dp)))
        Row {
            listOf("按客户","按科室").forEachIndexed {i,label->
                val ink=if(mode==i)colors.primary else colors.onSurfaceVariant
                Row(Modifier.weight(1f).height(48.dp).clip(shape).selectable(mode==i){choose(i)},
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                    Icon(if(i==0)DoctorMark else DepartmentMark,null,Modifier.size(19.dp),tint=ink)
                    Spacer(Modifier.width(6.dp))
                    Text(label,color=ink,fontSize=15.sp,fontWeight=if(mode==i)FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

internal enum class Report { Performance,Sales,Purchases }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Volume(report:Report,initial:String,go:(String)->Unit,active:Boolean=true,back:(()->Unit)?=null){
    var period by rememberSaveable(initial){mutableStateOf(initial)}
    val d=LocalDesk.current
    val p=d.current
    var hospital by rememberSaveable(p?.id){mutableStateOf<String?>(null)}
    var dept by rememberSaveable(p?.id){mutableStateOf<String?>(null)}
    var mode by rememberSaveable(p?.id){mutableIntStateOf(0)}
    var choosing by remember {mutableStateOf(false)}
    val month=YearMonth.parse(period.take(7))
    val a=if(period.length==7)month.atDay(1) else LocalDate.parse(period.take(10))
    val b=if(period.length==7)month.atEndOfMonth() else LocalDate.parse(period.takeLast(10))
    var view by rememberSaveable(p?.id,report){mutableStateOf(report)}
    var archive by rememberSaveable(p?.id) {mutableStateOf(false)}
    val label=when(view){
        Report.Performance->"业绩"
        Report.Sales->if(d.mode.purchases)"纯销" else "销量"
        Report.Purchases->"进货"
    }
    val stores=d.pharmacies
    val split=view!=Report.Purchases && d.mode.channels && d.modes.mode(a.toString()).channels &&
        d.modes.none {it.start in a.toString().take(7)..b.toString().take(7) && !it.channels}
    val detail=hospital!=null
    val source=if(view==Report.Performance)d.performance else d.activity
    val scopeRows=remember(source,period,hospital){source.filter {it.start>=a.toString() && it.end<=b.toString() && (hospital==null || hospital==it.hospital)}}
    val rows=remember(scopeRows,view,dept){scopeRows.filter {
        (when(view){Report.Performance->true;Report.Sales->it.sale!=null;Report.Purchases->it.order!=null}) &&
        (dept==null || it.sale?.department.orEmpty()==dept)
    }}
    val byDept=detail && mode==1 && dept==null
    val hasStores=remember(rows,stores){rows.any {it.hospital in stores}}
    val grouped=remember(rows,detail,byDept,archive,view){
        if(archive || detail && view==Report.Purchases)emptyList()
        else (if(detail)rows.filter {it.sale!=null} else rows).volumeGroups {
            when {
                !detail->it.hospital
                byDept->it.sale?.department.orEmpty()
                else->requireNotNull(it.sale).customer
            }
        }
    }
    val total=remember(rows){rows.sumOf {it.quantity}}
    fun up(){
        when {
            archive->archive=false
            dept!=null->dept=null
            view!=report->{view=report;mode=0}
            hospital!=null->{hospital=null;mode=0}
            else->back?.invoke()
        }
    }
    BackHandler(active && (detail || archive || back!=null)){up()}
    val content:@Composable (Modifier)->Unit={modifier->
      key(hospital,dept,view,archive,mode){
        LazyColumn(modifier.fillMaxSize().testTag(if(view==Report.Purchases)"purchaseList" else "volumeList"),contentPadding=if(back==null)mainInsets else PaddingValues(16.dp,4.dp,16.dp,24.dp),verticalArrangement=sectionSpacing){
            if(p==null){item {EmptyProducts(go)};return@LazyColumn}
            if(detail || archive)item {TextButton({up()}){
                val crumb=listOfNotNull(d.names[hospital],dept?.let {d.names[it]?:"未设科室"})
                Text("返回  /  "+crumb.joinToString(" · ").ifBlank {"全部终端"})
            }}
            item {SummaryCard(when(view){
                Report.Purchases->SummaryKind.Purchase
                Report.Sales->SummaryKind.Sales
                Report.Performance->SummaryKind.Performance
            }) {
                Strip("期间"+label){
                    TextButton({choosing=true},colors=ButtonDefaults.textButtonColors(contentColor=LocalContentColor.current),
                        contentPadding=PaddingValues(0.dp)){
                        Text(periodLabel(period),Modifier.background(MaterialTheme.colorScheme.surface.copy(.68f),RoundedCornerShape(12.dp)).padding(12.dp,6.dp),fontSize=14.sp)
                    }
                }
                VolumeNumber(total)
                Text(p.full,Modifier.padding(bottom=4.dp),color=hint,fontSize=14.sp)
                val rule=if(view==Report.Performance && YearMonth.from(a)==YearMonth.from(b))d.modes.mode(month.toString()).resolve(d.rules.policy(p.id,month.toString())) else null
                if(split && view==Report.Sales && !detail)Sources(null,scopeRows,open={go(sourcePath(it,period))})
                else if(split && rule!=null)Sources(rule,rows)
                if(view==Report.Performance && rule==null)Text("跨月业绩按各月生效规则计算",color=hint,fontSize=13.sp)
            }}
            if(period.length!=7)item {Caption("仅统计完整落在所选日期内的区间和整月记录。")}
            if(view==Report.Purchases && !archive)item {Line("进货记录","含未计入的留档记录","",Icons.Outlined.Inventory2){archive=true}}
            if(archive || hospital!=null && view==Report.Purchases){
                val orders=d.orders.filter {it.product==p.id && (hospital==null || hospital==it.hospital) &&
                    (archive || it.counted) && it.date>=a.toString() &&
                    (if(it.monthly)YearMonth.parse(it.month).atEndOfMonth().toString() else it.through?:it.date)<=b.toString()}
                if(orders.isEmpty())item {Caption("暂无进货记录")}
                items(orders,key={it.id}){o->Box(Modifier.fillMaxWidth().clip(paperShape).clickable {go("record/order/"+o.id)}){Paper {
                    Strip((if(o.hospital in stores)"药店 · " else "医院 · ")+d.names[o.hospital].orEmpty()){Text(d.qty(o.quantity),fontWeight=FontWeight.Bold)}
                    Caption(periodLabel(o.period)+" · "+if(o.counted)"已计入" else "留档")
                    if(o.note.isNotEmpty())Text(o.note)
                }}}
            } else {
              if(hospital!=null && view==Report.Performance && d.mode.purchases && dept==null){
                val comparison=d.activity.filter {it.hospital==hospital && it.start>=a.toString() && it.end<=b.toString()}
                item {Paper {
                    Text("进货与纯销对照",style=MaterialTheme.typography.titleMedium)
                    listOf(Report.Sales,Report.Purchases).forEach {kind->
                        val sum=comparison.filter {(it.order!=null)==(kind==Report.Purchases)}.sumOf {it.quantity}
                        Strip(if(kind==Report.Sales)"纯销" else "进货"){
                            TextButton({view=kind;mode=0}){Text(d.qty(sum))}
                        }
                    }
                }}
              }
                if(hospital!=null && rows.any {it.order!=null})item {Paper {
                    Strip("终端进货业绩"){Text(d.qty(rows.filter {it.order!=null}.sumOf {it.quantity}))}
                    Caption("已计入终端合计，不分摊给医生。")
                }}
                if(view==Report.Sales && detail && dept==null){
                    item {HospitalTabs(mode){mode=it}}
                }
                item {Text(when {
                    !detail->(if(view==Report.Purchases || hasStores)"各终端" else "各医院")+label
                    byDept->"科室"+label
                    else->"客户"+label
                },style=MaterialTheme.typography.titleMedium)}
                if(grouped.isEmpty())item {Caption(if(view==Report.Performance && hospital!=null)"本期没有直接计入医生的业绩" else "暂无记录")}
                items(grouped,key={it.id}){(id,first,count,quantity)->
                    val s=first.sale
                    val value=d.qty(quantity)
                    val title=when {
                        !detail->d.names[id]?:s?.hospitalName?:"历史医院"
                        byDept->s?.departmentName.orEmpty().ifBlank {"未设科室"}
                        else->d.name(id)
                    }
                    val sub=when {
                        !detail && view!=Report.Sales && id in stores->"药店"
                        !detail && (view==Report.Purchases || view==Report.Performance && hasStores)->"医院"
                        !detail->""
                        byDept->count.toString()+" 笔"
                        else->s?.departmentName.orEmpty()
                    }
                    val icon=when {
                        !detail && id in stores->PharmacyMark
                        !detail->HospitalMark
                        byDept->DepartmentMark
                        else->DoctorMark
                    }
                    Line(title,sub,value,icon){
                        when {
                            !detail->hospital=id
                            byDept->dept=id
                            else->go("account/"+id)
                        }
                    }
                }
            }
        }
    }
    }
    if(back==null)content(Modifier) else Scaffold(
        containerColor=MaterialTheme.colorScheme.background,
        topBar={TopAppBar(title={Text(if(view==report)"业绩详情" else label+"明细")},
            colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent,scrolledContainerColor=androidx.compose.ui.graphics.Color.Transparent),
            navigationIcon={IconButton({up()}){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回")}})}
    ){padding->content(Modifier.padding(padding))}
    if(choosing)Months(period,true,close={choosing=false}){period=it;choosing=false;mode=0;dept=null}
}

private data class Event(val id:String,val date:String,val time:Long,val kind:Int,val label:String,val change:Long?,val detail:String,val note:String)
@Composable
internal fun Doctor(id:String,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    val events=remember(d,id){
        val sales=d.rows.filter {it.customer==id}.map {
            val price=it.lockedPrice?:d.rates.find {r->r.product==it.product && r.start<=(it.day?:it.month+"-01") && r.end>=(it.day?:it.month+"-01")}?.cents
            Event(it.id,it.through?:it.day?:YearMonth.parse(it.month).atEndOfMonth().toString(),it.created,0,"纯销",it.earned(d.rates),
                (it.day?:it.month)+(it.through?.let {end->" 至 $end"}?:"")+(if(d.mode.channels && d.modes.mode(it.month).channels)" · "+(it.shop?.ifBlank {"院外"}?:"院内") else "")+" · "+d.qty(it.quantity)+(price?.let {v->" × "+displayMoney(v)}?:""),it.note)
        }
        val bills=d.bills.filter {it.customer==id || it.recipient==id}.map {
            val inward=it.recipient==id
            val pay=it.recipient==null
            Event(it.id,it.date,it.created,if(pay)1 else 2,if(pay)"结算" else if(inward)"转入" else "转出",
                if(inward)it.cents else -it.cents,it.date+" · "+if(pay)it.method else d.name(if(inward)it.customer else it.recipient.orEmpty()),it.note)
        }
        var total=0L
        (sales+bills).sortedWith(compareBy<Event> {it.date}.thenBy {it.time}).map {total+=it.change?:0;it to total}.reversed()
    }
    var filter by rememberSaveable(id,p?.id){mutableIntStateOf(0)}
    Page("个人账本",back){
        if(p==null){item {EmptyProducts(go)};return@Page}
        item {SummaryCard(SummaryKind.Detail) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){BadgeIcon(DoctorMark);Text(d.name(id)+" · "+p.full)}
            Text(d.info(id),color=hint)
            BigNumber(balanceText(d.left(id)))
            val v=d.balances[id]?:Position()
            Text("应结算 "+displayMoney(v.due)+"    已结算 "+displayMoney(v.paid),color=hint)
        }}
        if(d.doctors[id]?.archived==false && p.active)item {Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf("录销量" to "sales","记结算" to "payment","转余额" to "move").forEach {(label,path)->
                OutlinedButton({go("$path/$id")},Modifier.weight(1f),enabled=path!="move" || d.left(id)>0){Text(label)}
            }
        }}
        item {Segments(listOf("全部","纯销","结算","转账"),filter){filter=it}}
        val shown=events.filter {filter==0 || it.first.kind+1==filter}
        if(shown.isEmpty())item {Caption("暂无记录")}
        items(shown,key={it.first.id}){(e,total)->
            val ink=listOf(Color(0xff00623c),Color(0xffa01c32),Color(0xff784000))[e.kind]
            val bg=listOf(Color(0xffd6f9e9),Color(0xffffe4e7),Color(0xffffedb1))[e.kind]
            CompositionLocalProvider(LocalContentColor provides ink){
                Column(Modifier.fillMaxWidth().clip(paperShape).background(bg).clickable {go("record/"+(if(e.kind==0)"sale" else "bill")+"/"+e.id)}.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Strip(e.label){Text(e.change?.let {(if(it>=0)"+" else "−")+displayMoney(kotlin.math.abs(it))}?:"待定价",fontWeight=FontWeight.Bold)}
                    Text(e.detail,fontSize=14.sp)
                    if(e.note.isNotBlank())Text(e.note)
                    Text("余额  "+balanceText(total),fontSize=13.sp)
                }
            }
        }
    }
}
