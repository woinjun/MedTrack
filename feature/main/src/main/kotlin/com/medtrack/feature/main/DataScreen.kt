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

import android.content.Intent
import android.net.Uri
import java.io.*

@Composable
internal fun DataScreen(path:String,exchange:Exchange,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val lock=remember {Protection(ctx)}
    val vault=remember {Portable(exchange.db,ctx.filesDir)}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val submit:Post={action->
        if(!busy) {
            busy=true
            scope.launch(Dispatchers.Main.immediate) {
            try {action()}
            catch(e:CancellationException) {throw e}
            catch(_:DateTimeException) {message="月份请使用 YYYY-MM 格式"}
            catch(_:java.nio.charset.CharacterCodingException) {message="请选择 UTF-8 CSV 或 XLSX 文件"}
            catch(_:SecurityException) {message="文件访问权限已失效，请重新选择"}
            catch(e:IllegalArgumentException) {message=e.message?.takeIf {s->s.any {it.code>255}}?:"请检查文件格式和字段映射"}
            catch(_:Exception) {message="操作未完成，请检查文件、设备密钥、存储空间及目录权限"}
            finally {busy=false}
            }
        }
    }
    if(busy) AlertDialog({},text={Column {Text("正在处理，请稍候");LinearProgressIndicator()}},confirmButton={})
    if(message!="") AlertDialog({message=""},text={Text(message)},confirmButton={TextButton({message=""}) {Text("知道了")}})
    when(path) {
        "security"->LockSettings(lock,submit,back)
        "notifications"->ReminderSettings(lock,submit,back)
        "sheet"->SheetPage(exchange,submit,back) {message=it}
        "backup"->BackupPage(vault,exchange,lock,submit,back) {message=it}
        else->{
            var size by remember {mutableStateOf("")}
            var clean by remember {mutableStateOf(false)}
            fun footprint() {
                val total=ctx.filesDir.listFiles().orEmpty().sumOf {it.length()}+
                    ctx.getDatabasePath("medtrack.db").parentFile?.listFiles().orEmpty().sumOf {it.length()}
                val space=android.os.StatFs(ctx.filesDir.absolutePath).availableBytes
                size="业务文件及数据库约 "+total/1024+" KB · 当前可用 "+space/1048576+" MB"
            }
            LaunchedEffect(Unit) {footprint()}
            Page("数据管理",back) {
                item {Button({go("sheet")},Modifier.fillMaxWidth()) {Text("Excel 与 CSV 导入导出")}}
                item {Button({go("backup")},Modifier.fillMaxWidth()) {Text("加密备份与恢复")}}
                item {OutlinedButton({submit {message=withContext(Dispatchers.IO) {vault.audit()}}},Modifier.fillMaxWidth()) {Text("数据安全检查")}}
                item {InfoCard("存储空间",size)}
                item {OutlinedButton({clean=true}) {Text("清理过期临时文件")}}
                item {Text("清理仅针对一天前未保存的临时凭证，不会删除业务记录、已保存凭证或备份。")}
            }
            if(clean) AlertDialog({clean=false},title={Text("清理过期临时凭证？")},confirmButton={TextButton({
                clean=false
                val count=ctx.cacheDir.listFiles().orEmpty().count {it.name.startsWith("proof-") && it.lastModified()<System.currentTimeMillis()-86400000 && it.delete()}
                message="已清理 $count 个文件";footprint()
            }) {Text("清理")}},dismissButton={TextButton({clean=false}) {Text("取消")}})
        }
    }
}

