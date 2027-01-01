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
                items(names.filter {it.matchesSearch(query)}){name->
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
internal fun Booking(route:String,id:String,repo:SalesRepository,go:(String)->Unit,back:()->Unit,old:Sale?=null,bill:BookEntry?=null){
    val d=LocalDesk.current
    val p=d.current
    val ctx=androidx.compose.ui.platform.LocalContext.current
    val sale=route=="sales"
    val move=route=="move"
    val title=if(sale)(if(d.mode.purchases)"纯销录入" else "销量录入") else if(move)"余额转账" else "结算录入"
    if(p==null || !p.active){
        Page(title,back){item {if(p==null)EmptyProducts(go) else InfoCard("该产品已停用","请在产品管理中切换至启用的产品。")}}
        return
    }
    val editing=old!=null || bill!=null
    var customer by rememberSaveable {mutableStateOf(old?.customer?:bill?.customer?:id)}
    var recipient by rememberSaveable {mutableStateOf(bill?.recipient.orEmpty())}
    var pick by remember {mutableStateOf(false)}
    var outlet by rememberSaveable {mutableStateOf(old?.pharmacyId)}
    var monthly by rememberSaveable {mutableStateOf(old!=null && old.day==null)}
    var start by rememberSaveable {mutableStateOf(bill?.date?:old?.day?:old?.month?.plus("-01")?:LocalDate.now().toString())}
    var end by rememberSaveable {mutableStateOf(old?.through?:start)}
    var month by rememberSaveable {mutableStateOf(start.take(7))}
    var calendar by remember {mutableStateOf(false)}
    var value by rememberSaveable {mutableStateOf(old?.let {amount(it.quantity)}?:bill?.let {amount(it.cents,2)}?:"")}
    var note by rememberSaveable {mutableStateOf(old?.note?:bill?.note?:"")}
    var method by rememberSaveable {mutableStateOf(bill?.method?:"会议")}
    var methods by remember {mutableStateOf(false)}
    val split=remember(start,end){mutableStateMapOf<String,String>()}
    val batch=rememberSaveable {newId()}
    var error by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf(false)}
    var review by remember {mutableStateOf<ReviewSale?>(null)}
    var allocation by remember {mutableStateOf<AllocateSale?>(null)}
    val allocated=remember {mutableMapOf<String,Map<String,Long>>()}
    val accepted=remember {mutableSetOf<String>()}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val left=d.left(customer)+(bill?.takeIf {it.customer==customer}?.cents?:0)
    val q=runCatching {parseAmount(value,if(sale)3 else 2)}.getOrNull()?:0L
    val first=YearMonth.parse(if(monthly)month else start.take(7))
    val last=if(monthly)first else YearMonth.parse(end.take(7))
    val months=generateSequence(first){it.plusMonths(1)}.takeWhile {it<=last}.take(121).toList()
    val splitChannels=d.mode.channels && months.all {d.modes.mode(it.toString()).channels}
    val store=outlet?.takeIf {it.isNotBlank() && (splitChannels || (old?.customer==customer && old.pharmacyId==it))}
    val parts=if(!sale)emptyList() else months.map {m->
        val from=maxOf(start,m.atDay(1).toString())
        val until=minOf(end,m.atEndOfMonth().toString())
        val count=if(months.size==1)q else runCatching {parseAmount(split[m.toString()].orEmpty())}.getOrNull()?:-1L
        SaleInput(customer,p.id,"_",if(monthly)month else from,monthly,count,note,batch+"-"+m,
            through=if(monthly || from==until)null else until,requirePrice=true,outlet=store?.let {d.names[it]}?:old?.shop?.takeIf {old.pharmacyId==null && customer==old.customer},pharmacyId=store)
    }
    fun price(part:SaleInput):Long? {
        if(old!=null && old.lockedPrice!=null && (old.day?:old.month)==part.date && old.through==part.through)return old.lockedPrice
        val a=if(part.monthly)first.atDay(1).toString() else part.date
        val b=if(part.monthly)first.atEndOfMonth().toString() else part.through?:a
        return d.rates.singleOrNull {it.product==p.id && it.start<=a && it.end>=b}?.cents
    }
    fun submit(append:Boolean=false){
        if(busy)return
        busy=true
        val event=route+if(sale){if(monthly)".monthly" else ".range"}else ""
        Diagnostics.record(ctx,event+" submit parts="+parts.size)
        scope.launch(Dispatchers.Main.immediate) {
            try {
                require(customer in d.doctors) {"请选择客户"}
                require(q>0) {"请输入有效的正数"}
                if(sale){
                    require(monthly || (start<=end && months.size<=120)) {"请检查日期，单次最多 120 个月"}
                    require(!d.mode.channels || months.map {d.modes.mode(it.toString()).channels}.distinct().size<=1) {"跨渠道设置变更月份，请分段录入"}
                    require(parts.all {it.quantity>=0} && parts.sumOf {it.quantity.toBigDecimal()}==q.toBigDecimal()) {"各月分配之和必须等于总销量"}
                    val entries=if(append){
                        val period=YearMonth.parse(month)
                        start=period.atDay(1).toString()
                        end=period.atEndOfMonth().toString()
                        monthly=false
                        listOf(parts.single().copy(monthly=false,date=start,through=end))
                    }else parts
                    val inputs=entries.filter {it.quantity>0}.map {part->
                        part.copy(split=allocated[part.batch].orEmpty())
                    }
                    if(old!=null){
                        require(entries.size==1) {"跨月请按月份分别修改"}
                        repo.changeSale(old,inputs.single(),accepted)
                    }else repo.recordRange(inputs,accepted)
                }else {
                    val input=BookEntry(batch,p.id,customer,q,start,if(move)"" else method,note,if(move)recipient else null)
                    if(bill!=null)repo.changeEntry(bill,input) else repo.post(input)
                }
                Diagnostics.record(ctx,event+" saved")
                android.widget.Toast.makeText(ctx,if(sale)"销量已保存" else if(move)"余额已转账" else "结算已保存",android.widget.Toast.LENGTH_SHORT).show()
                back()
            } catch(e:AllocateSale){
                Diagnostics.record(ctx,event+" allocation_required choices="+e.choices.size,e)
                allocation=e
            }
            catch(e:ReviewSale){Diagnostics.record(ctx,event+" review conflict="+e.conflict);review=e}
            catch(e:IllegalArgumentException){Diagnostics.record(ctx,event+" validation",e);error=e.message?:"请检查内容"}
            catch(e:CancellationException){throw e}
            catch(e:Exception){Diagnostics.record(ctx,event+" failed",e);error="未保存，请检查录入内容及设备存储"}
            finally {busy=false}
        }
    }
    if(pick){
        BackHandler {pick=false}
        CustomerDirectory(d.people.filter {!move || it.id!=customer},d.directory,true,{pick=false},recommend=!move){
            if(move)recipient=it else {customer=it;outlet=null}
            pick=false
        }
        return
    }
    allocation?.let {request->
        AllocationPage(request,p.unit,{allocation=null;Diagnostics.record(ctx,"sales.allocation.cancel")}){result->
            allocated[request.input.batch]=result
            Diagnostics.record(ctx,"sales.allocation.confirm selected="+result.size)
            allocation=null
            submit()
        }
        return
    }
    Page(if(editing)"编辑记录" else title,{if(!busy)back()}){
        item {Paper {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                BadgeIcon(p.symbol);Text(p.full,fontWeight=FontWeight.Bold)
            }
            HorizontalDivider()
            if(move)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){BadgeIcon(DoctorMark);Text("转出  "+d.name(customer))}
            val who=if(move)recipient else customer
            Selector(if(move)"接收医生" else "客户",if(who=="")"" else d.name(who),DoctorMark){pick=true}
            if(d.people.none {!it.archived})TextButton({go("customer")}){Text("新增客户")}
            if(sale){
                if(splitChannels)Channel(store,d.doctors[customer]?.hospital,go){outlet=it}
                Selector("销售日期",periodLabel(if(monthly)month else start+"/"+end),Icons.Outlined.DateRange){calendar=true}
            }else DateButton(if(move)"转账日期" else "结算日期",start){start=it}
        }}
        if(sale){
            item {Paper {
                Input("销量 "+p.unit,value,decimals=3){value=it}
                if(months.size>120 || !monthly && end<start)Caption("请检查日期范围")
            }}
            if(months.size in 2..120)items(months){m->Input(m.cn()+"销量",split[m.toString()].orEmpty(),decimals=3){split[m.toString()]=it}}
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
            Input(if(move)"转账金额（元）" else "结算金额（元）",value,decimals=2){value=it}
            if(customer!="")Caption("操作后余额  "+balanceText(left-q))
            if(!move)Selector("结算方式",method,Icons.Outlined.AccountBalanceWallet){methods=true}
            else if(recipient!="")Caption(d.name(recipient)+" 接收后  "+balanceText(d.left(recipient)+q))
        }}
        item {Input("备注",note){note=it}}
        item {Button({
            allocated.clear()
            accepted.clear()
            if(move)confirm=true else submit()
        },Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=!busy && (!move || recipient!="" && q in 1..left)){
            Text(if(editing)"保存修改" else if(sale)"保存销量" else if(move)"确认转账" else "保存结算")
        }}
    }
    if(calendar)Months(if(monthly)month else start+"/"+end,range=true,close={calendar=false}){period->
        monthly=period.length==7
        if(monthly)month=period else {
            start=period.take(10)
            end=period.takeLast(10)
        }
        calendar=false
    }
    if(methods)Methods(repo,method,{methods=false}){method=it;methods=false}
    val crossing=review?.crossing.orEmpty()
    if(crossing.isNotEmpty()){
        val check=requireNotNull(review)
        Sheet("核对销量",{review=null}){
            Text(check.summary)
            LazyColumn(Modifier.heightIn(max=200.dp)){
                items(crossing){row->
                    val span=row.day.orEmpty()+(row.through?.let {" 至 "+it}?:"")
                    if(d.rows.any {it.id==row.id})Line(span,"查看或修改原记录",d.qty(row.quantity),Icons.Outlined.Edit){
                        review=null;go("record/sale/"+row.id)
                    }else Caption(span+" · "+d.qty(row.quantity)+"（留档）")
                }
            }
            Button({accepted.add(check.signature);review=null;submit()},Modifier.fillMaxWidth()){Text(if(editing)"确认修改并累计" else "确认追加本笔")}
            TextButton({review=null},Modifier.fillMaxWidth()){Text("取消")}
        }
    }else if(confirm || review!=null)AlertDialog({confirm=false;review=null},title={Text(if(move)"确认转账" else "核对销量")},
        text={Text(review?.summary?:p.full+"\n"+d.name(customer)+" → "+d.name(recipient)+"\n"+displayMoney(q))},
        confirmButton={Column(Modifier.fillMaxWidth()){
            if(review?.canAppend==true)OutlinedButton({review?.appendSignature?.let {accepted.add(it)};review=null;submit(append=true)},Modifier.fillMaxWidth()){Text("补录一笔")}
            Button({review?.let {accepted.add(it.signature)};confirm=false;review=null;submit()},Modifier.fillMaxWidth()){
                Text(if(review?.canAppend==true)"按整月总量核对" else "确认")
            }
        }},
        dismissButton={TextButton({confirm=false;review=null}){Text("取消")}})
    Failure(error){error=""}
}

