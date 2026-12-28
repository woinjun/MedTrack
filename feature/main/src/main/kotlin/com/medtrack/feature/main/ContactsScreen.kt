package com.medtrack.feature.main

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.medtrack.data.ContactRepository
import com.medtrack.data.DuplicateContact
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

private fun Kind.label()=when(this) { Kind.HOSPITAL->"医院"; Kind.DEPARTMENT->"科室"; Kind.TITLE->"职称" }
private fun stamp(ms:Long)=SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(Date(ms))
private fun String.mask()=if(length>=7) take(3)+" **** "+takeLast(3) else "••••"
private typealias Submit = (suspend ()->Unit)->Unit

@Composable
internal fun Input(label:String,v:String,secret:Boolean=false,multi:Boolean=false,change:(String)->Unit) {
    OutlinedTextField(v,change,Modifier.fillMaxWidth().testTag(label),label={Text(label)},singleLine=!multi,
        minLines=if(multi) 3 else 1, visualTransformation=if(secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
internal fun Choice(title:String,selected:String,options:List<Pair<String,String>>,pick:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({open=true},Modifier.fillMaxWidth()) {
            Text(title,Modifier.weight(1f))
            Text(selected.ifEmpty { "请选择" }+"  ▾",Modifier.weight(1.4f))
        }
        DropdownMenu(open,{open=false}) {
            options.forEach { (key,label)-> DropdownMenuItem({Text(label)},{open=false;pick(key)}) }
            if(options.isEmpty()) DropdownMenuItem({Text("暂无选项，请先添加")},{open=false})
        }
    }
}

@Composable
internal fun Toggle(label:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!checked) },verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked,change); Text(label)
    }
}

