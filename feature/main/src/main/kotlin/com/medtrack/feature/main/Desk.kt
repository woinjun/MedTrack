package com.medtrack.feature.main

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
import java.time.*
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight

// Stored glyph indices are shared by existing products and backups.
private val capsule=ImageVector.Builder("Capsule",24.dp,24.dp,24f,24f).apply {
    path(stroke=SolidColor(Color.Black),strokeLineWidth=1.9f,strokeLineCap=StrokeCap.Round){
        moveTo(4.6f,12.4f)
        lineTo(12.4f,4.6f)
        curveTo(17.1f,-.1f,24.1f,6.9f,19.4f,11.6f)
        lineTo(11.6f,19.4f)
        curveTo(6.9f,24.1f,-.1f,17.1f,4.6f,12.4f)
        close()
        moveTo(8.5f,8.5f)
        lineTo(15.5f,15.5f)
        moveTo(13.6f,7.2f)
        lineTo(14.6f,6.2f)
    }
}.build()
private val tablet=ImageVector.Builder("Tablet",24.dp,24.dp,24f,24f).apply {
    path(stroke=SolidColor(Color.Black),strokeLineWidth=1.9f,strokeLineCap=StrokeCap.Round){
        moveTo(12f,3f)
        curveTo(17f,3f,21f,7f,21f,12f)
        curveTo(21f,17f,17f,21f,12f,21f)
        curveTo(7f,21f,3f,17f,3f,12f)
        curveTo(3f,7f,7f,3f,12f,3f)
        close()
        moveTo(8f,16f)
        lineTo(16f,8f)
    }
}.build()
internal val glyphs=listOf(Icons.Outlined.Vaccines,capsule,tablet,Icons.Outlined.Medication,Icons.Outlined.WaterDrop)
internal val Product.symbol get()=glyphs.getOrNull(glyph?:0)?:glyphs.first()
internal val Product.full get()=listOf(name,spec).filter {it.isNotBlank()}.joinToString(" · ")+(if(active)"" else "（已删除）")
internal class Desk(selected:String,val products:List<Product>,val all:List<Sale>,val rates:List<ProductRate>,val entries:List<BookEntry>,val people:List<Customer>,val directory:List<DirectoryItem>,val rules:List<PerformanceRule>,val orders:List<Purchase>,val defaults:List<BusinessMode>,val overrides:List<ProductMode>,val stock:Inventory=Inventory(),val select:(String)->Unit) {
    val current=products.find {it.id==selected}?:products.firstOrNull {it.active}
    fun settings(id:String)=defaults.forProduct(id,overrides)
    val modes=settings(current?.id.orEmpty())
    val mode=modes.mode()
    val tracking=current?.active==true && current.id in stock.products
    val excluded=stock.excluded[current?.id].orEmpty()
    val linked=stock.terminals(current?.id.orEmpty())
    fun terminals(channels:Boolean)=directory.filter {it.active && (it.kind==Kind.HOSPITAL || channels && it.kind==Kind.PHARMACY && !isPharmacyHeader(it.name))}
    val tracked=if(tracking)terminals(mode.channels).filter {it.id in linked}.sortedBy {it.kind!=Kind.HOSPITAL} else emptyList()
    val counts=stock.counts.filter {it.product==current?.id}.groupBy {it.terminal}
    val latest=tracked.mapNotNull {counts[it.id]?.firstOrNull()}
    val rows=all.filter {it.product==current?.id}
    val pharmacies=directory.filter {it.kind==Kind.PHARMACY}.map {it.id}.toSet()
    val productOrders=orders.filter {it.product==current?.id}
    val activity=activityRows(current?.id.orEmpty(),rows,productOrders,pharmacies)
    val stockActivity=if(tracking)activity.groupBy {it.stockTerminal()} else emptyMap()
    val performance=activity.performance(current?.id.orEmpty(),rules,modes)
    val bills=entries.filter {it.product==current?.id}
    val balances=positions(current?.id.orEmpty(),rows,rates,bills)
    val missing=rows.count {it.lockedPrice==null && it.earned(rates)==null}
    val doctors=people.associateBy {it.id}
    val names=directory.associate {it.id to it.name}
    fun name(id:String)=doctors[id]?.name?:"已归档"
    fun info(id:String)=doctors[id]?.let {listOfNotNull(names[it.hospital],names[it.department]).joinToString(" · ")}.orEmpty()
    fun left(id:String)=balances[id]?.left?:0L
    fun qty(q:Long)=amount(q)+" "+current?.unit.orEmpty()
}
internal val LocalDesk=staticCompositionLocalOf<Desk>{error("缺少产品信息")}
internal fun balanceText(left:Long)=if(left<0)"超兑 "+displayMoney(-left) else displayMoney(left)
internal fun YearMonth.cn()="${year}年${monthValue}月"

