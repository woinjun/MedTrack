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

internal typealias Post = (suspend ()->Unit)->Unit

@Composable
internal fun FinanceScreen(repo:FinanceRepository,contacts:ContactRepository,path:String,id:String?,go:(String)->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    var message by remember {mutableStateOf("")}
    val submit:Post={action->
        if(!busy) {
            busy=true
            scope.launch(Dispatchers.Main.immediate) {
                try {action()}
                catch(e:CancellationException) {throw e}
                catch(_:DateTimeException) {message="请检查日期或月份格式"}
                catch(_:ArithmeticException) {message="金额合计超出范围"}
                catch(e:IllegalArgumentException) {message=e.message?:"请检查输入"}
                catch(_:Exception) {message="操作失败，请检查附件权限及存储空间"}
                finally {busy=false}
            }
        }
    }
    if(busy) AlertDialog({},text={Text("正在处理…")},confirmButton={})
    if(message!="") AlertDialog({message=""},text={Text(message)},confirmButton={TextButton({message=""}) {Text("知道了")}})
    val data by repo.ledger.collectAsState(null)
    val book=data?:return
    val people by contacts.people.collectAsState(emptyList())
    val directory by contacts.directory.collectAsState(emptyList())
    val labels=directory.associate {it.id to it.name}
    val names=people.associate {it.id to (it.name+" · "+labels[it.hospital].orEmpty())}
    when(path) {
        "financeOptions" -> {
            var editing by remember {mutableStateOf<FinanceOption?>(null)}
            Page("费用管理",back) {
                item { Button({go("expense")}) { Text("登记业务费用") } }
                for(pay in listOf(false,true)) {
                    item { Button({editing=FinanceOption(payment=pay,name="")}) {Text(if(pay) "新增支付方式" else "新增费用类型")} }
                    items(book.options.filter {it.payment==pay}) { o->
                        Row { Box(Modifier.weight(1f)) {Toggle(o.name,o.active) {submit {repo.option(o.copy(active=it))}}}
                            TextButton({editing=o}) {Text("修改")} }
                    }
                }
            }
            editing?.let {o->AlertDialog({editing=null},text={Input("名称",o.name) {editing=o.copy(name=it)}},
                confirmButton={TextButton({submit {repo.option(o);editing=null}}) {Text("保存")}},
                dismissButton={TextButton({editing=null}) {Text("取消")}})}
        }
        "ledger","account/{id}" -> LedgerPage(repo,book,id,names,labels,submit,go,back)
        else -> {
            val old=if(path.startsWith("draft")) book.byId[id]?:return else null
            VoucherForm(repo,contacts,book,old,path.startsWith("payment"),old?.customer?:id.orEmpty(),
                people.filterNot {it.archived}.map {it.id to names[it.id].orEmpty()},submit,go,back)
        }
    }
}

internal fun Ledger.short(v:Voucher)=v.date+" · "+v.category+" · 余 "+money(left(v))+" "+v.description+" #"+v.id.take(5)