@Composable
internal fun ContactsScreen(repo:ContactRepository,path:String,id:String?,go:(String)->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var duplicate by remember { mutableStateOf(false) }
    val submit:Submit={ block ->
        if(!busy) {
            busy=true
            scope.launch(Dispatchers.Main.immediate) {
                try { block() }
                catch(e:CancellationException) { throw e }
                catch(_:DuplicateContact) { duplicate=true }
                catch(e:IllegalArgumentException) { error=e.message?:"请检查填写内容" }
                catch(_:android.database.sqlite.SQLiteConstraintException) { error="名称重复或仍有关联数据，请检查后重试" }
                catch(_:Exception) { error="操作失败，请检查本机存储、密钥或重复名称。" }
                finally { busy=false }
            }
        }
    }
    if(error.isNotEmpty()) AlertDialog({error=""},title={Text("无法完成操作")},text={Text(error)},
        confirmButton={TextButton({error=""}) { Text("知道了") }})
    val people by repo.people.collectAsState(initial=null)
    val directory by repo.directory.collectAsState(initial=null)
    val defs by repo.definitions.collectAsState(initial=null)
    val rows=people ?: return
    val dict=directory ?: return
    val fields=defs ?: return
    val names=dict.associate { it.id to it.name }
    fun label(key:String?)=names[key]?:"未设置"
    val c=rows.find { it.id==id }
    if(id!=null && c==null) { Page("客户档案",back) { item { Text("此档案已不存在") } }; return }
    when(path) {
        "customers" -> {
            var query by rememberSaveable { mutableStateOf("") }
            var archived by rememberSaveable { mutableStateOf(false) }
            var mode by rememberSaveable { mutableStateOf("医院") }
            var filter by rememberSaveable { mutableStateOf("") }
            fun group(p:Customer)=when(mode) {
                "医院"->label(p.hospital)
                "科室"->label(p.department)
                "职称"->label(p.title)
                else->"全部"
            }
            val visible=rows.filter { it.archived==archived && listOf(it.name,it.phone,label(it.hospital),label(it.department),label(it.title)).any { text->text.contains(query.trim(),true) } }
            val groups=visible.groupBy(::group).toSortedMap()
            Page("客户管理",back) {
                item { Input("搜索姓名、手机或医院",query) { query=it;filter="" } }
                item { Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("医院","科室","职称","全部").forEach { name-> FilterChip(mode==name,{mode=name;filter=""},{Text(name)}) }
                } }
                item { Toggle("查看已归档客户",archived) { archived=it;filter="" } }
                if(mode!="全部" && groups.isNotEmpty()) item {
                    Choice("筛选"+mode,filter.ifEmpty { "全部" },listOf("" to "全部")+groups.keys.map { it to it }) { filter=it }
                }
                if(groups.isEmpty()) item { Text(if(query.isBlank()&&!archived) "暂无客户。请从主页右下角＋建立档案。" else "没有符合条件的客户") }
                groups.filterKeys { filter.isBlank() || it==filter }.forEach { (key,group)->
                    item { Text("$key · ${group.size} 人",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary) }
                    items(group.sortedBy { label(it.department) },key={it.id}) { p->
                        Card({go("detail/"+p.id)},Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text(p.name+"　"+label(p.title),style=MaterialTheme.typography.titleMedium)
                                Text(label(p.hospital)+" · "+label(p.department))
                                if(p.phone.isNotBlank()) Text(p.phone.mask())
                            }
                        }
                    }
                }
            }
        }
        "directory" -> DirectoryPage(dict,repo,submit,back)
        "fields" -> FieldsPage(fields,repo,submit,back)
        else -> {
            val values by remember(id) { repo.values(id.orEmpty()) }.collectAsState(initial=null)
            val saved=values?.associateBy { it.fieldId } ?: return
            if(path=="detail/{id}" && c!=null) {
                var action by remember { mutableStateOf("") }
                var tab by rememberSaveable { mutableIntStateOf(0) }
                val history by remember(c.id) { repo.history(c.id) }.collectAsState(emptyList())
                Page("客户详情",back) {
                    item {
                        Text(c.name,style=MaterialTheme.typography.headlineSmall)
                        Text(listOf(label(c.hospital),label(c.department),label(c.title)).joinToString(" · "))
                        if(c.phone.isNotBlank()) Text(c.phone.mask())
                        Row {
                            TextButton({go("edit/"+c.id)}) { Text("编辑") }
                            TextButton({action=if(c.archived) "恢复" else "归档"}) { Text(if(c.archived) "恢复" else "归档") }
                            if(c.archived) TextButton({action="永久删除"}) { Text("永久删除",color=MaterialTheme.colorScheme.error) }
                        }
                    }
                    item { Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        listOf("基础信息","销量","费用","结算").forEachIndexed { i,name->FilterChip(tab==i,{tab=i},{Text(name)}) }
                    } }
                    if(tab==0) {
                        item { Text("备注　"+c.note.ifBlank { "—" }) }
                        items(fields.filter { it.visible }) { f->
                            val v=saved[f.id]
                            if(v!=null && f.type==FieldType.SECRET) SecretRow(f.name,v,repo,submit)
                            else Text(f.name+"　"+(v?.value?.replace("\n","、") ?: "—"))
                        }
                        item { Text("归属历史",style=MaterialTheme.typography.titleMedium) }
                        items(history) { Text(it.snapshot+"\n"+stamp(it.since)+" 至 "+(it.until?.let(::stamp)?:"现在")) }
                        item { Text("创建于 "+stamp(c.created)+"\n修改于 "+stamp(c.modified),style=MaterialTheme.typography.bodySmall) }
                    } else if(tab==1) item {
                        if(!c.archived) Button({go("sales/"+c.id)}) { Text("录入销量") }
                        OutlinedButton({go("customerSales/"+c.id)}) { Text("查看销量与趋势") }
                    } else item {
                        if(!c.archived) Button({go((if(tab==2) "expense/" else "payment/")+c.id)}) { Text(if(tab==2) "录入费用" else "录入付款") }
                        OutlinedButton({go("account/"+c.id)}) { Text("费用、付款与抵扣明细") }
                    }
                }
                if(action.isNotBlank()) AlertDialog({action=""},title={Text(action+"这份档案？")},
                    text={Text(if(action=="永久删除") "将删除档案、归属历史和自定义字段内容，无法撤回。" else c.name)},
                    confirmButton={TextButton({val remove=action=="永久删除";action="";submit { if(remove) repo.delete(c) else repo.archive(c);back() }}) { Text("确认") }},
                    dismissButton={TextButton({action=""}) { Text("取消") }})
            } else {
                val initial=remember { c?:Customer() }
                var person by remember { mutableStateOf(initial) }
                val edits=remember { mutableStateMapOf<String,String>() }
                var discard by remember { mutableStateOf(false) }
                var newItem by remember { mutableStateOf<DirectoryItem?>(null) }
                fun leave() { if(person!=initial || edits.isNotEmpty()) discard=true else back() }
                fun save(confirmed:Boolean) { submit { repo.save(person,edits.toMap(),confirmed);back() } }
                fun choose(k:Kind,key:String?) {
                    person=when(k) {
                        Kind.HOSPITAL->person.copy(hospital=key,department=if(person.hospital==key) person.department else null)
                        Kind.DEPARTMENT->person.copy(department=key)
                        Kind.TITLE->person.copy(title=key)
                    }
                }
                BackHandler { if(!busy) leave() }
                if(newItem==null) Page(if(c==null) "新增客户" else "编辑客户",{if(!busy) leave()}) {
                    item { Input("姓名 *",person.name) { person=person.copy(name=it) } }
                    item { Input("手机号",person.phone) { person=person.copy(phone=it) } }
                    items(Kind.entries) { k->
                        val current=when(k) { Kind.HOSPITAL->person.hospital; Kind.DEPARTMENT->person.department; Kind.TITLE->person.title }
                        val parent=if(k==Kind.DEPARTMENT) person.hospital else ""
                        val choices=dict.filter { it.kind==k && it.active && it.parent==parent }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Choice(k.label()+if(k==Kind.HOSPITAL) " *" else "",names[current].orEmpty(),
                                listOf("" to "清空")+choices.map { it.id to it.name }) { choose(k,it.ifEmpty { null }) } }
                            TextButton({newItem=DirectoryItem(kind=k,parent=parent.orEmpty(),name="")},enabled=parent!=null) { Text("新建"+k.label()) }
                        }
                    }
                    item { Input("备注",person.note,multi=true) { person=person.copy(note=it) } }
                    items(fields.filter { it.visible },key={it.id}) { f->
                        val v=edits[f.id]?:if(f.type==FieldType.SECRET) "" else saved[f.id]?.value.orEmpty()
                        val title=f.name+(if(f.required) " *" else "")
                        when(f.type) {
                            FieldType.SINGLE->Choice(title,v,listOf("" to "清空")+f.options.lines().map { it to it }) { edits[f.id]=it }
                            FieldType.MULTIPLE->Column {
                                Text(title)
                                f.options.lines().forEach { option->Toggle(option,option in v.lines()) { check->
                                    val options=v.lines().filter { it.isNotBlank() }.toMutableSet()
                                    if(check) options.add(option) else options.remove(option)
                                    edits[f.id]=options.joinToString("\n")
                                } }
                            }
                            else->Column {
                                Input(title+if(f.type==FieldType.DATE) " (YYYY-MM-DD)" else " · "+f.type.label,v,
                                    f.type==FieldType.SECRET,f.type==FieldType.TEXT) { edits[f.id]=it }
                                if(f.type==FieldType.SECRET && f.id in saved && f.id !in edits) Text("已加密保存，留空保留原值")
                            }
                        }
                    }
                    item { Button({save(false)},Modifier.fillMaxWidth(),enabled=!busy) { Text("保存客户") } }
                }
                newItem?.let { item-> ItemEditor(item,{newItem=null}) { edited->submit { repo.saveItem(edited);choose(edited.kind,edited.id);newItem=null } } }
                if(duplicate || discard) AlertDialog({duplicate=false;discard=false},title={Text(if(duplicate) "已有同名或同手机号客户，仍要保存？" else "放弃本次修改？")},
                    confirmButton={TextButton({if(duplicate) {duplicate=false;save(true)} else back()}) { Text("确认") }},
                    dismissButton={TextButton({discard=false;duplicate=false}) { Text("继续编辑") }})
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun SecretRow(name:String,row:FieldValue,repo:ContactRepository,submit:Submit) {
    val context=LocalContext.current
    var clear by remember(row) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(it.resultCode==Activity.RESULT_OK) submit { clear=repo.reveal(row) }
    }
    TextButton({
        if(clear!=null) clear=null else {
            val manager=context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            val intent=manager.createConfirmDeviceCredentialIntent("查看敏感字段",name)
            if(intent!=null) launcher.launch(intent) else message="请先设置系统锁屏密码"
        }
    }) { Text(name+"　"+(clear?:"••••••")+"　"+(if(clear==null) "验证查看" else "隐藏")) }
    if(message.isNotEmpty()) Text(message)
    LaunchedEffect(clear) { if(clear!=null) { delay(15000);clear=null } }
}