@Composable
internal fun Paper(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().clip(paperShape).background(MaterialTheme.colorScheme.surface).padding(horizontal=16.dp,vertical=13.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable
internal fun Line(title:String,subtitle:String,value:String,icon:ImageVector,action:()->Unit){
    Row(Modifier.fillMaxWidth().clip(paperShape).background(MaterialTheme.colorScheme.surface).clickable(onClick=action).padding(horizontal=14.dp,vertical=if(subtitle.isBlank())10.dp else 13.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        BadgeIcon(icon)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(title,fontWeight=FontWeight.SemiBold)
            if(subtitle.isNotBlank())Caption(subtitle)
        }
        if(value.isNotEmpty())Text(value,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary,modifier=Modifier.widthIn(max=150.dp))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
internal fun BigNumber(value:String){Text(value,fontWeight=FontWeight.Bold,fontSize=34.sp,lineHeight=41.sp,letterSpacing=(-0.8).sp)}
@Composable
internal fun Strip(title:String,action:@Composable ()->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
        action()
    }
}
@Composable
internal fun EmptyProducts(go:(String)->Unit){
    var choosing by remember {mutableStateOf(false)}
    val history=LocalDesk.current.products.isNotEmpty()
    if(choosing)ProductSheet {choosing=false}
    Paper {Text(if(history)"暂无在用产品" else "还没有产品",fontWeight=FontWeight.Bold);Caption("添加产品和结算价后，即可按产品记录销量与结算。")
        if(history)TextButton({choosing=true}){Text("查看历史产品")}
        Button({go("product")},Modifier.fillMaxWidth()){Text("新增产品")}}
}
@Composable
private fun Totals(go:(String)->Unit,board:Boolean=false){
    val d=LocalDesk.current
    val a=d.balances.values
    val labels=listOf("应结算","已结算","未结算")
    val values=listOf(a.sumOf {it.due},a.sumOf {it.paid},a.sumOf {it.left.coerceAtLeast(0)})
    val muted=hint
    Column(Modifier.fillMaxWidth().clickable {go("summary/2")}){
        if(board)Text(labels[2],style=MaterialTheme.typography.titleMedium) else Text(labels[2],color=muted)
        BigNumber(displayMoney(values[2]))
    }
    HorizontalDivider(color=muted.copy(alpha=.24f))
    Row {repeat(2){i->Column(Modifier.weight(1f).clickable {go("summary/"+i)}){
        if(board)MetricLabel(labels[i]) else Text(labels[i],fontSize=13.sp,color=muted)
        Text(displayMoney(values[i]),fontWeight=FontWeight.Bold,fontSize=17.sp)
    }}}
    if(d.missing>0)Text("${d.missing} 笔销量缺少结算价，暂未计入应结算",fontSize=13.sp,modifier=Modifier.clickable {go("productEdit/"+d.current?.id)})
}
@Composable
internal fun Dashboard(repo:SalesRepository?,go:(String)->Unit,monthClick:(String)->Unit){
    val d=LocalDesk.current
    val p=d.current
    var period by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    var calendar by remember {mutableStateOf(false)}
    val now=YearMonth.parse(period.take(7))
    val monthly=period.length==7
    val selectedRows=remember(d,period){d.performance.filter {if(monthly)it.month==period else it.start>=period.take(10) && it.end<=period.takeLast(10)}}
    val policy=d.modes.mode(period.take(7)).resolve(d.rules.policy(p?.id.orEmpty(),period.take(7)))
    val title=if(!monthly)"期间业绩" else if(now==YearMonth.now())"本月业绩" else "月度业绩"
    val goals=repo?.goals?.collectAsState(emptyList())?.value.orEmpty()
    val key="product:"+p?.id
    val target=goals.firstOrNull {it.month==now.toString() && it.unit==key}?.quantity
    val amounts=remember(d){d.performance.groupBy {it.month}.mapValues {it.value.sumOf {s->s.quantity}}}
    val q=selectedRows.sumOf {it.quantity}
    val ratio=target?.takeIf {it>0}?.let {q.toFloat()/it}
    var choosing by remember {mutableStateOf(false)}
    var saving by remember {mutableStateOf(false)}
    var failed by remember {mutableStateOf(false)}
    var edit by remember(p?.id) {mutableStateOf<String?>(null)}
    var year by rememberSaveable {mutableIntStateOf(now.year)}
    val scope=rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(),contentPadding=mainInsets,verticalArrangement=sectionSpacing) {
        if(p==null){item {EmptyProducts(go)};return@LazyColumn}
        item {Line(p.name,if(p.active)p.spec else "已删除 · 仅查看历史","",p.symbol){choosing=true}}
        item {Hero(summary=true,performance=true,modifier=Modifier.clip(RoundedCornerShape(20.dp))) {
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                TextButton({calendar=true}){Text(periodLabel(period))}
                if(p.active && d.mode.purchases)IconButton({go("rules/"+p.id)},Modifier.size(48.dp)){Icon(Icons.Outlined.Tune,"考核设置",Modifier.size(21.dp))}
            }
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("performanceCard").clickable(onClickLabel="查看业绩详情"){monthClick(period.replace("/","~"))},verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){BigNumber(d.qty(q))}
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,"业绩详情",tint=hint)
            }
            if(monthly || period.take(7)==period.takeLast(10).take(7))Sources(policy,selectedRows,compact=true,open={go(sourcePath(it,period))})
            if(monthly){
            Box(Modifier.padding(vertical=6.dp)){Rail(ratio?.coerceIn(0f,1f)?:0f,true)}
            Row {
                Column(Modifier.weight(1f).testTag("editGoal").clickable(enabled=p.active) {failed=false;edit=target?.let {amount(it)}.orEmpty()}){
                    Row(verticalAlignment=Alignment.CenterVertically){MetricLabel(if(now==YearMonth.now())"本月目标" else "月度目标");Spacer(Modifier.width(6.dp));if(p.active)Icon(Icons.Outlined.Edit,"编辑目标",Modifier.size(15.dp))}
                    Text(target?.let {d.qty(it)}?:if(p.active)"点击设置" else "—",fontWeight=FontWeight.Bold)
                }
                Column(Modifier.weight(1f)){MetricLabel("完成率");Text(ratio?.let {java.text.DecimalFormat("0.#").format(it*100)+"%"}?:"—",fontWeight=FontWeight.Bold)}
            }
            }
        }}
        edit?.let {raw->item {
            val number=runCatching {parseAmount(raw)}.getOrNull()
            Paper {
                Input("目标（"+p.unit+"）",raw){edit=it}
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Button({if(!saving)scope.launch(Dispatchers.Main.immediate){
                        saving=true
                        try {repo?.target(now,key,number!!);edit=null}
                        catch(e:CancellationException){throw e}
                        catch(_:Exception){failed=true}
                        finally {saving=false}
                    }},enabled=!saving && (number?:0)>0){Text("保存")}
                    TextButton({edit=null}){Text("取消")}
                }
                if(failed)Text("目标未保存，请检查存储空间",color=MaterialTheme.colorScheme.error)
            }
        }}
        item {Hero(blue=true,summary=true) {Totals(go,board=true)}}
        item {Paper {
            Strip("月度业绩"){Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.height(34.dp)){
                IconButton({year--},enabled=year>1900){Icon(Icons.Outlined.Remove,"上一年")}
                Text(year.toString()+"年")
                IconButton({year++},enabled=year<9999){Icon(Icons.Outlined.Add,"下一年")}
            }}
            val data=(1..12).map {amounts[YearMonth.of(year,it).toString()]?:0L}
            val high=data.max().coerceAtLeast(1)
            Row(Modifier.padding(end=48.dp),verticalAlignment=Alignment.Bottom){
                data.forEachIndexed {i,v->
                    val m=YearMonth.of(year,i+1)
                    Column(Modifier.weight(1f).clickable {monthClick(m.toString())},horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.width(12.dp).height((5+77*v.toFloat()/high).dp).background(if(now==m)lake else lake.copy(alpha=.32f),RoundedCornerShape(6.dp)))
                        Caption((i+1).toString())
                    }
                }
            }
            Caption("全年合计  "+d.qty(data.sum()))
        }}
        if(d.tracking)item {StockSummary(go)}
    }
    if(calendar)Months(period,true,close={calendar=false}){period=it;edit=null;calendar=false}
    if(choosing) ProductSheet {choosing=false}

}