@Composable
private fun AllocationPage(request:AllocateSale,unit:String,cancel:()->Unit,apply:(Map<String,Long>)->Unit){
    val input=request.input
    val values=remember(request){mutableStateMapOf<String,String>()}
    val rows=request.choices.asReversed()
    val parsed=rows.associate {row->
        val raw=values[row.id].orEmpty()
        row.id to if(raw.isBlank())0L else runCatching {parseAmount(raw)}.getOrNull()
    }
    val total=parsed.values.filterNotNull().sumOf {it.toBigDecimal()}
    val left=(input.quantity.toBigDecimal()-total).movePointLeft(3).stripTrailingZeros()
    val valid=parsed.values.none {it==null}
    BackHandler {cancel()}
    Page("分配销量",cancel){
        item {Paper {
            Text(input.date+(input.through?.let {" 至 "+it}.orEmpty())+" · "+amount(input.quantity)+" "+unit)
            Text(when {
                !valid->"请填写非负数，最多 3 位小数"
                left.signum()<0->"已超出 "+left.abs().toPlainString()+" "+unit
                left.signum()>0->"待分配 "+left.toPlainString()+" "+unit
                else->"已全部分配"
            },color=if(!valid || left.signum()<0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }}
        itemsIndexed(rows,key={_,row->row.id}){i,row->
            Paper {
                Text(row.snapshot,fontWeight=FontWeight.SemiBold)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedTextField(values[row.id].orEmpty(),{values[row.id]=it},Modifier.weight(1f),
                        singleLine=true,label={Text(if(row.until==null)"当前归属" else "历史归属 "+(i+1))})
                    TextButton({
                        values.clear()
                        values[row.id]=amount(input.quantity)
                    }){Text("全部计入")}
                }
            }
        }
        item {Button({apply(parsed.mapValues {requireNotNull(it.value)}.filterValues {it>0})},
            Modifier.fillMaxWidth(),enabled=valid && left.signum()==0){Text("确认分配")}}
    }
}
