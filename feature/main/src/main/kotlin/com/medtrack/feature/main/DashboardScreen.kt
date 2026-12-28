package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.time.*

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.net.Uri

internal class DashboardData(val customers:List<Customer>,val products:List<Product>,val rows:List<Sale>,
    val book:Ledger,val current:YearMonth,val start:Int) {
    val names=customers.associate {it.id to it.name}
    val productNames=products.associate {it.id to it.label()}
    val people=customers.filterNot {it.archived}
    val active=products.filter {it.active}
    fun metric(board:Board,t:Tile)=Metric(this,t,board.window(t,current,start))
}

private val accounts=setOf("DUE","SETTLED","PENDING","COST","ADVANCE")
internal class Metric(val data:DashboardData,val tile:Tile,val window:Window) {
    val type=tile.type
    val label=window.label
    val sales=if(type in snapshots || type in accounts || type=="NEW") emptyList() else data.rows.filter {window.includes(it.month)}
    val customers=if(type=="NEW") data.people.filter {
        window.includes(YearMonth.from(Instant.ofEpochMilli(it.created).atZone(ZoneId.systemDefault())).toString())
    } else data.people
    val docs=if(type !in accounts) emptyList() else data.book.docs.filter { v->
        v.valid && if(type=="ADVANCE") v.payment && data.book.left(v)>0
        else !v.payment && window.includes(v.month) && when(type) {
            "PENDING"->data.book.left(v)>0
            "SETTLED"->data.book.used(v)>0
            else->true
        }
    }
    fun contribution(v:Voucher)=when(type) {
        "SETTLED"->data.book.used(v)
        "PENDING","ADVANCE"->data.book.left(v)
        else->v.cents
    }
    val title=when(type) {
        "SALES","YEAR"->if(label=="本年度至今") "年度销量" else label+"销量"
        "NEW"->label+"新增"
        "AVG"->"月均销量"
        "COST"->"月度费用统计"
        else->tileNames.getValue(type)
    }
    val value=when(type) {
        "PEOPLE","NEW"->customers.size.toString()
        "PRODUCTS"->data.active.size.toString()
        "COVER"->sales.distinctBy {it.hospital}.size.toString()
        "AVG"->sales.totals(window.count)
        in accounts->money(docs.map(::contribution).totalCents())
        else->sales.totals()
    }
    val caption=when(type) {
        "SALES","YEAR"->if(sales.isEmpty()) "暂无销量 · 按单位统计" else "按单位统计 · 覆盖 "+sales.distinctBy {it.hospital}.size+" 家医院"
        "AVG"->label+" · 含零销量月"
        "PRODUCTS"->"当前在用"
        "NEW","PEOPLE"->"在册客户"
        "ADVANCE"->"累计可用余额"
        in accounts->label+"费用 · 截至当前"
        else->label
    }
    fun ranks(unit:String)=sales.filter {it.unit==unit}.groupBy {when(type) {
        "HOSPITAL","COVER"->it.hospital
        "PRODUCT"->it.product
        else->it.customer
    }}.values.sortedByDescending {rows->rows.sumOf {it.quantity.toBigDecimal()}}
    fun rankName(s:Sale)=when(type) {
        "HOSPITAL","COVER"->s.hospitalName
        "PRODUCT"->data.productNames[s.product]?:s.description
        else->data.names[s.customer].orEmpty()
    }
}

internal fun LazyListScope.dashboardItems(board:Board,data:DashboardData,go:(String)->Unit) {
    val visible=board.tiles.filter {it.visible}
    var i=0
    fun Tile.small()=sizePreset=="SMALL" && type !in charts
    while(i<visible.size) {
        val a=visible[i++]
        val b=visible.getOrNull(i)?.takeIf {a.small() && it.small()}
        if(b!=null) i++
        item(key="board-"+a.id) {
            @Composable fun draw(t:Tile,modifier:Modifier) {
                val m=remember(data,board,t) {data.metric(board,t)}
                MetricTile(m,modifier) {unit->
                    go("metric/"+t.type+if(unit.isEmpty()) "" else "?unit="+Uri.encode(unit))
                }
            }
            if(b!=null && LocalDensity.current.fontScale<=1.15f) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    draw(a,Modifier.weight(1f).fillMaxHeight())
                    draw(b,Modifier.weight(1f).fillMaxHeight())
                }
            } else Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                draw(a,Modifier.fillMaxWidth())
                if(b!=null) draw(b,Modifier.fillMaxWidth())
            }
        }
    }
    if(data.people.isEmpty()) item { InfoCard("建立第一份客户档案","点右下角＋，选择「新增客户」。") }
    item { OutlinedButton({go("widgets")},Modifier.fillMaxWidth()) {Text(if(visible.isEmpty()) "添加看板组件" else "编辑看板")} }
}

