package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

private fun time(ms:Long)=SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(Date(ms))

@Composable
private fun ChangeCard(change:Revision){
    Paper {
        Strip(change.label+if(change.after==null)" · 已删除" else " · 已修改"){Caption(time(change.changed))}
        Caption("原记录 · "+time(change.created))
        Text(change.before)
        change.after?.let {HorizontalDivider();Caption("修改后");Text(it)}
    }
}

@Composable
internal fun ChangeList(repo:SalesRepository,back:()->Unit){
    val p=LocalDesk.current.current
    val changes by remember(p?.id){repo.changes(p?.id.orEmpty())}.collectAsState(emptyList())
    Page("修改记录",back){
        item {Text(p?.full?:"暂无产品",fontWeight=FontWeight.Bold)}
        if(changes.isEmpty())item {Caption("暂无修改记录")}
        items(changes,key={it.seq}){ChangeCard(it)}
    }
}

@Composable
internal fun RecordPage(repo:SalesRepository,kind:String,id:String,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current?:return
    val s=remember(id,d.rows){d.rows.find {it.id==id && kind=="sale"}}
    val o=remember(id,d.orders){d.orders.find {it.id==id && kind=="order" && it.product==p.id}}
    val b=remember(id,d.bills){d.bills.find {it.id==id && kind=="bill"}}
    val created=s?.created?:o?.created?:b?.created
    val history by remember(id){repo.revisions(id)}.collectAsState(emptyList())
    var editing by rememberSaveable {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    if(created==null){
        Page("记录详情",back){item {Caption("记录已移除或尚未加载")}}
        return
    }
    if(editing){
        val done={editing=false}
        BackHandler {editing=false}
        when {
            o!=null->PurchaseForm(repo,go,done,o)
            s!=null->Booking("sales",s.customer,repo,go,done,s)
            b!=null->Booking(if(b.recipient==null)"payment" else "move",b.customer,repo,go,done,bill=b)
        }
        return
    }
    val label=when {s!=null->"纯销";o!=null->"进货";b?.recipient!=null->"转账";else->"结算"}
    Page(label+"详情",back){
        item {Paper {
            Text(p.full,style=MaterialTheme.typography.titleMedium)
            when {
                s!=null->{
                    Text(d.name(s.customer)+" · "+s.hospitalName)
                    Text((s.day?:s.month)+(s.through?.let {" 至 "+it}?:"")+" · "+(s.shop?.ifBlank {"未指定药店"}?:"医院"))
                    Text(d.qty(s.quantity),style=MaterialTheme.typography.headlineSmall)
                    Text(s.earned(d.rates)?.let {"应结算 "+displayMoney(it)}?:"待定价")
                }
                o!=null->{
                    Text(d.names[o.hospital].orEmpty()+" · "+periodLabel(o.period))
                    Text(d.qty(o.quantity),style=MaterialTheme.typography.headlineSmall)
                    Caption(if(o.counted)"已计入" else "留档")
                }
                b!=null->{
                    Text(d.name(b.customer)+(b.recipient?.let {" → "+d.name(it)}?:""))
                    Text(b.date+" "+b.method)
                    Text(displayMoney(b.cents),style=MaterialTheme.typography.headlineSmall)
                }
            }
            (s?.note?:o?.note?:b?.note)?.takeIf {it.isNotBlank()}?.let {Text(it)}
            HorizontalDivider()
            Strip("录入时间"){Caption(time(created))}
            Strip("修改时间"){Caption(history.firstOrNull()?.let {time(it.changed)}?:"未修改")}
        }}
        if(p.active)item {Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            FilledTonalButton({editing=true},Modifier.weight(1f),enabled=!busy){Text("编辑")}
            OutlinedButton({confirm=true},Modifier.weight(1f),enabled=!busy){Text("删除",color=MaterialTheme.colorScheme.error)}
        }}
        if(history.isNotEmpty())item {Text("修改记录",fontWeight=FontWeight.Bold)}
        items(history,key={it.seq}){ChangeCard(it)}
    }
    if(confirm)AlertDialog({confirm=false},title={Text("删除这笔"+label+"？")},
        text={Text("删除后将重新计算统计和余额，原记录保留在修改记录中。")},
        confirmButton={TextButton({
            confirm=false
            busy=true
            scope.launch {
                try{
                    when {
                        s!=null->repo.changeSale(s,null)
                        o!=null->repo.changeOrder(o,null)
                        b!=null->repo.changeEntry(b,null)
                    }
                    back()
                }catch(e:CancellationException){throw e}
                catch(e:Exception){error=(e as? IllegalArgumentException)?.message?:"删除失败，请重试"}
                finally{busy=false}
            }
        }){Text("确认删除",color=MaterialTheme.colorScheme.error)}},
        dismissButton={TextButton({confirm=false}){Text("取消")}})
    Failure(error){error=""}
}
