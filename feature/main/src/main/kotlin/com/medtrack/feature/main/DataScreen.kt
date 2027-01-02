package com.medtrack.feature.main
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*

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
import androidx.core.content.edit
import java.io.*

@Composable
internal fun DataScreen(path:String,exchange:Exchange,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val lock=remember {Protection(ctx)}
    val vault=remember {Portable(exchange.db,ctx.filesDir)}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val submit:Submit={action->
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
    when(path) {
        "sheet"->SheetPage(exchange,submit,back) {message=it}
        "dav"->CloudPage(vault,exchange,lock,submit,back){message=it}
        "backup"->BackupPage(vault,exchange,lock,submit,back) {message=it}
        else->{
            var size by remember {mutableStateOf("")}
            var clean by remember {mutableStateOf(false)}
            fun footprint() {
                val total=ctx.filesDir.listFiles().orEmpty().sumOf {it.length()}+
                    ctx.getDatabasePath("medtrack.db").parentFile?.listFiles().orEmpty().sumOf {it.length()}
                val space=android.os.StatFs(ctx.filesDir.absolutePath).availableBytes
                size="占用约 "+android.text.format.Formatter.formatShortFileSize(ctx,total)+" · 可用 "+android.text.format.Formatter.formatShortFileSize(ctx,space)
            }
            LaunchedEffect(Unit) {withContext(Dispatchers.IO){footprint()}}
            val desk=LocalDesk.current
            var reset by remember {mutableStateOf<String?>(null)}
            val records by remember(exchange){exchange.db.sales().recordCounts()}.collectAsState(com.medtrack.database.RecordCounts())
            val counts="客户 ${desk.people.count {!it.archived}} · 产品 ${desk.products.size} · 账款 ${records.entries} 笔"
            reset?.let {raw->AlertDialog({reset=null},title={Text("清空全部业务数据？")},text={Column {
                Text(counts)
                Text("将永久删除全部客户、产品、价格、考核规则、库存盘点、进货、销量、兑现、公司结算、转账、旧账、本机恢复点、附件和业务设置，关闭自动备份。保留外观和外部备份。请先备份。")
                Input("输入「清空」确认",raw){reset=it}
            }},confirmButton={TextButton({reset=null;submit {
                withContext(Dispatchers.IO+NonCancellable){
                    lock.configure(null,"")
                    CloudBackup(lock,exchange.db).configure(null)
                    vault.clearBusiness()
                    ctx.cacheDir.listFiles().orEmpty().filter {it.isFile && it.name.startsWith("proof-")}.forEach {it.delete()}
                }
                desk.select("")
                footprint();message="已清空全部业务数据"
            }},enabled=raw=="清空"){Text("永久删除",color=MaterialTheme.colorScheme.error)}},
                dismissButton={TextButton({reset=null}){Text("取消")}})}
            Page("数据管理",back) {
                item {LocalCounts(desk,records)}
                item {SectionLabel("迁移与备份")}
                item {MenuGroup {
                    SettingLink("导入与导出",Icons.Outlined.SwapVert){go("sheet")}
                    MenuDivider()
                    SettingLink("本地备份与恢复",Icons.Outlined.Save,if(lock.auto)"每日自动备份已开启" else ""){go("backup")}
                    MenuDivider()
                    SettingLink("WebDAV 云备份",Icons.Outlined.CloudQueue){go("dav")}
                }}
                item {SectionLabel("记录与维护")}
                item {MenuGroup {
                    SettingLink("修改记录",Icons.Outlined.History){go("changes")}
                    MenuDivider()
                    SettingLink("数据安全检查",Icons.Outlined.VerifiedUser){submit {message=withContext(Dispatchers.IO){vault.audit()}}}
                    MenuDivider()
                    SettingLink("存储空间",Icons.Outlined.Storage,size){clean=true}
                }}
                item {TextButton({reset=""},Modifier.fillMaxWidth().heightIn(min=50.dp),shape=paperShape,
                    colors=ButtonDefaults.textButtonColors(containerColor=MaterialTheme.colorScheme.surface,contentColor=MaterialTheme.colorScheme.error)){
                    Text("清空全部业务数据")
                }}
            }
            if(clean) AlertDialog({clean=false},title={Text("清理过期临时凭证？")},text={Text("只清理超过一天的未保存临时文件。")},confirmButton={TextButton({
                clean=false
                val count=ctx.cacheDir.listFiles().orEmpty().count {it.name.startsWith("proof-") && it.lastModified()<System.currentTimeMillis()-86400000 && it.delete()}
                message="已清理 $count 个文件";footprint()
            }) {Text("清理")}},dismissButton={TextButton({clean=false}) {Text("取消")}})
        }
    }
    if(busy) AlertDialog({},text={Column {Text("正在处理，请稍候");LinearProgressIndicator()}},confirmButton={})
    if(message!="") AlertDialog({message=""},text={Text(message)},confirmButton={TextButton({message=""}) {Text("知道了")}})
}

@Composable
private fun BackupPage(vault:Portable,exchange:Exchange,lock:Protection,submit:Submit,back:()->Unit,notify:(String)->Unit) {
    val ctx=LocalContext.current
    val r=ctx.contentResolver
    var key by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf("")}
    var saved by remember {mutableStateOf<ByteArray?>(null)}
    var automatic by remember {mutableStateOf(lock.auto)}
    var point by remember {mutableStateOf<File?>(null)}
    var manual by remember {mutableStateOf(lock.prefs.getString("manual.last",null))}
    var last by remember {mutableStateOf(lock.prefs.getString("last",null))}
    var local by remember {mutableStateOf(false)}
    fun upgrades()=ctx.filesDir.listFiles().orEmpty().filter {it.name.startsWith("upgrade-") && it.extension=="mtb"}.sortedByDescending {it.lastModified()}
    var upgradePoints by remember {mutableStateOf(upgrades())}
    var points by remember {mutableStateOf(ctx.filesDir.listFiles().orEmpty().filter {it.name.startsWith("recover-")}.sortedByDescending {it.lastModified()})}
    fun createPassword()=key.length>=8 && key==confirm
    val write=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {uri->
        if(uri!=null) submit {
            withContext(Dispatchers.IO) {
                val raw=point?.readBytes()?:vault.create(key)
                checkNotNull(r.openOutputStream(uri)).use {it.write(raw)}
                checkNotNull(r.openInputStream(uri)).use {check(it.limited(raw.size).contentEquals(raw))}
            }
            if(point==null){
                manual=java.time.LocalDateTime.now().withSecond(0).withNano(0).toString().replace('T',' ')
                lock.prefs.edit {putString("manual.last",manual)}
            }
            point=null;key="";confirm="";notify("备份已写入并核对文件内容，请另行保存密码。")
        }
    }
    fun inspect(device:Boolean=false,source:()->InputStream)=submit {
        local=device
        val bytes=withContext(Dispatchers.IO) {source().use {it.limited(33*1024*1024)}}
        preview=withContext(Dispatchers.IO) {vault.preview(bytes.inputStream(),if(device)lock.upgradePassword() else key)}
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
    Page("本地备份与恢复",back) {
        item {InfoCard("完整账本","包含敏感字段、月目标、分段单价和凭证。未加密前总大小上限 32 MB。密码遗忘无法恢复。")}
        manual?.let {item {Caption("上次手动备份已核对 · "+it)}}
        item {Input("备份密码（至少 8 位）",key,secret=true) {key=it}}
        item {Input("再次输入（恢复时不用）",confirm,secret=true) {confirm=it}}
        item {Button({point=null;write.launch("MedTrack-"+LocalDate.now()+".mtb")},enabled=createPassword()) {Text("创建加密备份")}}
        item {OutlinedButton({read.launch(arrayOf("*/*"))},enabled=key.length>=8) {Text("选择备份并预览")}}
        item {InfoCard("每日自动备份",if(automatic) "已启用 · "+(last?:"等待执行") else "选择目录后允许本机使用系统密钥保存加密后的备份密码。系统尽力每日执行，保留最近七份自动备份。")}
        item {Button({tree.launch(null)},enabled=createPassword()) {Text(if(automatic) "更改目录或密码" else "授权目录并开启自动备份")}
            if(automatic) TextButton({submit {lock.configure(null,"");automatic=false}}) {Text("关闭自动备份")}}
        if(upgradePoints.isNotEmpty())item {Text("升级恢复点 · 仅限本机")}
        items(upgradePoints){f->
            Paper {
                Text(f.nameWithoutExtension.removePrefix("upgrade-").let {if(it.startsWith("rollback-"))"恢复前账本" else "升级至 "+it})
                Caption(java.util.Date(f.lastModified()).toString())
                TextButton({inspect(true){f.inputStream()}}){Text("预览并恢复")}
            }
        }
        if(points.isNotEmpty()) item {Text("恢复前的本地恢复点 · 使用当次恢复所输入的密码")}
        items(points) {f->Column {
            Text(java.util.Date(f.lastModified()).toString())
            Row {TextButton({inspect {f.inputStream()}},enabled=key.length>=8) {Text("预览恢复点")}
                TextButton({point=f;write.launch(f.name)}) {Text("另存恢复点")}}
        }}
    }
    if(preview!="") AlertDialog({preview="";saved=null},title={Text("确认整库替换？")},
        text={Text(preview+"\n\n将先加密保存当前账本为本地恢复点，再替换全部业务数据，不会合并。",Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))},
        confirmButton={Button({
            preview=""
            submit {
                val bytes=requireNotNull(saved)
                val f=File(ctx.filesDir,(if(local)"upgrade-rollback-" else "recover-")+newId()+".mtb")
                withContext(Dispatchers.IO+NonCancellable) {vault.restore(bytes.inputStream(),if(local)lock.upgradePassword() else key,f)}
                saved=null;key="";confirm="";if(local)upgradePoints=upgrades() else points=listOf(f)+points
                notify("已恢复。原账本保留在本机恢复点。")
            }
        }) {Text("确认替换")}},dismissButton={TextButton({preview="";saved=null}) {Text("取消")}})
}

