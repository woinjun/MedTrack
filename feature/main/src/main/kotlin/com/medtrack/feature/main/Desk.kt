package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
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
import androidx.compose.ui.draw.drawWithCache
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
internal class Desk(selected:String,val products:List<Product>,val all:List<Sale>,val rates:List<ProductRate>,val entries:List<BookEntry>,val people:List<Customer>,val directory:List<DirectoryItem>,val rules:List<PerformanceRule>,val orders:List<Purchase>,val defaults:List<BusinessMode>,val overrides:List<ProductMode>,val stock:Inventory=Inventory(),previous:Desk?=null,val select:(String)->Unit) {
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
    val rows:List<Sale> = previous?.takeIf {it.current?.id==current?.id && it.all===all}?.rows?:all.filter {it.product==current?.id}
    val pharmacies=directory.filter {it.kind==Kind.PHARMACY}.map {it.id}.toSet()
    val productOrders:List<Purchase> = previous?.takeIf {it.current?.id==current?.id && it.orders===orders}?.productOrders?:orders.filter {it.product==current?.id}
    val activity:List<ActivityRow> = previous?.takeIf {it.rows===rows && it.productOrders===productOrders && it.pharmacies==pharmacies}?.activity?:activityRows(current?.id.orEmpty(),rows,productOrders,pharmacies)
    val stockActivity=if(tracking)activity.groupBy {it.stockTerminal()} else emptyMap()
    val performance:List<ActivityRow> = previous?.takeIf {it.current?.id==current?.id && it.activity===activity && it.rules===rules && it.modes==modes}?.performance?:activity.performance(current?.id.orEmpty(),rules,modes)
    val bills:List<BookEntry> = previous?.takeIf {it.current?.id==current?.id && it.entries===entries}?.bills?:entries.filter {it.product==current?.id}
    val balances:Map<String,Position> = previous?.takeIf {it.current?.id==current?.id && it.rows===rows && it.rates===rates && it.bills===bills}?.balances?:positions(current?.id.orEmpty(),rows,rates,bills)
    val missing:Int = previous?.takeIf {it.rows===rows && it.rates===rates}?.missing?:rows.count {it.lockedPrice==null && it.earned(rates)==null}
    val doctors=people.associateBy {it.id}
    val names=directory.associate {it.id to it.name}
    fun name(id:String)=doctors[id]?.name?:"已归档"
    fun info(id:String)=doctors[id]?.let {listOfNotNull(names[it.hospital],names[it.department]).joinToString(" · ")}.orEmpty()
    fun left(id:String)=balances[id]?.left?:0L
    fun qty(q:Long)=amount(q)+" "+current?.unit.orEmpty()
}
internal val LocalDesk=compositionLocalOf<Desk>{error("缺少产品信息")}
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
internal fun VolumeNumber(quantity:Long){
    val unit=LocalDesk.current.current?.unit.orEmpty()
    Text(buildAnnotatedString {
        append(amount(quantity))
        withStyle(SpanStyle(fontSize=17.sp,fontWeight=FontWeight.SemiBold)){append(" "+unit)}
    },fontWeight=FontWeight.Bold,fontSize=34.sp,lineHeight=41.sp,letterSpacing=(-.6).sp)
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
    val labels=listOf("应结算","已结算","未结算")
    val values=remember(d.balances){
        val a=d.balances.values
        listOf(a.sumOf {it.due},a.sumOf {it.paid},a.sumOf {it.left.coerceAtLeast(0)})
    }
    val muted=hint
    Column(Modifier.fillMaxWidth().clickable {go("summary/2")}){
        Strip(labels[2]){
            if(!board)Text(d.current?.full.orEmpty(),Modifier.widthIn(max=155.dp),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,color=hint,fontSize=14.sp)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(18.dp))
        }
        BigNumber(displayMoney(values[2]))
    }
    HorizontalDivider(color=muted.copy(alpha=.24f))
    Row {repeat(2){i->Column(Modifier.weight(1f).clickable {go("summary/"+i)}){
        MetricLabel(labels[i])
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
    val selectedRows=remember(d.performance,period){d.performance.filter {if(monthly)it.month==period else it.start>=period.take(10) && it.end<=period.takeLast(10)}}
    val policy=d.modes.mode(period.take(7)).resolve(d.rules.policy(p?.id.orEmpty(),period.take(7)))
    val title=if(!monthly)"期间业绩" else if(now==YearMonth.now())"本月业绩" else "月度业绩"
    val goals=repo?.goals?.collectAsState(emptyList())?.value.orEmpty()
    val key="product:"+p?.id
    val target=goals.firstOrNull {it.month==now.toString() && it.unit==key}?.quantity
    val amounts=remember(d.performance){d.performance.groupingBy {it.month}.fold(0L){sum,row->sum+row.quantity}}
    val q=remember(selectedRows){selectedRows.sumOf {it.quantity}}
    val ratio=target?.takeIf {it>0}?.let {q.toFloat()/it}
    var choosing by remember {mutableStateOf(false)}
    var saving by remember {mutableStateOf(false)}
    var failed by remember {mutableStateOf(false)}
    var edit by remember(p?.id) {mutableStateOf<String?>(null)}
    var year by rememberSaveable {mutableIntStateOf(now.year)}
    val scope=rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(),contentPadding=mainInsets,verticalArrangement=sectionSpacing) {
        if(p==null){item {EmptyProducts(go)};return@LazyColumn}
        item {
            val colors=MaterialTheme.colorScheme
            Row(Modifier.fillMaxWidth().clip(paperShape).background(colors.surface).clickable {choosing=true}.padding(14.dp,9.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(p.symbol,null,Modifier.background(colors.primaryContainer,RoundedCornerShape(10.dp)).padding(7.dp).size(20.dp),tint=colors.primary)
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    Text(p.name,Modifier.weight(1f,false),fontWeight=FontWeight.SemiBold)
                    val detail=if(p.active)listOf(p.spec,p.unit).filter {it.isNotBlank()}.joinToString(" / ") else "已删除 · 仅查看历史"
                    Text(detail,Modifier.widthIn(max=132.dp),fontSize=13.sp,color=colors.onSurfaceVariant)
                }
                Icon(Icons.Outlined.KeyboardArrowDown,"切换产品",Modifier.size(19.dp),tint=colors.onSurfaceVariant)
            }
        }
        item {
            val setGoal={ failed=false; edit=target?.let {amount(it)}.orEmpty() }
            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF203E78),Color(0xFF2663A8))),RoundedCornerShape(22.dp)).padding(horizontal=18.dp,vertical=12.dp)) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(title,style=MaterialTheme.typography.titleMedium)
                        TextButton({calendar=true},Modifier.widthIn(max=164.dp),colors=ButtonDefaults.textButtonColors(contentColor=Color.White)){
                            Text(periodLabel(period),Modifier.background(Color.White.copy(.13f),RoundedCornerShape(12.dp)).padding(10.dp,3.dp),fontSize=13.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        if(p.active && d.mode.purchases)IconButton({go("rules/"+p.id)}){Icon(Icons.Outlined.Tune,"考核设置",Modifier.size(21.dp))}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Row(Modifier.heightIn(min=48.dp).testTag("performanceCard").clickable(onClickLabel="查看业绩详情"){monthClick(period.replace("/","~"))},verticalAlignment=Alignment.CenterVertically){
                                Text(buildAnnotatedString {
                                    append(amount(q))
                                    withStyle(SpanStyle(fontSize=14.sp)){append(" "+p.unit)}
                                },Modifier.weight(1f,false),fontWeight=FontWeight.Bold,fontSize=37.sp,lineHeight=42.sp)
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,"业绩详情",Modifier.size(19.dp),tint=hint)
                            }
                            if(monthly)Row(Modifier.heightIn(min=40.dp).testTag("editGoal").clickable(enabled=p.active,onClick=setGoal),verticalAlignment=Alignment.CenterVertically){
                                val goal=target?.let {d.qty(it)}?:if(p.active)"点击设置" else "—"
                                Text(if(now==YearMonth.now())"本月目标" else "月度目标",fontSize=13.sp,color=hint)
                                Text(goal,Modifier.weight(1f,false).padding(start=6.dp),fontSize=14.sp,lineHeight=19.sp,fontWeight=FontWeight.Bold)
                                if(p.active)Icon(Icons.Outlined.Edit,"编辑目标",Modifier.padding(start=5.dp).size(15.dp))
                            }
                        }
                        if(monthly)GoalRing(ratio,p.active,setGoal)
                    }
                    if(monthly || period.take(7)==period.takeLast(10).take(7)){
                        HorizontalDivider(Modifier.padding(top=12.dp,bottom=6.dp),color=Color.White.copy(.18f))
                        Sources(policy,selectedRows,compact=true,open={go(sourcePath(it,period))})
                    }
                }
            }
        }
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
        item {Paper {
            Strip("月度业绩"){Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.height(34.dp)){
                IconButton({year--},enabled=year>1900){Icon(Icons.Outlined.Remove,"上一年")}
                Text(year.toString()+"年")
                IconButton({year++},enabled=year<9999){Icon(Icons.Outlined.Add,"下一年")}
            }}
            val data=remember(amounts,year){(1..12).map {amounts[YearMonth.of(year,it).toString()]?:0L}}
            MonthlyLine(data,if(now.year==year)now.monthValue else 0){monthClick(YearMonth.of(year,it).toString())}
            Caption("全年合计  "+d.qty(data.sum()))
        }}
        item {Hero(blue=true) {Totals(go,board=true)}}
        if(d.tracking)item {StockSummary(go)}
    }
    if(calendar)Months(period,true,close={calendar=false}){period=it;edit=null;calendar=false}
    if(choosing) ProductSheet {choosing=false}

}