@Composable
internal fun Settlement(go:(String)->Unit){
    val d=LocalDesk.current
    val groups=d.balances.keys.groupBy {d.doctors[it]?.hospital?:"unknown"}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=mainInsets,verticalArrangement=sectionSpacing){
        val p=d.current
        if(p==null){item {EmptyProducts(go)};return@LazyColumn}
        item {Hero(blue=true,summary=true) {Text(p.full,color=hint,fontSize=14.sp);Totals(go)}}
        item {Text("各医院未结算",style=MaterialTheme.typography.titleMedium)}
        if(groups.isEmpty())item {Caption("暂无记录")}
        items(groups.toList().sortedByDescending {it.second.sumOf {k->d.left(k).coerceAtLeast(0)}}){(id,ids)->
            val over=ids.sumOf {(-d.left(it)).coerceAtLeast(0)}
            Line(d.names[id]?:"未设置医院","${ids.size} 位医生"+if(over>0)" · 超兑 "+displayMoney(over) else "",
                displayMoney(ids.sumOf {d.left(it).coerceAtLeast(0)}),Icons.Outlined.Domain){go("hospitalBalance/"+id)}
        }
    }
}
@Composable
internal fun Balances(route:String,id:String,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val hospital=route=="hospitalBalance"
    val label=if(hospital)d.names[id]?:"未设置医院" else listOf("应结算","已结算","未结算")[id.toInt()]
    val rows=d.balances.filterKeys {!hospital || (d.doctors[it]?.hospital?:"unknown")==id}
        .mapValues {(_,v)->when {hospital->v.left;id=="0"->v.due;id=="1"->v.paid;else->v.left}}
        .filterValues {hospital || it>0}.toList().sortedByDescending {it.second}
    Page(label,back){
        item {Hero {Text(d.current?.full.orEmpty()+" · "+if(hospital)"未结算" else label);BigNumber(displayMoney(rows.sumOf {it.second.coerceAtLeast(0)}))}}
        if(rows.isEmpty())item {Caption("暂无记录")}
        items(rows){(key,v)->Line(d.name(key),d.info(key),balanceText(v),Icons.Outlined.Person){go("account/"+key)}}
    }
}

@Composable
private fun MetricLabel(label:String){
    Text(label,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium,color=hint)
}