@Composable
private fun MetricTile(m:Metric,modifier:Modifier,open:(String)->Unit) {
    val size=m.tile.sizePreset
    val hero=m.type=="SALES"
    val compact=size=="SMALL"
    val large=size=="LARGE"
    val colors=MaterialTheme.colorScheme
    var selectedUnit by remember {mutableStateOf("")}
    Card(onClick={open(selectedUnit)},modifier=modifier.testTag("tile_"+m.type),
        colors=CardDefaults.cardColors(containerColor=if(hero) colors.primaryContainer else colors.surfaceContainer,
            contentColor=if(hero) colors.onPrimaryContainer else colors.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(if(compact) 13.dp else if(large) 20.dp else 16.dp),
            verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 8.dp)) {
            if(m.type=="TREND") {
                Trend(m.sales,m.window.first,m.window.last,if(large) 150 else if(compact) 72 else 110) {selectedUnit=it}
                Text("查看"+m.label+"销量明细 ›",color=colors.primary)
            } else if(m.type in setOf("CUSTOMER","PRODUCT","HOSPITAL")) {
                Text(m.title+" · "+m.label,style=MaterialTheme.typography.titleMedium)
                Ranking(m,if(large) 8 else if(compact) 2 else 5)
            } else {
                if(m.type in setOf("PEOPLE","NEW","PRODUCTS","COVER")) {
                    Text(m.title+" "+m.value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,
                        fontSize=if(large) 26.sp else if(compact) 16.sp else 21.sp)
                } else {
                    Text(m.title,style=MaterialTheme.typography.labelLarge)
                    Text(m.value,fontSize=if(large) 34.sp else if(compact) 21.sp else 26.sp,fontWeight=FontWeight.Bold)
                }
                if(m.type=="COST") {
                    val monthly=(0 until m.window.count).map {i->
                        val month=m.window.first.plusMonths(i.toLong()).toString()
                        month to m.docs.filter {it.month==month}.map {it.cents}.totalCents()
                    }
                    val max=monthly.maxOf {it.second}.coerceAtLeast(1L)
                    monthly.forEach { (month,n)->
                        Text(month+"    "+money(n),style=MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(progress={n.toFloat()/max},modifier=Modifier.fillMaxWidth().height(if(large) 9.dp else 5.dp))
                    }
                }
                Text(m.caption+"  ›",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Ranking(m:Metric,limit:Int) {
    if(m.sales.isEmpty()) Text("暂无销量")
    for(unit in m.sales.map {it.unit}.distinct()) {
        val ranks=m.ranks(unit)
        val max=ranks.first().sumOf {it.quantity.toDouble()}.coerceAtLeast(1.0)
        ranks.take(limit).forEachIndexed {i,rows->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text((i+1).toString(),color=MaterialTheme.colorScheme.primary)
                Text(m.rankName(rows.first()),Modifier.weight(1f))
                Text(rows.totals())
            }
            LinearProgressIndicator(progress={(rows.sumOf {it.quantity.toDouble()}/max).toFloat()},modifier=Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun MetricDetail(board:Board,tile:Tile,contacts:ContactRepository,sales:SalesRepository,finance:FinanceRepository,
    go:(String)->Unit,back:()->Unit,unit:String?) {
    val people by contacts.people.collectAsState(emptyList())
    val products by sales.products.collectAsState(emptyList())
    val cfg by sales.config.collectAsState(SalesConfig())
    val rows by sales.lines.collectAsState(emptyList())
    val ledger by finance.ledger.collectAsState(Ledger())
    val data=DashboardData(people,products,rows.filter {it.counted && (unit.isNullOrEmpty() || it.sale.unit==unit)}.map {it.sale},ledger,YearMonth.now(),cfg.yearStart)
    val m=data.metric(board,tile)
    Page(m.title+"明细",back) {
        item { InfoCard(m.value,m.caption+if(m.type in snapshots || m.label=="累计") "" else "\n"+m.window.first+" 至 "+m.window.last) }
        when(m.type) {
            "PEOPLE","NEW"->items(m.customers) { c->
                OutlinedButton({go("detail/"+c.id)},Modifier.fillMaxWidth()) {Text(c.name)} }
            "PRODUCTS"->items(data.active) {p->
                OutlinedButton({go("productDetail/"+p.id)},Modifier.fillMaxWidth()) {Text(p.label())} }
            in accounts->items(m.docs) {v->
                Card({go("account/"+v.customer)},Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(data.names[v.customer].orEmpty()+" · "+money(m.contribution(v)))
                        Text(v.month+" · "+v.category+" · "+ledger.status(v)+" #"+v.id.take(5))
                        if(v.description.isNotBlank()) Text(v.description)
                    }
                }
            }
            else->{
                if(m.type in setOf("COVER","HOSPITAL","CUSTOMER","PRODUCT")) item {
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {Ranking(m,Int.MAX_VALUE)}
                }
                if(m.type=="TREND" && !unit.isNullOrEmpty()) item { Text("图表单位 · "+unit) }
                if(m.type=="AVG") item { Text("期间合计 "+m.sales.totals()+"，按 "+m.window.count+" 个月计算。") }
                item {Text("计入销量的原始记录",style=MaterialTheme.typography.titleMedium)}
                items(m.sales) {s->
                    InfoCard((s.day?:s.month+" 月总量")+" · "+amount(s.quantity)+" "+s.unit,
                        data.names[s.customer].orEmpty()+" · "+s.hospitalName+"\n"+s.description+" "+s.note)
                }
            }
        }
    }
}