@Composable
private fun BackupPage(vault:Portable,exchange:Exchange,lock:Protection,submit:Post,back:()->Unit,notify:(String)->Unit) {
    val ctx=LocalContext.current
    val r=ctx.contentResolver
    var key by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf("")}
    var saved by remember {mutableStateOf<ByteArray?>(null)}
    var automatic by remember {mutableStateOf(lock.auto)}
    var point by remember {mutableStateOf<File?>(null)}
    var last by remember {mutableStateOf(lock.prefs.getString("last",null))}
    var points by remember {mutableStateOf(ctx.filesDir.listFiles().orEmpty().filter {it.name.startsWith("recover-")}.sortedByDescending {it.lastModified()})}
    fun createPassword()=key.length>=8 && key==confirm
    val write=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {uri->
        if(uri!=null) submit {
            withContext(Dispatchers.IO) {
                val raw=point?.readBytes()?:vault.create(key)
                checkNotNull(r.openOutputStream(uri)).use {it.write(raw)}
                checkNotNull(r.openInputStream(uri)).use {check(it.limited(raw.size).contentEquals(raw))}
            }
            point=null;key="";confirm="";notify("备份已写入并核对文件内容，请另行保存密码。")
        }
    }
    fun inspect(source:()->InputStream)=submit {
        val bytes=withContext(Dispatchers.IO) {source().use {it.limited(33*1024*1024)}}
        preview=withContext(Dispatchers.IO) {vault.preview(bytes.inputStream(),key)}
        saved=bytes
    }
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        if(uri!=null) inspect {checkNotNull(r.openInputStream(uri))}
    }
    val tree=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {uri->
        if(uri!=null) submit {
            withContext(Dispatchers.IO) {lock.configure(uri,key)}
            automatic=true;key="";confirm=""
            withContext(Dispatchers.IO) {lock.daily(exchange.db)}
            last=lock.prefs.getString("last",null)
            notify("自动备份已开启，首份备份已核对。")
        }
    }
    Page("加密备份与恢复",back) {
        item {InfoCard("完整账本","包含敏感字段、看板配置和凭证，不含应用锁。未加密前总大小上限 32 MB。密码遗忘无法恢复。")}
        item {Input("备份密码（至少 8 位）",key,secret=true) {key=it}}
        item {Input("再次输入（恢复时不用）",confirm,secret=true) {confirm=it}}
        item {Button({point=null;write.launch("MedTrack-"+LocalDate.now()+".mtb")},enabled=createPassword()) {Text("创建加密备份")}}
        item {OutlinedButton({read.launch(arrayOf("*/*"))},enabled=key.length>=8) {Text("选择备份并预览")}}
        item {InfoCard("每日自动备份",if(automatic) "已启用 · "+(last?:"等待执行") else "选择目录后允许本机使用系统密钥保存加密后的备份密码。系统尽力每日执行，保留最近七份自动备份。")}
        item {Button({tree.launch(null)},enabled=createPassword()) {Text(if(automatic) "更改目录或密码" else "授权目录并开启自动备份")}
            if(automatic) TextButton({submit {lock.configure(null,"");automatic=false}}) {Text("关闭自动备份")}}
        if(points.isNotEmpty()) item {Text("恢复前的本地恢复点 · 使用当次恢复所输入的密码")}
        items(points) {f->Column {
            Text(java.util.Date(f.lastModified()).toString())
            Row {TextButton({inspect {f.inputStream()}},enabled=key.length>=8) {Text("预览恢复点")}
                TextButton({point=f;write.launch(f.name)}) {Text("另存恢复点")}}
        }}
    }
    if(preview!="") AlertDialog({preview="";saved=null},title={Text("确认整库替换？")},
        text={Text(preview+"\n\n将先用本次密码加密保存当前账本为本地恢复点，再替换全部业务数据，不会合并。")},
        confirmButton={Button({
            preview=""
            submit {
                val bytes=requireNotNull(saved)
                val f=File(ctx.filesDir,"recover-"+newId()+".mtb")
                withContext(Dispatchers.IO+NonCancellable) {vault.restore(bytes.inputStream(),key,f)}
                saved=null;key="";confirm="";points=listOf(f)+points
                notify("已恢复。原账本保留在本机恢复点。")
            }
        }) {Text("确认替换")}},dismissButton={TextButton({preview="";saved=null}) {Text("取消")}})
}