@Composable
internal fun Settlement(go:(String)->Unit){
    val d=LocalDesk.current
    val groups=remember(d.balances,d.doctors){
        d.balances.keys.groupBy {d.doctors[it]?.hospital?:"unknown"}.map { (id,ids)->
            Triple(id,ids,ids.sumOf {d.left(it).coerceAtLeast(0)})
        }.sortedByDescending {it.third}
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=mainInsets,verticalArrangement=sectionSpacing){
        val p=d.current
        if(p==null){item {EmptyProducts(go)};return@LazyColumn}
        item {Hero(blue=true,summary=true) {Totals(go)}}
        item {Text("各医院未结算",style=MaterialTheme.typography.titleMedium)}
        if(groups.isEmpty())item {Caption("暂无记录")}
        items(groups,key={it.first}){(id,ids,total)->
            val over=ids.sumOf {(-d.left(it)).coerceAtLeast(0)}
            Line(d.names[id]?:"未设置医院","${ids.size} 位医生"+if(over>0)" · 超兑 "+displayMoney(over) else "",
                displayMoney(total),HospitalMark){go("hospitalBalance/"+id)}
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
        items(rows,key={it.first}){(key,v)->Line(d.name(key),d.info(key),balanceText(v),DoctorMark){go("account/"+key)}}
    }
}

@Composable
private fun MetricLabel(label:String){
    Text(label,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium,color=hint)
}

@Composable
private fun GoalRing(ratio:Float?,enabled:Boolean,edit:()->Unit){
    val ice=Color(0xFFA3EFFF)
    val percent=ratio?.let {java.text.DecimalFormat("0.#").format(it*100)+"%"}?:"—"
    Box(Modifier.size(106.dp).testTag("goalRing").clickable(enabled=enabled,onClickLabel="设置目标",onClick=edit),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize().padding(6.dp)){
            val stroke=Stroke(9.dp.toPx(),cap=StrokeCap.Round)
            drawCircle(Color.White.copy(.16f),style=stroke)
            val sweep=(ratio?:0f).coerceIn(0f,1f)*360f
            if(sweep>0f){
                drawArc(Brush.linearGradient(listOf(ice,Color(0xFF53CAFF))),-90f,sweep,false,style=stroke)
                val angle=Math.toRadians(sweep.toDouble())
                drawCircle(Color(0xFF203E78),3.dp.toPx(),center+Offset(kotlin.math.sin(angle).toFloat(),-kotlin.math.cos(angle).toFloat())*(size.width/2))
            }
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            Text(percent,color=ice,fontSize=when{percent.length<=4->23.sp;percent.length<=6->18.sp;else->13.sp},fontWeight=FontWeight.Bold)
            Text("完成率",fontSize=12.sp,lineHeight=17.sp)
        }
    }
}