@Composable
private fun ItemEditor(item:DirectoryItem,close:()->Unit,save:(DirectoryItem)->Unit) {
    var name by remember(item) { mutableStateOf(item.name) }
    BackHandler { close() }
    Page((if(item.name.isEmpty()) "新建" else "编辑")+item.kind.label(),close) {
        item { Input(item.kind.label()+"名称",name) { name=it } }
        item { Button({save(item.copy(name=name.trim()))},enabled=name.isNotBlank()) { Text("保存") } }
    }
}

@Composable
private fun DirectoryPage(dict:List<DirectoryItem>,repo:ContactRepository,submit:Submit,back:()->Unit) {
    var kind by rememberSaveable { mutableStateOf(Kind.HOSPITAL) }
    var hospital by rememberSaveable { mutableStateOf("") }
    var edit by remember { mutableStateOf<DirectoryItem?>(null) }
    val parent=if(kind==Kind.DEPARTMENT) hospital else ""
    if(edit==null) Page("医院、科室与职称",back) {
        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Kind.entries.forEach { k-> FilterChip(kind==k,{kind=k},{Text(k.label())}) }
        } }
        if(kind==Kind.DEPARTMENT) item {
            Choice("所属医院",dict.find { it.id==hospital }?.name.orEmpty(),
                dict.filter { it.kind==Kind.HOSPITAL }.map { it.id to it.name }) { hospital=it }
        }
        item { Button({ edit=DirectoryItem(kind=kind,name="",parent=parent) },enabled=kind!=Kind.DEPARTMENT || hospital.isNotEmpty()) {
            Text("新建"+kind.label())
        } }
        items(dict.filter { it.kind==kind && it.parent==parent },key={it.id}) { item->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(item.name+(if(item.active) "" else "（已停用）"),Modifier.weight(1f))
                TextButton({edit=item}) { Text("编辑") }
                TextButton({submit { repo.saveItem(item.copy(active=!item.active)) }}) { Text(if(item.active) "停用" else "启用") }
            }
        }
    }
    edit?.let { item-> ItemEditor(item,{edit=null}) { updated->submit { repo.saveItem(updated); edit=null } } }
}