@Composable
private fun SheetPage(exchange:Exchange,submit:Post,back:()->Unit,notify:(String)->Unit) {
    val r=LocalContext.current.contentResolver
    var kind by rememberSaveable {mutableStateOf("客户")}
    var excel by rememberSaveable {mutableStateOf(true)}
    var start by rememberSaveable {mutableStateOf("")}
    var end by rememberSaveable {mutableStateOf("")}
    val names=columns.getValue(kind)
    var selected by remember(kind) {mutableStateOf(names-"手机号")}
    var table by remember {mutableStateOf<Grid>(emptyList())}
    var map by remember {mutableStateOf<Map<String,String>>(emptyMap())}
    var preview by remember {mutableStateOf(false)}
    var exporting by remember {mutableStateOf(false)}
    val input=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        if(uri!=null) submit {
            val grid=withContext(Dispatchers.IO) {checkNotNull(r.openInputStream(uri)).use {Sheet.read(it)}}
            table=grid
            map=names.associateWith {if(it in grid.first()) it else ""}
        }
    }
    val mime=if(excel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "text/csv"
    val contract=remember(mime) {ActivityResultContracts.CreateDocument(mime)}
    val output=rememberLauncherForActivityResult(contract) {uri->
        if(uri!=null) submit {
            val n=withContext(Dispatchers.IO) {
                val grid=exchange.export(kind,selected,start,end)
                checkNotNull(r.openOutputStream(uri)).use {Sheet.write(grid,excel,it)}
                grid.size-1
            }
            notify("已导出 $n 行")
        }
    }
    Page("Excel 与 CSV",back) {
        item {Choice("数据类型",kind,columns.keys.map {it to it}) {kind=it;table=emptyList();map=emptyMap()}}
        if(kind!="抵扣") {
            item {Text("按第一张工作表或 UTF-8 CSV 读取，日期请用文本。上限 8 MB、5000 行。只新增，费用存草稿，付款记全额预付款。")}
            item {OutlinedButton({input.launch(arrayOf("*/*"))}) {Text("选择文件并映射字段")}}
        } else item {Text("抵扣仅供导出对账。完整迁移请使用加密备份。")}
        if(table.isNotEmpty()) {
            item {Text("已读取 ${table.size-1} 行，选择来源列")}
            items(names) {name->Choice(name,map[name].orEmpty().ifEmpty {"忽略"},listOf("" to "忽略")+table.first().map {it to it}) {map=map+(name to it)}}
            item {Button({submit {exchange.importRows(kind,table,map,false);preview=true}}) {Text("校验并预览")}}
            item {TextButton({table=emptyList();map=emptyMap()}) {Text("取消导入")}}
        } else {
            item {Text("导出字段",style=MaterialTheme.typography.titleMedium)
                Text("明文文件，不包含敏感自定义字段或凭证原件。状态及核对编号随表导出。")}
            items(names) {field->Toggle(field,field in selected) {selected=if(it) selected+field else selected-field}}
            item {Text("客户与产品按创建月，费用按发生月，其他按记录月。留空为不限。")}
            item {Input("开始月份 YYYY-MM",start) {start=it}}
            item {Input("结束月份 YYYY-MM",end) {end=it}}
            item {Choice("格式",if(excel) "Excel" else "CSV",listOf("x" to "Excel","c" to "CSV")) {excel=it=="x"}}
            item {Button({exporting=true},enabled=selected.isNotEmpty()) {Text("导出所选字段")}}
        }
    }
    if(exporting) AlertDialog({exporting=false},title={Text("导出明文文件？")},text={Text("请确认保存位置和所选字段，避免共享给他人。")},
        confirmButton={Button({exporting=false;output.launch("MedTrack-"+kind+if(excel) ".xlsx" else ".csv")}) {Text("选择位置")}},
        dismissButton={TextButton({exporting=false}) {Text("取消")}})
    if(preview) AlertDialog({preview=false},title={Text("新增 $kind · ${table.size-1} 行")},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("校验通过，以下为前 3 行。费用为草稿，付款为未抵扣预付款。")
        table.drop(1).take(3).forEach {row->
            HorizontalDivider()
            names.filter {map[it].orEmpty()!=""}.forEach {k->
                val value=row.getOrNull(table.first().indexOf(map[k])).orEmpty()
                Text(k+"　"+if(k=="手机号") "••••" else value.take(80))
            }
        }
    }},confirmButton={Button({preview=false;submit {
        exchange.importRows(kind,table,map,true);table=emptyList();map=emptyMap();notify("整批导入成功")
    }}) {Text("确认导入")}},dismissButton={TextButton({preview=false}) {Text("返回修改")}})
}