@Composable
private fun SheetPage(exchange:Exchange,submit:Submit,back:()->Unit,notify:(String)->Unit) {
    val r=LocalContext.current.contentResolver
    var kind by rememberSaveable {mutableStateOf("客户")}
    var excel by rememberSaveable {mutableStateOf(true)}
    var start by rememberSaveable {mutableStateOf("")}
    var end by rememberSaveable {mutableStateOf("")}
    val mode=LocalDesk.current.mode
    val names=columns.getValue(kind).filter {mode.channels || it !in listOf("院内外","药店")}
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
    var importing by rememberSaveable {mutableStateOf(false)}
    val exportOnly=kind=="进货" || kind=="余额转账"
    Page("导入与导出",back) {
        item {Segments(listOf("导入","导出"),if(importing)0 else 1,enabled=table.isEmpty()){importing=it==0}}
        item {Paper {
            Choice("数据类型",if(kind=="结算")"兑现" else kind,listOf("客户","产品","销量","进货","结算","余额转账").filter {mode.purchases || it!="进货"}.map {it to if(it=="结算")"兑现" else it}) {
                kind=it;table=emptyList();map=emptyMap()
            }
            if(!importing)Segments(listOf("Excel","CSV"),if(excel)0 else 1){excel=it==0}
        }}
        if(importing){
            if(exportOnly)item {InfoCard("仅支持导出","该类型仅供导出对账。完整迁移请使用加密备份。")}
            else if(table.isEmpty())item {Paper {
                Text("导入文件",style=MaterialTheme.typography.titleMedium)
                Caption("读取 Excel 第一张工作表或 UTF-8 CSV。日期请用文本，文件上限 8 MB、5000 行。仅新增记录，销量按生效价核算。")
                Button({input.launch(arrayOf("*/*"))},Modifier.fillMaxWidth().heightIn(min=48.dp),shape=MaterialTheme.shapes.small) {Text("选择文件并映射字段")}
            }}
            else {
                item {SectionLabel("已读取 ${table.size-1} 行，选择来源列")}
                items(names) {name->Choice(name,map[name].orEmpty().ifEmpty {"忽略"},listOf("" to "忽略")+table.first().map {it to it}) {map=map+(name to it)}}
                item {Button({submit {exchange.importRows(kind,table,map,false);preview=true}},Modifier.fillMaxWidth()) {Text("校验并预览")}}
                item {TextButton({table=emptyList();map=emptyMap()},Modifier.fillMaxWidth()) {Text("取消导入")}}
            }
        } else {
            item {Paper {
                Strip("导出字段"){StatusTag("已选 "+selected.size+" / "+names.size)}
                names.chunked(2).forEach {pair->
                    Row {
                        pair.forEach {field->Box(Modifier.weight(1f)){
                            Toggle(field,field in selected) {selected=if(it) selected+field else selected-field}
                        }}
                        if(pair.size==1)Spacer(Modifier.weight(1f))
                    }
                }
                Caption("明文表格不包含敏感自定义字段或凭证原件。状态和核对编号随表导出。")
            }}
            item {Paper {
                Text("月份范围",style=MaterialTheme.typography.titleMedium)
                Caption(if(kind=="客户" || kind=="产品")"按创建月份筛选，留空为不限。" else "按记录月份筛选，留空为不限。")
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Box(Modifier.weight(1f)){Input("开始月 YYYY-MM",start){start=it}}
                    Box(Modifier.weight(1f)){Input("结束月 YYYY-MM",end){end=it}}
                }
            }}
            item {Button({exporting=true},Modifier.fillMaxWidth().heightIn(min=48.dp),shape=MaterialTheme.shapes.small,enabled=selected.isNotEmpty()) {Text("导出所选字段")}}
        }
    }
    if(exporting) AlertDialog({exporting=false},title={Text("导出明文文件？")},text={Text("请确认保存位置和所选字段，避免共享给他人。")},
        confirmButton={Button({exporting=false;output.launch("MedTrack-"+kind+if(excel) ".xlsx" else ".csv")}) {Text("选择位置")}},
        dismissButton={TextButton({exporting=false}) {Text("取消")}})
    if(preview) AlertDialog({preview=false},title={Text("新增 $kind · ${table.size-1} 行")},text={Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("校验通过，以下为前 3 行。请核对单价、日期和金额。")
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

@Composable
private fun LocalCounts(d:Desk,records:com.medtrack.database.RecordCounts){
    val transfers=records.transfers
    val stats=buildList {
        add(Triple("客户",d.people.size.toString()+" 位",DoctorMark))
        add(Triple("产品",d.products.size.toString()+" 个",Icons.Outlined.Medication))
        add(Triple(if(d.mode.purchases)"有效纯销" else "有效销量",records.sales.toString()+" 笔",Icons.Outlined.BarChart))
        if(d.mode.purchases)add(Triple("有效进货",records.orders.toString()+" 笔",Icons.Outlined.Inventory2))
        if(d.stock.products.isNotEmpty() || d.stock.counts.isNotEmpty())add(Triple("库存盘点",d.stock.counts.size.toString()+" 条",Icons.AutoMirrored.Outlined.FactCheck))
        add(Triple("兑现",(records.entries-transfers).toString()+" 笔",Icons.Outlined.AccountBalanceWallet))
        if(d.accounts.rules.isNotEmpty())add(Triple("公司到账",d.accounts.credits.size.toString()+" 笔",Icons.Outlined.Payments))
        add(Triple("转账",transfers.toString()+" 笔",Icons.Outlined.SwapHoriz))
    }
    Paper {
        Strip("本机数据"){Caption("全部产品")}
        HorizontalDivider(thickness=.5.dp)
        val columns=if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f)2 else 3
        stats.chunked(columns).forEach {group->
            Row(Modifier.fillMaxWidth().padding(vertical=3.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                group.forEach {(label,value,icon)->
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(16.dp))
                            Caption(label)
                        }
                        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            Text(value.substringBefore(" "),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f,fill=false))
                            Caption(value.substringAfter(" "))
                        }
                    }
                }
                repeat(columns-group.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}