@Composable
private fun FieldsPage(fields:List<FieldDefinition>,repo:ContactRepository,submit:Submit,back:()->Unit) {
    var editing by remember { mutableStateOf<FieldDefinition?>(null) }
    var removing by remember { mutableStateOf<FieldDefinition?>(null) }
    if(editing==null) Page("客户自定义字段",back) {
        item { Button({editing=FieldDefinition(position=(fields.maxOfOrNull { it.position }?:0)+1)}) { Text("添加字段") } }
        items(fields,key={it.id}) { f->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text(f.name,style=MaterialTheme.typography.titleMedium)
                Text(f.type.label+" · 顺序 "+f.position+(if(f.required) " · 必填" else "")+(if(f.visible) "" else " · 已隐藏"))
                Row {
                    TextButton({editing=f}) { Text("编辑") }
                    TextButton({removing=f}) { Text("删除") }
                }
            } }
        }
    }
    editing?.let { original->
        var f by remember(original) { mutableStateOf(original) }
        var rank by remember(original) { mutableStateOf(original.position.toString()) }
        BackHandler { editing=null }
        Page("字段设置",{editing=null}) {
            item { Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Input("字段名称",f.name) { f=f.copy(name=it) }
                Choice("字段类型",f.type.label,FieldType.entries.map { it.name to it.label }) { f=f.copy(type=FieldType.valueOf(it)) }
                if(f.type==FieldType.SINGLE || f.type==FieldType.MULTIPLE)
                    Input("选项，每行一个",f.options,multi=true) { f=f.copy(options=it) }
                if(f.type==FieldType.SECRET) Text("本机加密。卸载应用会丢失密钥，当前版本还未开放备份。")
                Toggle("必填",f.required) { f=f.copy(required=it,visible=it || f.visible) }
                Toggle("显示",f.visible) { f=f.copy(visible=it,required=it && f.required) }
                Input("显示顺序，数字小的在前",rank) { rank=it }
            } }
            item { Button({submit { repo.field(f.copy(position=rank.toInt()));editing=null }},
                enabled=f.name.isNotBlank() && rank.toIntOrNull()!=null) { Text("保存") } }
            item { TextButton({editing=null}) { Text("取消") } }
        }
    }
    removing?.let { f->AlertDialog({removing=null},title={Text("删除字段“"+f.name+"”？")},
        confirmButton={TextButton({removing=null;submit { repo.deleteField(f) }}) { Text("删除") }},
        dismissButton={TextButton({removing=null}) { Text("取消") }}) }
}
