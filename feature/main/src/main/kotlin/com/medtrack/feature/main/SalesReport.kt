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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import java.time.temporal.ChronoUnit

@Composable
internal fun Trend(rows:List<Sale>,first:YearMonth,last:YearMonth,chartHeight:Int=112,onUnit:(String)->Unit={}) {
    val start=maxOf(first,last.minusMonths(11))
    val months=(0L..ChronoUnit.MONTHS.between(start,last)).map {start.plusMonths(it).toString()}
    val data=rows.filter {it.month in months}
    val units=data.map {it.unit}.distinct()
    var chosen by rememberSaveable { mutableStateOf("") }
    val unit=units.find {it==chosen}?:units.firstOrNull()
    var bars by rememberSaveable { mutableStateOf(false) }
    SideEffect {onUnit(unit.orEmpty())}
    if(unit==null) { InfoCard("月度趋势","所选月份暂无销量");return }
    val points=months.map { m->data.filter {it.month==m && it.unit==unit} }
    val values=points.map { list->list.sumOf {it.quantity.toDouble()} }
    val max=values.maxOrNull()?.coerceAtLeast(1.0)?:1.0
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("月度趋势 · ${months.size} 个月 · $unit",style=MaterialTheme.typography.titleMedium)
        if(units.size>1) Choice("图表单位",unit,units.map {it to it}) {chosen=it}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(!bars,{bars=false},{Text("折线")})
            FilterChip(bars,{bars=true},{Text("柱状")})
        }
        val color=MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxWidth().height(chartHeight.dp)) {
            val w=size.width/months.size
            drawLine(color.copy(alpha=.3f),Offset(0f,size.height),Offset(size.width,size.height),2f)
            var prev:Offset?=null
            values.forEachIndexed { i,v->
                val h=(v/max).toFloat()*(size.height-14f)
                val point=Offset((i+.5f)*w,size.height-h)
                if(points[i].isEmpty()) prev=null
                else {
                    if(bars) drawRect(color,Offset(point.x-w*.28f,point.y),Size(w*.56f,h))
                    else {
                        prev?.let { drawLine(color,it,point,4f) }
                        drawCircle(color,6f,point)
                    }
                    prev=point
                }
            }
        }
        months.indices.chunked(3).forEach { group-> Row(Modifier.fillMaxWidth()) {
            group.forEach { i-> Text(months[i]+"\n"+points[i].totals(),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall) }
        } }
    } }
}

