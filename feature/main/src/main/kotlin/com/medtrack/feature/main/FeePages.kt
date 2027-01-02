package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.Color
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*

internal val LocalCatalogRepo=staticCompositionLocalOf<SalesRepository?> {null}

@Composable
internal fun ProductPicker(enabled:Boolean=true,compact:Boolean=false,initialMonth:String=YearMonth.now().toString()){
    val d=LocalDesk.current
    val p=d.current?:return
    var open by remember {mutableStateOf(false)}
    if(compact)PlanSelector(p.name,p.symbol){if(enabled)open=true}
    else Line(p.name,p.spec,"",p.symbol){if(enabled)open=true}
    if(!open)return
    val repo=LocalCatalogRepo.current?:return
    var month by rememberSaveable {mutableStateOf(initialMonth)}
    var calendar by remember {mutableStateOf(false)}
    var search by rememberSaveable {mutableStateOf("")}
    val products=remember(d.products,search){d.products.filter {it.active && it.full.matchesSearch(search)}}
    val totals=key(month){remember(repo,month){repo.catalog(month)}.collectAsStateWithLifecycle(null).value}
    if(calendar){
        Months(month,close={calendar=false}){month=it;calendar=false}
        return
    }
    Sheet("切换产品",{open=false}){
        Input("搜索产品",search){search=it}
        Strip(if(d.mode.purchases)"当月纯销" else "当月销量"){
            TextButton({calendar=true},Modifier.testTag("picker_month")){
                Icon(Lucide.DateRange,null);Text("  "+YearMonth.parse(month).cn())
            }
        }
        LazyColumn(Modifier.heightIn(max=380.dp).weight(1f,false)){
            if(products.isEmpty())item {Caption("没有匹配的产品")}
            items(products,key={it.id}) {row->
                val q=totals?.get(row.id)
                val hospital=q?.hospital?:0L
                val shop=q?.shop?:0L
                Row(Modifier.fillMaxWidth().clickable {open=false;d.select(row.id)}
                    .heightIn(min=listRowHeight).padding(vertical=9.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    BadgeIcon(row.symbol)
                    Column(Modifier.weight(1f)){
                        Text(row.name,style=MaterialTheme.typography.titleMedium)
                        if(row.spec.isNotBlank())Caption(row.spec)
                        if(totals!=null)Caption("医院 "+displayQty(hospital)+" · 药店 "+displayQty(shop))
                    }
                    Text(if(totals==null)"…" else displayQty(hospital+shop)+" "+row.unit,
                        Modifier.widthIn(max=112.dp).testTag("picker_volume_"+row.id),
                        fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    if(row.id==p.id)Icon(Lucide.Check,"已选",Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun FundingEditor(r:FundingRule,first:Boolean,price:String,opening:String,unit:String,
    change:(FundingRule)->Unit,setPrice:(String)->Unit,setOpening:(String)->Unit){
    val d=LocalDesk.current
    val mode=d.settings(r.product).mode()
    var calendar by remember {mutableStateOf(false)}
    var picker by remember {mutableStateOf(false)}
    val terminals=remember(d.directory,mode){d.terminals(mode.channels).associate {it.id to it.name}}
    val chosen=r.terminals?.split('|')?.filter {it.isNotBlank()}?.toSet()
    Paper {
        Strip("公司结算"){Caption(if(first)"建立账户" else "本月起生效")}
        if(first){
            Selector("起算月",r.month,Lucide.DateRange){calendar=true}
            Input("期初余额（元）",opening,change=setOpening)
        }
        val accent=MaterialTheme.colorScheme.primary
        Surface(shape=MaterialTheme.shapes.medium,color=accent.copy(alpha=.08f)){
            Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp),
                verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                Text("结算价",Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=accent)
                Text("¥",color=accent)
                TextField(price,{raw->decimalValue(raw.replace('。','.').replace('．','.'),2)?.let(setPrice)},
                    modifier=Modifier.weight(1.7f).testTag("结算价（元 / "+unit+"）"),
                    textStyle=MaterialTheme.typography.titleLarge.copy(textAlign=androidx.compose.ui.text.style.TextAlign.End,fontWeight=FontWeight.Bold),
                    keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal),
                    singleLine=true,placeholder={Text("结算价")},colors=TextFieldDefaults.colors(
                        focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,
                        focusedTextColor=accent,unfocusedTextColor=accent,unfocusedIndicatorColor=accent.copy(.28f)))
                Text(" / "+unit,Modifier.widthIn(max=68.dp),color=accent)
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Text("到账方式",fontWeight=FontWeight.Medium)
            Box(Modifier.weight(1f)){
                Segments(listOf("自动划入","手动到账"),if(r.manual)1 else 0){change(r.copy(manual=it==1))}
            }
        }
        HorizontalDivider()
        Text("结算来源",fontWeight=FontWeight.SemiBold)
        if(mode.purchases){
            SourceRow(false,r.inside){change(r.copy(inside=it))}
            if(mode.channels)SourceRow(true,r.outside){change(r.copy(outside=it))}
        }else Caption("按纯销计算")
        HorizontalDivider()
        Selector("结算终端",chosen?.let {"已选 "+it.size+" 家"}?:"全部",Lucide.Store){picker=true}
        if(chosen!=null)TextButton({change(r.copy(terminals=null))}){Text("恢复全部终端")}
    }
    if(calendar)Months(r.month,close={calendar=false}){change(r.copy(month=it));calendar=false}
    if(picker)SelectObjects("结算终端",terminals,chosen?:terminals.keys,{picker=false}){
        change(r.copy(terminals=it.sorted().joinToString("|")));picker=false
    }
}

@Composable
internal fun FeesPage(repo:SalesRepository,go:(String)->Unit){
    val f=LocalDesk.current.fees
    var index by rememberSaveable(f.product,f.payout,f.company){mutableIntStateOf(0)}
    Column {
        if(f.company && f.payout)Box(Modifier.padding(horizontal=16.dp,vertical=6.dp)){
            Segments(listOf("兑现","结算"),index){index=it}
        }
        when {
            f.payout && (!f.company || index!=1) -> Settlement(go)
            f.company -> CompanyPage(repo,go)
            else -> Caption("费用管理已关闭")
        }
    }
}

@Composable
internal fun CompanyPage(repo:SalesRepository,go:(String)->Unit,back:(()->Unit)?=null){
    val d=LocalDesk.current
    val book=d.book
    val p=d.current
    if(p==null){
        if(back!=null) Page("公司结算",back){item {EmptyProducts(go)}} else EmptyProducts(go)
        return
    }
    var all by remember {mutableStateOf(false)}
    var month by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    var calendar by remember {mutableStateOf(false)}
    var filter by remember {mutableIntStateOf(0)}
    var cancel by remember {mutableStateOf<CompanyCredit?>(null)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    val totals by produceState<Map<String,Long>>(emptyMap(),all,d){
        if(all)value=withContext(Dispatchers.Default){
            d.products.filter {d.accounts.flags(it.id).company}.associate {product->
                val id=product.id
                id to if(id==p.id)book.balance else repo.companyTotal(id,d.accounts,d.pharmacies)
            }
        }
    }
    val rows=remember(book,month){book.lines.filter {it.day.startsWith(month)}}
    val incoming=remember(rows){rows.sumOf {it.cents.coerceAtLeast(0)}}
    val outgoing=remember(rows){rows.sumOf {(-it.cents).coerceAtLeast(0)}}
    val content:LazyListScope.()->Unit={
        item {SummaryCard(SummaryKind.Balance){
            Strip("账户余额"){TextButton({all=true}){Text("全部产品",color=LocalContentColor.current)}}
            BigNumber(if(d.funding==null)"—" else displayMoney(book.balance))
            Caption(p.full)
            HorizontalDivider()
            Row {
                Column(Modifier.weight(1f)){MetricLabel("累计划入");Text(displayMoney(book.income))}
                Column(Modifier.weight(1f)){MetricLabel("累计支出");Text(displayMoney(book.spent))}
            }
        }}
        if(d.funding==null)item {Caption("请在产品管理中编辑产品，设置公司结算。")}
        if(d.funding!=null){
            item {Paper {
                Strip("期初余额"){Text(displayMoney(book.opening))}
                Strip("累计应结算"){Text(displayMoney(book.due))}
                Strip("待到账"){Text(displayMoney(book.due-book.income))}
            }}
            if(d.funding.manual)item {Button({go("credit")},Modifier.fillMaxWidth()){Text("登记到账")}}
            item {Paper {
                Strip("收支明细"){TextButton({calendar=true}){Text(YearMonth.parse(month).cn()+" ▾")}}
                Text("净额  "+displayMoney(incoming-outgoing),style=MaterialTheme.typography.titleLarge)
                Caption("划入 "+displayMoney(incoming)+"   ·   支出 "+displayMoney(outgoing))
                Segments(listOf("全部","划入","支出"),filter){filter=it}
            }}
            val visible=rows.filter {filter==0 || (it.cents>0)==(filter==1)}
            if(visible.isEmpty())item {Caption("本月暂无相应记录")}
            items(visible){line->
                Paper {
                    Strip(line.label){Text(displayMoney(line.cents),fontWeight=FontWeight.Bold,color=if(line.cents>0)Color(0xff109873) else MaterialTheme.colorScheme.error)}
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Caption(line.day)
                        if(line.receipt!=null)TextButton({cancel=line.receipt}){Text("撤销到账")}
                    }
                }
            }
        }
    }
    if(back==null)LazyColumn(contentPadding=mainInsets,verticalArrangement=sectionSpacing,content=content)
    else Page("公司结算",back,content=content)
    if(calendar)Months(month,close={calendar=false}){month=it;calendar=false}
    if(all)Sheet("全部产品余额",{all=false}){
        BigNumber(displayMoney(totals.values.sum()))
        LazyColumn(Modifier.heightIn(max=340.dp)){
            items(d.products.filter {it.id in totals}){item->Strip(item.full){Text(displayMoney(totals.getValue(item.id)))}}
        }
    }
    cancel?.let {row->AlertDialog({cancel=null},title={Text("撤销到账 "+displayMoney(row.cents)+"？")},
        confirmButton={TextButton({cancel=null;scope.launch {
            try {repo.reverse(row)}catch(e:CancellationException){throw e}catch(_:Exception){error="撤销失败"}
        }}){Text("撤销")}},dismissButton={TextButton({cancel=null}){Text("取消")}})}
    Failure(error){error=""}
}

@Composable
internal fun CreditPage(repo:SalesRepository,back:()->Unit){
    val p=LocalDesk.current.current
    if(p==null){Page("结算到账",back){item {Caption("当前产品不可用")}};return}
    var day by rememberSaveable {mutableStateOf(LocalDate.now().toString())}
    var value by rememberSaveable {mutableStateOf("")}
    var note by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val id=rememberSaveable {newId()}
    val scope=rememberCoroutineScope()
    Page("结算到账",back){
        item {Paper {
            Text(p.full,style=MaterialTheme.typography.titleMedium)
            DateButton("到账日期",day){day=it}
            Input("到账金额（元）",value,decimals=2){value=it}
            Input("备注",note){note=it}
        }}
        item {Button({
            if(!busy){
                busy=true
                scope.launch(Dispatchers.Main.immediate){
                    try {repo.receive(CompanyCredit(id,p.id,day,parseAmount(value,2),note));back()}
                    catch(e:CancellationException){throw e}
                    catch(e:IllegalArgumentException){error=e.message.orEmpty()}
                    catch(_:Exception){error="到账未保存，请核对记录"}
                    finally {busy=false}
                }
            }
        },Modifier.fillMaxWidth(),enabled=!busy){Text("确认到账")}}
    }
    Failure(error){error=""}
}
