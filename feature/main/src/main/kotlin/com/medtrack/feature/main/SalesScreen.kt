package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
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

internal typealias SalesSubmit = (suspend ()->Unit)->Unit
internal fun Product.label()=listOf(name,spec,unit).filter { it.isNotBlank() }.joinToString(" · ")

@Composable
internal fun SalesScreen(repo:SalesRepository,contacts:ContactRepository,path:String,id:String?,go:(String)->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val submit:SalesSubmit={ action->
        if(!busy) {
            busy=true
            scope.launch(Dispatchers.Main.immediate) {
                try { action() }
                catch(e:CancellationException) { throw e }
                catch(_:DateTimeException) { error="请检查日期或月份格式" }
                catch(e:IllegalArgumentException) { error=e.message?:"请检查输入" }
                catch(_:android.database.sqlite.SQLiteConstraintException) { error="名称或产品规格重复，请检查" }
                catch(_:Exception) { error="操作失败，请检查数值和本地存储" }
                finally { busy=false }
            }
        }
    }
    if(error!="") AlertDialog({error=""},text={ Text(error) },confirmButton={TextButton({error=""}) { Text("知道了") }})
    val products by repo.products.collectAsState(emptyList())
    val options by repo.options.collectAsState(emptyList())
    val loaded by repo.config.collectAsState(null)
    val cfg=loaded?:return
    val p=products.find { it.id==id }
    when(path) {
        "products" -> {
            var search by rememberSaveable { mutableStateOf("") }
            Page("产品管理",back) {
                item { Input("搜索名称、规格或单位",search) {search=it} }
                item { Button({go("product")}) {Text("新增产品")} }
                items(products.filter { it.label().contains(search.trim(),true) },key={it.id}) { row->
                    Card({go("productDetail/"+row.id)},Modifier.fillMaxWidth()) {
                        Text(row.label()+if(row.active) "" else " · 已停用",Modifier.padding(18.dp))
                    }
                }
            }
        }
        "productDetail/{id}" -> if(p!=null) {
            var remove by remember { mutableStateOf(false) }
            Page("产品详情",back) {
                item { InfoCard(p.label(),listOf("成本价 ¥"+(p.cost?.let { amount(it,2) }?:"—"),
                    "销售价 ¥"+(p.price?.let { amount(it,2) }?:"—"),"参考库存 "+(p.stock?.let { amount(it) }?:"—"),
                    "创建于 "+Instant.ofEpochMilli(p.created).atZone(ZoneId.systemDefault()).toLocalDate(),p.note).joinToString("\n")) }
                item { ProductPricing(repo,p,submit) }
                item { Button({go("productSales/"+p.id)}) { Text("历史销量、趋势与医院分布") } }
                item { Row {
                    TextButton({go("productEdit/"+p.id)}) { Text("编辑") }
                    TextButton({submit {repo.product(p.copy(active=!p.active))}}) { Text(if(p.active) "停用" else "启用") }
                    TextButton({remove=true}) { Text("删除") }
                } }
            }
            if(remove) AlertDialog({remove=false},title={Text("删除 "+p.name+"？")},text={Text("有销量历史的产品只能停用。")},
                confirmButton={TextButton({remove=false;submit {repo.delete(p);back()}}) {Text("删除")}},
                dismissButton={TextButton({remove=false}) {Text("取消")}})
        }
        "product","productEdit/{id}" -> {
            val base=if(id==null) remember { Product() } else p?:return
            var name by rememberSaveable { mutableStateOf(base.name) }
            var spec by rememberSaveable { mutableStateOf(base.spec) }
            var unit by rememberSaveable { mutableStateOf(base.unit) }
            var cost by rememberSaveable { mutableStateOf(base.cost?.let {amount(it,2)}.orEmpty()) }
            var price by rememberSaveable { mutableStateOf(base.price?.let {amount(it,2)}.orEmpty()) }
            var stock by rememberSaveable { mutableStateOf(base.stock?.let {amount(it)}.orEmpty()) }
            var note by rememberSaveable { mutableStateOf(base.note) }
            fun optional(v:String,n:Int)=v.takeIf { it.isNotBlank() }?.let { parseAmount(it,n) }
            Page(if(id==null) "新增产品" else "编辑产品",back) {
                item { Input("产品名称",name) {name=it} }
                item { Input("规格",spec) {spec=it} }
                item { Choice("单位",unit,options.filter { !it.channel && it.active }.map {it.name to it.name}) {unit=it}
                    TextButton({go("business")}) {Text("管理单位")} }
                item { Input("成本价（元，选填）",cost) {cost=it} }
                item { Input("销售价（元，选填）",price) {price=it} }
                item { Input("参考库存（手工维护）",stock) {stock=it} }
                item { Input("产品备注",note) {note=it} }
                item { Button({submit {
                    repo.product(base.copy(name=name,spec=spec,unit=unit,cost=optional(cost,2),price=optional(price,2),
                        stock=optional(stock,3),note=note));back()
                }}) { Text("保存产品") } }
            }
        }
        "statistics" -> Page("统计设置",back) {
            item { Choice("年度起始月",cfg.yearStart.toString()+" 月",(1..12).map { "$it" to "$it 月" }) {submit {repo.configure(cfg.copy(yearStart=it.toInt()))}} }
            item { InfoCard("月均销量","统计年度起始月至本月，包含零销量月份和未结束的本月。各单位独立计算。") }
        }
        "business" -> {
            var editing by remember { mutableStateOf<SalesOption?>(null) }
            Page("业务设置",back) {
                item { Toggle("启用销售渠道",cfg.channels) {submit {repo.configure(cfg.copy(channels=it))}}
                    Text("关闭后新记录使用未分类，历史渠道保留。") }
                for(channel in listOf(true,false)) {
                    val label=if(channel) "渠道" else "单位"
                    item { Button({editing=SalesOption(name="",channel=channel)}) {Text("新增"+label)} }
                    items(options.filter {it.channel==channel},key={it.id}) { o->
                        Row { Box(Modifier.weight(1f)) { Toggle(o.name,o.active) {submit {repo.option(o.copy(active=it))}} }
                            if(channel) TextButton({editing=o}) {Text("修改")} }
                    }
                }
            }
            editing?.let { o->
                AlertDialog({editing=null},text={Input("名称",o.name) {editing=o.copy(name=it)}},
                    confirmButton={TextButton({submit {repo.option(o);editing=null}}) {Text("保存")}},
                    dismissButton={TextButton({editing=null}) {Text("取消")}})
            }
        }
        "sales","sales/{id}" -> SaleForm(repo,contacts,products.filter {it.active},options.filter {it.channel && it.active},cfg,id,submit,go,back)
        else -> Report(repo,contacts,options,products,cfg,path,id,submit,back)
    }
}