@Composable
private fun VoucherForm(repo:FinanceRepository,contacts:ContactRepository,book:Ledger,old:Voucher?,pay:Boolean,
    initial:String,customers:List<Pair<String,String>>,submit:Post,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val request=rememberSaveable {old?.id?:newId()}
    var customer by rememberSaveable {mutableStateOf(initial)}
    var date by rememberSaveable {mutableStateOf(old?.date?:LocalDate.now().toString())}
    var month by rememberSaveable {mutableStateOf(old?.month?:date.take(7))}
    var category by rememberSaveable {mutableStateOf(old?.category.orEmpty())}
    var value by rememberSaveable {mutableStateOf(old?.let {amount(it.cents,2)}.orEmpty())}
    var description by rememberSaveable {mutableStateOf(old?.description.orEmpty())}
    var basis by rememberSaveable {mutableStateOf(old?.basis.orEmpty())}
    var note by rememberSaveable {mutableStateOf(old?.note.orEmpty())}
    var owner by rememberSaveable {mutableStateOf(old?.owner.orEmpty())}
    var target by rememberSaveable {mutableStateOf("")}
    var receipt by rememberSaveable {mutableStateOf(old?.receipt.orEmpty())}
    var mime by rememberSaveable {mutableStateOf(old?.mime.orEmpty())}
    var bytes by rememberSaveable {mutableLongStateOf(old?.bytes?:0L)}
    var digest by rememberSaveable {mutableStateOf(old?.digest.orEmpty())}
    fun discardStaged() {
        if(receipt.isNotEmpty() && receipt!=old?.receipt) File(ctx.cacheDir,receipt).delete()
    }
    fun cancelForm() {discardStaged();back()}
    androidx.activity.compose.BackHandler {cancelForm()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        if(uri!=null) submit {
            val file=File(ctx.cacheDir,"proof-"+newId())
            val (type,hash)=withContext(Dispatchers.IO) {
                try {
                    val hash=checkNotNull(ctx.contentResolver.openInputStream(uri)).use {input->
                        file.outputStream().use {out->copyProof(input,out)}
                    }
                    (ctx.contentResolver.getType(uri)?:"application/octet-stream") to hash
                } catch(e:Exception) {file.delete();throw e}
            }
            discardStaged()
            receipt=file.name;mime=type;bytes=file.length();digest=hash
        }
    }
    val history by remember(customer) {contacts.history(customer)}.collectAsState(emptyList())
    val owners=runCatching {val d=LocalDate.parse(date);matchingHistory(history,YearMonth.from(d),d)}.getOrDefault(emptyList())
    val rows=book.docs.filter {it.customer==customer}
    val advance=book.overview(rows).advance
    val costs=rows.filter {it.valid && !it.payment && book.left(it)>0}
    val selected=costs.find {it.id==target}
    val cents=runCatching {parseAmount(value,2)}.getOrNull()
    val apply=minOf(cents?:0L,selected?.let {book.left(it)}?:0L)
    fun save(draft:Boolean)=submit {
        val v=Voucher(request,pay,customer,parseAmount(value,2),date,if(pay) date.take(7) else month,
            category,basis,description,note,owner=owner,receipt=receipt,mime=mime,bytes=bytes,digest=digest,
            draft=draft,revision=old?.revision?:0,reason=old?.reason.orEmpty())
        if(receipt.isNotEmpty() && receipt!=old?.receipt) {
            val staged=File(ctx.cacheDir,receipt)
            val stored=File(ctx.filesDir,receipt)
            withContext(Dispatchers.IO+NonCancellable) {
                v.verifyProof(staged)
                require(!stored.exists()) {"请返回明细核对是否已保存"}
                try {
                    staged.copyTo(stored)
                    repo.save(v,target,apply,old!=null)
                    staged.delete()
                } catch(e:Exception) {stored.delete();throw e}
            }
        } else repo.save(v,target,apply,old!=null)
        back()
    }
    Page(if(pay) "结算录入" else "费用录入",::cancelForm) {
        if(pay) item { Text("支持无费用单提前付款，超额部分保留为预付款。这里只记账，不发起转账。") }
        item {
            if(old==null) Choice("客户",customers.find {it.first==customer}?.second.orEmpty(),customers) {customer=it;target="";owner=""}
            else Text(customers.find {it.first==customer}?.second?:"客户已归档")
            if(customers.isEmpty()) TextButton({go("customer")}) {Text("请先新增客户")}
        }
        if(advance>0) item { Text("已有预付款 "+money(advance)+"，可在结算明细中单独抵扣。") }
        item { Input(if(pay) "付款金额（元）" else "费用金额（元）",value) {value=it} }
        item { Input(if(pay) "付款日期 YYYY-MM-DD" else "发生日期 YYYY-MM-DD",date) {
            if(month==date.take(7)) month=it.take(7)
            date=it;owner=""
        } }
        if(!pay) item {Input("费用月份 YYYY-MM",month) {month=it}}
        if(owners.size==1) item {Text("归属 · "+owners.first().snapshot)}
        if(owners.size>1) item {Choice("当日归属",owners.find {it.id==owner}?.snapshot.orEmpty(),owners.map {it.id to it.snapshot}) {owner=it}}
        item {
            Choice(if(pay) "支付方式" else "费用类型",category,book.options.filter {it.payment==pay && it.active}.map {it.name to it.name}) {category=it}
            TextButton({go("financeOptions")}) {Text("管理费用类型与支付方式")}
        }
        if(pay) {
            item { Choice("本次抵扣",selected?.let {book.short(it)}?:"全部作为预付款",
                listOf("" to "全部作为预付款")+costs.map {it.id to book.short(it)}) {target=it} }
            item {InfoCard("付款分配预览","抵扣 "+money(apply)+" · 新增预付款 "+money((cents?:0)-apply))}
        } else item {Input("服务或活动说明",description) {description=it}}
        item {Input("合同、审批或业务依据",basis) {basis=it}}
        item {Input("备注",note) {note=it}}
        item {OutlinedButton({picker.launch(arrayOf("image/*","application/pdf"))}) {Text(if(receipt=="") "添加凭证（图片或 PDF）" else "更换凭证 · $bytes 字节")} }
        item {Row {
            if(!pay) TextButton({save(true)}) {Text("保存草稿")}
            Button({save(false)}) {Text(if(pay) "记录付款" else "确认费用")}
        }}
    }
}