@Composable
internal fun Report(repo:SalesRepository,contacts:ContactRepository,options:List<SalesOption>,products:List<Product>,
    cfg:SalesConfig,path:String,id:String?,submit:SalesSubmit,back:()->Unit) {
    val lines by repo.lines.collectAsState(emptyList())
    val people by contacts.people.collectAsState(emptyList())
    val customers=people.associate {it.id to it.name}
    val names=products.associate {it.id to it.label()}
    val channels=options.associate {it.id to it.name}
    val all=lines.filter { when(path) {
        "customerSales/{id}" -> it.sale.customer==id
        "productSales/{id}" -> it.sale.product==id
        else -> true
    } }
    val periods=listOf("日","月","季度","年度","自定义","全部")
    val groups=listOf("产品","医院","科室","客户","渠道")
    var period by rememberSaveable { mutableStateOf(if(id==null) "月" else "全部") }
    var group by rememberSaveable { mutableStateOf(if(path.startsWith("product")) "医院" else "产品") }
    var filter by rememberSaveable { mutableStateOf("") }
    var anchor by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var until by rememberSaveable { mutableStateOf(anchor) }
    val range=runCatching {
        val d=LocalDate.parse(anchor)
        val m=YearMonth.from(d)
        val y=financialStart(m,cfg.yearStart)
        val q=quarterStart(m,cfg.yearStart)
        when(period) {
            "日" -> d..d
            "月" -> m.atDay(1)..m.atEndOfMonth()
            "季度" -> q.atDay(1)..q.plusMonths(2).atEndOfMonth()
            "年度" -> y.atDay(1)..y.plusMonths(11).atEndOfMonth()
            else -> d..LocalDate.parse(until)
        }
    }.getOrNull()?.takeUnless {it.isEmpty()}
    fun key(s:Sale)=when(group) {
        "产品" -> s.product
        "医院" -> s.hospital
        "科室" -> s.department?:("none-"+s.hospital)
        "客户" -> s.customer
        else -> s.channel
    }
    fun label(s:Sale)=when(group) {
        "产品" -> names[s.product]?:s.description
        "医院" -> s.hospitalName
        "科室" -> s.hospitalName+" · "+s.departmentName.ifBlank {"未填科室"}
        "客户" -> customers[s.customer].orEmpty()+" · "+s.hospitalName
        else -> channels[s.channel]?:"未分类"
    }
    val choices=all.map {key(it.sale) to label(it.sale)}.distinctBy {it.first}
    val filtered=all.filter {filter=="" || key(it.sale)==filter}
    val selected=filtered.filter {period=="全部" || range!=null && it.sale.inside(range.start,range.endInclusive)}
    val partial=filtered.filter { l->period!="全部" && range!=null && l.counted && l.sale.day==null &&
        l.sale.month in range.start.toString().take(7)..range.endInclusive.toString().take(7) && !l.sale.inside(range.start,range.endInclusive) }
    val counted=selected.filter {it.counted}.map {it.sale}
    var pending by remember { mutableStateOf<SalesLine?>(null) }
    var cancel by remember { mutableStateOf(false) }
    Page("销量统计与明细",back) {
        if(id!=null) item { Text(names[id]?:customers[id].orEmpty(),style=MaterialTheme.typography.titleLarge) }
        item { Choice("周期",period,periods.map {it to it}) {period=it} }
        if(period!="全部") {
            item { Input(if(period=="自定义") "开始日期 YYYY-MM-DD" else "周期内任一天 YYYY-MM-DD",anchor) {anchor=it} }
            if(period=="自定义") item { Input("结束日期 YYYY-MM-DD",until) {until=it} }
            if(range==null) { item { Text("请检查日期格式和先后顺序") };return@Page }
            item {Text("${range.start} 至 ${range.endInclusive}")}
        }
        item { Choice("统计维度",group,groups.map {it to it}) {group=it;filter=""} }
        item { Choice("筛选",choices.find {it.first==filter}?.second?:"全部",listOf("" to "全部")+choices) {filter=it} }
        item { InfoCard("计入销量",counted.totals()) }
        if(partial.isNotEmpty()) item { InfoCard("整月数据未分摊，不计入本区间",partial.map {it.sale}.totals()+"\n请选择完整月份查看来源。") }
        if(counted.isNotEmpty()) {
            item { Trend(counted,YearMonth.parse(counted.minOf {it.month}),YearMonth.parse(counted.maxOf {it.month})) }
            counted.groupBy {it.unit}.forEach { (unit,list)->
                item { Text(group+"排行 · "+unit,style=MaterialTheme.typography.titleMedium) }
                val ranks=list.groupBy {key(it)}.values.sortedByDescending { rows->rows.sumOf {it.quantity.toBigDecimal()} }
                items(ranks.size) { i->val rows=ranks[i]
                    TextButton({filter=key(rows.first())}) {Text("${i+1}   "+label(rows.first())+"   "+rows.totals())} }
            }
        }
        item { Text(if(selected.isEmpty()) "暂无明细" else "原始记录 · 含未计入项",style=MaterialTheme.typography.titleMedium) }
        items(selected,key={it.sale.id}) { l->
            val s=l.sale
            val status=when {s.voided->"已作废";l.counted->"已计入";else->"未计入"}
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text((s.day?:s.month+" 月总量")+" · "+status)
                Text(s.description+"  "+amount(s.quantity)+" "+s.unit,style=MaterialTheme.typography.titleMedium)
                Text(customers[s.customer].orEmpty()+" · "+s.hospitalName+" "+s.departmentName+" · "+(channels[s.channel]?:"未分类"))
                if(s.note.isNotBlank()) Text(s.note)
                if(!s.voided) Row {
                    if(!l.counted) TextButton({cancel=false;pending=l}) {Text("改用该来源")}
                    TextButton({cancel=true;pending=l}) {Text("作废整笔")}
                }
            } }
        }
    }
    pending?.let { l->
        val s=l.sale
        val bucket=lines.filter {it.sale.bucket==s.bucket && !it.sale.voided}
        val old=bucket.filter {it.counted}.map {it.sale}
        val next=bucket.map {it.sale}.filter {(it.day==null)==(s.day==null)}
        val delta=next.sumOf {it.quantity.toBigDecimal()}-old.sumOf {it.quantity.toBigDecimal()}
        val info=if(cancel) "将同时作废本笔的全部医院分配，保留原始记录。合计 "+next.filter {it.batch==s.batch}.totals()
            else s.month+" · 同客户、产品与渠道整月切换\n"+old.totals()+" → "+next.totals()+"\n变化 "+delta.movePointLeft(3).stripTrailingZeros().toPlainString()+" "+s.unit
        AlertDialog({pending=null},title={Text(if(cancel) "确认作废？" else "切换统计来源？")},text={Text(info)},
            confirmButton={TextButton({pending=null;submit {if(cancel) repo.void(s) else repo.switchSource(s.bucket,s.day==null)}}) {Text("确认")}},
            dismissButton={TextButton({pending=null}) {Text("取消")}})
    }
}
