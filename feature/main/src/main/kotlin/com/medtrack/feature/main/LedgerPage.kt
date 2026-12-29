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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import java.io.File

@Composable
internal fun LedgerPage(repo:FinanceRepository,book:Ledger,id:String?,names:Map<String,String>,labels:Map<String,String>,
    submit:Post,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    var customer by rememberSaveable {mutableStateOf(id.orEmpty())}
    var hospital by rememberSaveable {mutableStateOf("")}
    var month by rememberSaveable {mutableStateOf("")}
    var kind by rememberSaveable {mutableStateOf("")}
    var category by rememberSaveable {mutableStateOf("")}
    var status by rememberSaveable {mutableStateOf("")}
    var filters by rememberSaveable {mutableStateOf(false)}
    var expanded by rememberSaveable {mutableStateOf("")}
    var allocate by remember {mutableStateOf<Voucher?>(null)}
    var action by remember {mutableStateOf("")}
    var reason by remember {mutableStateOf("")}
    var change by remember {mutableStateOf<Voucher?>(null)}
    var reverse by remember {mutableStateOf<Allocation?>(null)}
    var proof by rememberSaveable {mutableStateOf("")}
    val account=book.docs.filter {customer=="" || it.customer==customer}
    val totals=book.overview(account)
    val rows=account.filter {v->
        (hospital=="" || v.hospital==hospital) && (month=="" || v.month==month) &&
        (kind=="" || v.payment==(kind=="付款")) && (category=="" || v.category==category) &&
        (status=="" || book.status(v)==status)
    }
    val cut=book.overview(rows)
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {uri->
        if(uri!=null) submit {withContext(Dispatchers.IO) {
            checkNotNull(ctx.contentResolver.openOutputStream(uri)).bufferedWriter().use {it.write(book.csv(rows,names,labels))}
        }}
    }
    val saveFile=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {uri->
        if(uri!=null) submit {withContext(Dispatchers.IO) {
            val v=book.byId.getValue(proof)
            val file=File(ctx.filesDir,v.receipt)
            v.verifyProof(file)
            file.inputStream().use {input->checkNotNull(ctx.contentResolver.openOutputStream(uri)).use {input.copyTo(it)}}
        }}
    }
    val all=listOf("" to "全部")
    fun choices(list:List<String>)=all+list.distinct().map {it to it}
    allocate?.let {v->
        androidx.activity.compose.BackHandler {allocate=null}
        val current=book.byId[v.id]?:v
        val others=account.filter {it.customer==v.customer && it.payment!=v.payment && it.valid && book.left(it)>0}
        var selected by remember {mutableStateOf("")}
        val other=others.find {it.id==selected}
        var value by remember {mutableStateOf("")}
        var date by remember {mutableStateOf(LocalDate.now().toString())}
        val request=remember {newId()}
        Page("抵扣费用",{allocate=null}) {
            item {InfoCard(names[v.customer].orEmpty(),book.short(current))}
            item {Choice(if(v.payment) "费用" else "付款",other?.let {book.short(it)}.orEmpty(),others.map {it.id to book.short(it)}) {key->
                selected=key
                value=amount(minOf(book.left(current),book.left(others.first {it.id==key})),2)
            }}
            item {Input("抵扣金额（元）",value) {value=it}}
            item {Input("抵扣日期 YYYY-MM-DD",date) {date=it}}
            item {Text("本次抵扣不会增加现金付款。")}
            item {Button({submit {
                repo.allocate(Allocation(request,if(v.payment) v.id else selected,if(v.payment) selected else v.id,parseAmount(value,2),date))
                allocate=null
            }},enabled=other!=null && current.valid && book.left(current)>0) {Text("确认抵扣")}}
        }
        return
    }
    Page(if(id==null) "全部单据与抵扣" else "客户结算",back) {
        item {
            if(id==null) Choice("客户",names[customer]?:"全部",all+names.toList()) {customer=it}
            else Text(names[id].orEmpty(),style=MaterialTheme.typography.titleLarge)
        }
        item { InfoCard("结算进度 · "+totals.rate,"应结算 "+money(totals.due)+"　已结算 "+money(totals.settled)+
            "\n未结算 "+money(totals.pending)+"　预付款 "+money(totals.advance)+"\n实际付款 "+money(totals.cash)) }
        item {Row {
            TextButton({filters=!filters}) {Text(if(filters) "收起筛选" else "筛选单据")}
            TextButton({month=YearMonth.now().toString()}) {Text("本月")}
            TextButton({hospital="";month="";kind="";category="";status=""}) {Text("重置")}
        }}
        if(filters) {
            item { Choice("单据",kind.ifBlank {"全部"},choices(listOf("费用","付款"))) {kind=it} }
            item { Choice("归属医院",labels[hospital]?:"全部",all+book.docs.map {it.hospital}.distinct().map {it to labels[it].orEmpty()}) {hospital=it} }
            item { Choice("月份",month.ifBlank {"全部"},choices(book.docs.map {it.month}.sortedDescending())) {month=it} }
            item { Choice("类型或方式",category.ifBlank {"全部"},choices(book.docs.map {it.category})) {category=it} }
            item { Choice("状态",status.ifBlank {"全部"},choices(book.docs.map {book.status(it)})) {status=it} }
        }
        item { InfoCard(listOf(month,kind,labels[hospital].orEmpty(),category,status).filter {it!=""}.joinToString(" · ").ifBlank {"全部月份"},
            "按费用月 · 应结 "+money(cut.due)+"，已抵扣 "+money(cut.settled)+"，未结 "+money(cut.pending)+
            "\n按支付月 · 付款 "+money(cut.cash)+"\n抵扣截至当前，余额仅随客户切换。") }
        item { OutlinedButton({export.launch("MedTrack-结算-"+LocalDate.now()+".csv")},enabled=rows.isNotEmpty()) {Text("导出所选单据及关联抵扣 CSV")} }
        if(rows.isEmpty()) item {Text("暂无符合条件的单据")}
        items(rows,key={it.id}) {v->
            Card(Modifier.fillMaxWidth()) {Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text((if(v.payment) "付款 " else "费用 ")+money(v.cents)+" · "+book.status(v),style=MaterialTheme.typography.titleMedium)
                Text(names[v.customer].orEmpty()+" · "+v.category)
                Text(v.date+" · #"+v.id.take(5))
                if(v.valid) Text((if(v.payment) "可用预付款 " else "未结算 ")+money(book.left(v)))
                if(v.valid && book.left(v)>0) {
                    val compatible=account.any {it.customer==v.customer && it.payment!=v.payment && it.valid && book.left(it)>0}
                    if(compatible) Button({allocate=v}) {Text(if(v.payment) "抵扣费用" else "使用预付款")}
                }
                TextButton({expanded=if(expanded==v.id) "" else v.id}) {Text(if(expanded==v.id) "收起" else "查看详情与抵扣")}
                if(expanded==v.id) {
                    Text("归属 "+v.month+" · "+labels[v.hospital].orEmpty()+" "+labels[v.department].orEmpty())
                    Text(listOf(v.description,"依据 "+v.basis,v.note,v.reason).filter {it!=""}.joinToString("\n"))
                    if(v.receipt!="") TextButton({
                        proof=v.id
                        val ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(v.mime)?:"bin"
                        saveFile.launch("凭证-"+v.id.take(8)+"."+ext)
                    }) {Text("另存凭证 · "+v.bytes+" 字节")}
                    book.links.filter {it.expense==v.id || it.payment==v.id}.forEach {a->
                        val other=book.byId[if(v.payment) a.expense else a.payment]
                        HorizontalDivider()
                        Text(a.date+" 抵扣 "+money(a.cents)+" · "+other?.category+" #"+other?.id?.take(5))
                        if(a.cancelled==null) TextButton({action="撤销抵扣";reverse=a}) {Text("撤销抵扣")}
                        else Text("已撤销 · "+a.reason)
                    }
                    if(v.cancelled==null) {
                        if(v.draft) TextButton({go("draft/"+v.id)}) {Text("编辑草稿或确认")}
                        if(book.used(v)==0L) {
                            if(v.valid && !v.payment) TextButton({action="退回草稿";change=v}) {Text("退回草稿")}
                            TextButton({action="作废单据";change=v}) {Text("作废单据",color=MaterialTheme.colorScheme.error)}
                        }
                    }
                }
            }}
        }
    }
    fun clear() {action="";reason="";change=null;reverse=null}
    if(action!="") AlertDialog({clear()},title={Text(action)},text={Column {
        Text(if(reverse!=null) "真实付款保留，预付款和未结费用将回补。" else "限纠正录入错误，不用于记录退款。")
        Input("原因",reason) {reason=it}
    }},confirmButton={TextButton({submit {
        val link=reverse
        if(link!=null) repo.reverse(link.id,reason) else repo.change(requireNotNull(change),reason,action=="退回草稿")
        clear()
    }}) {Text("确认")}},dismissButton={TextButton({clear()}) {Text("取消")}})
}