@Composable
private fun MonthlyLine(data:List<Long>,selected:Int,open:(Int)->Unit){
    val line=if(MaterialTheme.colorScheme.background.luminance()<.45f)Color(0xFF79BCFF) else Color(0xFF3182DF)
    val paper=MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth()){
        Spacer(Modifier.fillMaxWidth().height(96.dp).padding(vertical=7.dp).drawWithCache {
            val max=data.max().coerceAtLeast(1)
            val points=data.mapIndexed {i,v->Offset(size.width*(i+.5f)/12,size.height*(1-v.toFloat()/max))}
            val dash=PathEffect.dashPathEffect(floatArrayOf(6f,8f))
            val curve=Path().apply {
                moveTo(points.first().x,points.first().y)
                for(i in 1 until points.size)lineTo(points[i].x,points[i].y)
            }
            val fill=Path().apply {
                addPath(curve)
                lineTo(points.last().x,size.height)
                lineTo(points.first().x,size.height)
                close()
            }
            val fade=Brush.verticalGradient(listOf(line.copy(.23f),line.copy(.02f)))
            val stroke=Stroke(2.5.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round)
            onDrawBehind {
                for(i in 0..2){
                    val y=size.height*i/2
                    drawLine(line.copy(.23f),Offset(0f,y),Offset(size.width,y),pathEffect=dash)
                }
                drawPath(fill,fade)
                drawPath(curve,line,style=stroke)
                points.forEachIndexed {i,pt->
                    if(i+1==selected)drawCircle(line.copy(.17f),9.dp.toPx(),pt)
                    drawCircle(if(i+1==selected)paper else line,if(i+1==selected)6.dp.toPx() else 3.dp.toPx(),pt)
                    drawCircle(if(i+1==selected)line else paper,if(i+1==selected)4.dp.toPx() else 1.6.dp.toPx(),pt)
                }
            }
        })
        val desk=LocalDesk.current
        Row {data.forEachIndexed {i,v->
            val month=i+1
            Column(Modifier.weight(1f).clickable(onClickLabel="查看"+month+"月业绩",onClick={open(month)}).semantics {contentDescription=month.toString()+"月 "+desk.qty(v)},horizontalAlignment=Alignment.CenterHorizontally){
                Spacer(Modifier.height(96.dp))
                Text(month.toString(),fontSize=12.sp,color=if(month==selected)line else MaterialTheme.colorScheme.onSurfaceVariant,fontWeight=if(month==selected)FontWeight.Bold else FontWeight.Normal)
            }
        }}
    }
}