@Composable
private fun SaleForm(repo:SalesRepository,contacts:ContactRepository,products:List<Product>,channels:List<SalesOption>,
    cfg:SalesConfig,id:String?,submit:SalesSubmit,go:(String)->Unit,back:()->Unit) {
    val people by contacts.people.collectAsState(emptyList())
    val directory by contacts.directory.collectAsState(emptyList())
    val customers=people.filterNot {it.archived}.map { c->c.id to (c.name+" · "+directory.find {it.id==c.hospital}?.name.orEmpty()) }
    var customer by rememberSaveable { mutableStateOf(id.orEmpty()) }
    var product by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableStateOf("") }
    var monthly by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var qty by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val history by remember(customer) {contacts.history(customer)}.collectAsState(emptyList())
    val matches=runCatching { matchingHistory(history,YearMonth.parse(date.take(7)),if(monthly) null else LocalDate.parse(date)) }.getOrDefault(emptyList())
    val split=remember(customer,date,monthly) { mutableStateMapOf<String,String>() }
    val p=products.find {it.id==product}
    var review by remember { mutableStateOf<Pair<SaleInput,ReviewSale>?>(null) }
    fun save(input:SaleInput,decision:Boolean?=null) {
        val signature=review?.second?.signature
        review=null
        submit {
            try { repo.record(input,signature,decision);back() }
            catch(e:ReviewSale) {review=input to e}
        }
    }
    var selecting by rememberSaveable {mutableStateOf(false)}
    var selectingMonth by rememberSaveable {mutableStateOf(false)}
    var dayOfMonth by rememberSaveable {mutableIntStateOf(LocalDate.now().dayOfMonth)}
    val context=LocalContext.current
    if(selecting){
        BackHandler {selecting=false}
        CustomerDirectory(people,directory,true,{selecting=false}){customer=it;selecting=false}
        return
    }
    if(selectingMonth){
        var year by rememberSaveable {mutableIntStateOf(YearMonth.parse(date).year)}
        AlertDialog({selectingMonth=false},title={Text("选择月份")},text={Column{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                TextButton({year--},enabled=year>1900){Text("上一年")}
                Text(year.toString()+" 年")
                TextButton({year++},enabled=year<9999){Text("下一年")}
            }
            repeat(4){i->Row {repeat(3){j->
                val m=i*3+j+1
                TextButton({date=YearMonth.of(year,m).toString();selectingMonth=false},Modifier.weight(1f)){Text(m.toString()+" 月")}
            }}}
        }},confirmButton={TextButton({selectingMonth=false}){Text("取消")}})
    }
    Page("销量录入",back) {
        item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            ActionTile("每日销量",Icons.Outlined.Today,!monthly){
                if(monthly){val m=YearMonth.parse(date);date=m.atDay(minOf(dayOfMonth,m.lengthOfMonth())).toString();monthly=false}
            }
            ActionTile("月销量",Icons.Outlined.CalendarMonth,monthly){
                if(!monthly){dayOfMonth=LocalDate.parse(date).dayOfMonth;date=date.take(7);monthly=true}
            }
        } }
        item { Card(Modifier.fillMaxWidth()){
            Selector(if(monthly)"月份" else "日期",date,Icons.Outlined.Event){
                if(monthly)selectingMonth=true else {
                    val d=LocalDate.parse(date)
                    android.app.DatePickerDialog(context,{_,y,m,day->date=LocalDate.of(y,m+1,day).toString()},d.year,d.monthValue-1,d.dayOfMonth).show()
                }
            }
            HorizontalDivider(Modifier.padding(horizontal=14.dp))
            Selector("客户",customers.find {it.first==customer}?.second.orEmpty(),Icons.Outlined.Person){
                selecting=true
            }
            if(customers.isEmpty()) TextButton({go("customer")}){Text("请先新增客户")}
            HorizontalDivider(Modifier.padding(horizontal=14.dp))
            PickOption("产品",p?.label().orEmpty(),Icons.Outlined.Inventory2,products.map {it.id to it.label()}){product=it}
            if(products.isEmpty())TextButton({go("product")}){Text("请先新增产品")}
            if(cfg.channels){
                HorizontalDivider(Modifier.padding(horizontal=14.dp))
                PickOption("销售渠道",channels.find {it.id==channel}?.name.orEmpty(),Icons.Outlined.Storefront,channels.map {it.id to it.name}){channel=it}
                if(channels.isEmpty())TextButton({go("business")}){Text("启用渠道")}
            }
        }}
        item { Input("销量 "+p?.unit.orEmpty(),qty) {qty=it} }
        if(matches.size==1) item { Text("归属 · "+matches.first().snapshot) }
        if(matches.size>1) {
            item { Text("本期归属发生变化，请分配销量，未发生填 0。") }
            items(matches) { a->Input(a.snapshot+" · "+Instant.ofEpochMilli(a.since).atZone(ZoneId.systemDefault()).toLocalDate(),split[a.id].orEmpty()) {split[a.id]=it} }
        }
        item { Input("销量备注",note) {note=it} }
        item { Button({
            val input=runCatching { SaleInput(customer,product,channel,date,monthly,parseAmount(qty),note,
                split=matches.filter {matches.size>1}.associate {it.id to parseAmount(split[it.id].orEmpty())}) }
            input.fold({save(it)},{submit {throw it}})
        },Modifier.fillMaxWidth().heightIn(min=52.dp),shape=paperShape) {Text("保存销量")} }
    }
    review?.let { (input,r)->
        AlertDialog({review=null},title={Text(if(r.conflict) "请选择统计来源" else "确认重复记录")},
            text={Text(r.summary)},confirmButton={Column {
                if(r.conflict) {
                    Button({save(input,false)}) {Text("按每日合计")}
                    Button({save(input,true)}) {Text("按月总量")}
                } else Button({save(input)}) {Text("确认保存")}
            }},dismissButton={TextButton({review=null}) {Text("取消")}})
    }
}
