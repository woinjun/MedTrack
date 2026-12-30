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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import kotlinx.coroutines.*

@Composable
private fun Methods(repo:SalesRepository,selected:String,close:()->Unit,pick:(String)->Unit){
    var names by remember {mutableStateOf(emptyList<String>())}
    var query by remember {mutableStateOf("")}
    var adding by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var error by remember {mutableStateOf("")}
    LaunchedEffect(Unit){names=repo.methods()}
    Sheet(if(adding)"新增结算方式" else "选择结算方式",close){
        Input(if(adding)"方式名称" else "搜索结算方式",query){query=it}
        if(adding){
            Button({scope.launch(Dispatchers.Main.immediate) {
                try {repo.addMethod(query.trim());pick(query.trim())}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="名称已存在或保存失败"}
            }},Modifier.fillMaxWidth(),enabled=query.trim().length in 1..16 && query.trim() !in names){Text("添加并选用")}
            TextButton({adding=false}){Text("返回选择")}
        } else {
            TextButton({adding=true}){Text("＋ 新增结算方式")}
            LazyColumn(Modifier.heightIn(max=340.dp)){
                items(names.filter {it.contains(query.trim(),true)}){name->
                    Row(Modifier.fillMaxWidth().clickable {pick(name)}.padding(14.dp)){
                        Text(name,Modifier.weight(1f))
                        if(name==selected)Icon(Icons.Outlined.Check,"已选",tint=MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
    Failure(error){error=""}
}

@Composable
internal fun Booking(route:String,id:String,repo:SalesRepository,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val sale=route=="sales"
    val move=route=="move"
    val title=if(sale)(if(d.mode.purchases)"纯销录入" else "销量录入") else if(move)"余额转账" else "结算录入"
    if(p==null || !p.active){
        Page(title,back){item {if(p==null)EmptyProducts(go) else InfoCard("该产品已停用","请在看板切换至启用的产品。")}}
        return
    }
    var customer by rememberSaveable {mutableStateOf(id)}
    var recipient by rememberSaveable {mutableStateOf("")}
    var pick by remember {mutableStateOf(false)}
    var outlet by rememberSaveable {mutableStateOf<String?>(null)}
    var monthly by rememberSaveable {mutableStateOf(false)}
    var start by rememberSaveable {mutableStateOf(LocalDate.now().toString())}
    var end by rememberSaveable {mutableStateOf(start)}
    var month by rememberSaveable {mutableStateOf(start.take(7))}
    var calendar by remember {mutableStateOf(false)}
    var value by rememberSaveable {mutableStateOf("")}
    var note by rememberSaveable {mutableStateOf("")}
    var method by rememberSaveable {mutableStateOf("会议")}
    var methods by remember {mutableStateOf(false)}
    val split=remember(start,end){mutableStateMapOf<String,String>()}
    val batch=rememberSaveable {newId()}
    var error by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf(false)}
    var review by remember {mutableStateOf<ReviewSale?>(null)}
    val accepted=remember {mutableSetOf<String>()}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val left=d.left(customer)
    val q=runCatching {parseAmount(value,if(sale)3 else 2)}.getOrNull()?:0L
    val first=YearMonth.parse(if(monthly)month else start.take(7))
    val last=if(monthly)first else YearMonth.parse(end.take(7))
    val months=generateSequence(first){it.plusMonths(1)}.takeWhile {it<=last}.take(121).toList()
    val splitChannels=d.mode.channels && months.all {d.modes.mode(it.toString()).channels}
    val store=outlet?.takeIf {splitChannels && it.isNotEmpty()}
    val parts=if(!sale)emptyList() else months.map {m->
        val from=maxOf(start,m.atDay(1).toString())
        val until=minOf(end,m.atEndOfMonth().toString())
        val count=if(months.size==1)q else runCatching {parseAmount(split[m.toString()].orEmpty())}.getOrNull()?:-1L
        SaleInput(customer,p.id,"_",if(monthly)month else from,monthly,count,note,batch+"-"+m,
            through=if(monthly || from==until)null else until,requirePrice=true,outlet=if(splitChannels && outlet!=null)d.names[store].orEmpty() else null,pharmacyId=store)
    }
    fun price(part:SaleInput):Long? {
        val a=if(part.monthly)first.atDay(1).toString() else part.date
        val b=if(part.monthly)first.atEndOfMonth().toString() else part.through?:a
        return d.rates.singleOrNull {it.product==p.id && it.start<=a && it.end>=b}?.cents
    }
    fun submit(){
        if(busy)return
        busy=true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                require(customer in d.doctors) {"请选择客户"}
                require(q>0) {"请输入有效的正数"}
                if(sale){
                    require(monthly || (start<=end && months.size<=120)) {"请检查日期，单次最多 120 个月"}
                    require(!d.mode.channels || months.map {d.modes.mode(it.toString()).channels}.distinct().size<=1) {"跨渠道设置变更月份，请分段录入"}
                    require(parts.all {it.quantity>=0} && parts.sumOf {it.quantity.toBigDecimal()}==q.toBigDecimal()) {"各月分配之和必须等于总销量"}
                    repo.recordRange(parts.filter {it.quantity>0},accepted)
                }else repo.post(BookEntry(batch,p.id,customer,q,start,if(move)"" else method,note,if(move)recipient else null))
                android.widget.Toast.makeText(ctx,if(sale)"销量已保存" else if(move)"余额已转账" else "结算已保存",android.widget.Toast.LENGTH_SHORT).show()
                back()
            } catch(e:ReviewSale){review=e}
            catch(e:IllegalArgumentException){error=e.message?:"请检查内容"}
            catch(e:CancellationException){throw e}
            catch(_:Exception){error="未保存，请检查录入内容及设备存储"}
            finally {busy=false}
        }
    }
    if(pick){
        BackHandler {pick=false}
        CustomerDirectory(d.people.filter {!move || it.id!=customer},d.directory,true,{pick=false}){
            if(move)recipient=it else {customer=it;if(outlet!=null)outlet=""}
            pick=false
        }
        return
    }
    Page(title,{if(!busy)back()}){
        if(sale)item {Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            ActionTile("区间销量",Icons.Outlined.DateRange,!monthly){monthly=false}
            ActionTile("月销量",Icons.Outlined.CalendarMonth,monthly){monthly=true}
        }}
        item {Paper {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                BadgeIcon(p.symbol);Text(p.full,fontWeight=FontWeight.Bold)
            }
            HorizontalDivider()
            if(move)Text("转出  "+d.name(customer)+" · "+d.info(customer))
            val who=if(move)recipient else customer
            Selector(if(move)"接收医生" else "客户",if(who=="")"" else d.name(who)+" · "+d.info(who),Icons.Outlined.Person){pick=true}
            if(d.people.none {!it.archived})TextButton({go("customer")}){Text("新增客户")}
            if(monthly)Selector("销量月份",first.cn(),Icons.Outlined.DateRange){calendar=true}
            else {
                DateButton(if(sale)"开始日期" else if(move)"转账日期" else "结算日期",start){start=it;if(end<it)end=it}
                if(sale)DateButton("结束日期",end){end=it}
            }
        }}
        if(sale){
            item {Paper {
                if(splitChannels)Channel(outlet,go){outlet=it}
                Input("销量 "+p.unit,value){value=it}
                if(months.size>1)Caption("按月分配本次销量，分别按当月价格结算。")
                if(months.size>120 || !monthly && end<start)Caption("请检查日期范围")
            }}
            if(months.size in 2..120)items(months){m->Input(m.cn()+"销量",split[m.toString()].orEmpty()){split[m.toString()]=it}}
            item {Paper {
                val valid=parts.filter {it.quantity!=0L}
                if(parts.any {price(it)==null && (it.quantity!=0L || parts.size==1)})
                    MenuRow("请补充该时段结算价",Icons.Outlined.Event){go("productEdit/"+p.id)}
                else {
                    if(parts.size==1)Caption("结算价  "+displayMoney(price(parts.first())?:0)+" / "+p.unit)
                    val total=valid.sumOf {BigDecimal.valueOf(it.quantity.coerceAtLeast(0),3).multiply((price(it)?:0).toBigDecimal()).setScale(0,RoundingMode.HALF_UP)}
                    Strip("本笔应结算"){Text("¥ "+total.movePointLeft(2).toPlainString(),color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)}
                }
            }}
        } else item {Paper {
            Strip(if(move)"可转余额" else "未结算"){
                Text(balanceText(left),fontWeight=FontWeight.Bold)
                if(left>0)TextButton({value=amount(left,2)}){Text(if(move)"全部转出" else "全部结算")}
            }
            Input(if(move)"转账金额（元）" else "结算金额（元）",value){value=it}
            if(customer!="")Caption("操作后余额  "+balanceText(left-q))
            if(!move)Selector("结算方式",method,Icons.Outlined.AccountBalanceWallet){methods=true}
            else if(recipient!="")Caption(d.name(recipient)+" 接收后  "+balanceText(d.left(recipient)+q))
        }}
        item {Input("备注",note){note=it}}
        item {Button({
            accepted.clear()
            if(move)confirm=true else submit()
        },Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!busy && (!move || recipient!="" && q in 1..left)){
            Text(if(sale)"保存销量" else if(move)"确认转账" else "保存结算")
        }}
    }
    if(calendar)Months(month,close={calendar=false}){month=it;calendar=false}
    if(methods)Methods(repo,method,{methods=false}){method=it;methods=false}
    if(confirm || review!=null)AlertDialog({confirm=false;review=null},title={Text(if(move)"确认转账" else "核对销量")},
        text={Text(review?.summary?:p.full+"\n"+d.name(customer)+" → "+d.name(recipient)+"\n"+displayMoney(q))},
        confirmButton={TextButton({review?.let {accepted.add(it.signature)};confirm=false;review=null;submit()}){Text("确认")}},
        dismissButton={TextButton({confirm=false;review=null}){Text("取消")}})
    Failure(error){error=""}
}
