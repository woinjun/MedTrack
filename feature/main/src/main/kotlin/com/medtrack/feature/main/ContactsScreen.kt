package com.medtrack.feature.main
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.medtrack.data.ContactRepository
import com.medtrack.data.DuplicateContact
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

private fun stamp(ms:Long)=SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.CHINA).format(Date(ms))
private fun String.mask()=if(length>=7) take(3)+" **** "+takeLast(3) else "••••"
internal typealias Submit = (suspend ()->Unit)->Unit

@Composable
internal fun Input(label:String,v:String,secret:Boolean=false,multi:Boolean=false,decimals:Int?=null,focus:((Boolean)->Unit)?=null,change:(String)->Unit) {
    if(decimals!=null){
        var field by remember {mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(v))}
        val current=if(field.text==v)field else androidx.compose.ui.text.input.TextFieldValue(v)
        OutlinedTextField(current,{input->
            val raw=input.text.replace('。','.').replace('．','.')
            val clean=decimalValue(raw,decimals)
            if(clean!=null){
                field=if(clean==input.text)input else androidx.compose.ui.text.input.TextFieldValue(clean,androidx.compose.ui.text.TextRange(clean.length))
                change(clean)
            }
        },Modifier.fillMaxWidth().testTag(label).onFocusChanged {
            if(it.isFocused)field=current.copy(selection=androidx.compose.ui.text.TextRange(0,v.length))
        },label={Text(label)},singleLine=true,shape=paperShape,
        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal),
        colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=MaterialTheme.colorScheme.surface,focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant))
        return
    }
    OutlinedTextField(v,change,Modifier.fillMaxWidth().testTag(label).onFocusChanged {focus?.invoke(it.isFocused)},label={Text(label)},singleLine=!multi,
        shape=paperShape,colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=MaterialTheme.colorScheme.surface,focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant),minLines=if(multi) 3 else 1, visualTransformation=if(secret) PasswordVisualTransformation() else VisualTransformation.None)
}

@Composable
internal fun Choice(title:String,selected:String,options:List<Pair<String,String>>,pick:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({open=true},Modifier.fillMaxWidth().heightIn(min=50.dp),shape=paperShape,colors=ButtonDefaults.outlinedButtonColors(containerColor=MaterialTheme.colorScheme.surface),border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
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
    val ctx=LocalContext.current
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
                catch(e:Exception) { Diagnostics.record(ctx,"contact.save",e);error="操作失败，请检查本机存储、密钥或重复名称。" }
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
        "customers" -> CustomerDirectory(rows,dict,false,back,{go("customer")}){go("detail/"+it)}
        else -> {
            val values by remember(id) { repo.values(id.orEmpty()) }.collectAsState(initial=null)
            val saved=values?.associateBy { it.fieldId } ?: return
            if(path=="detail/{id}" && c!=null) {
                var action by remember { mutableStateOf("") }
                val history by remember(c.id) { repo.history(c.id) }.collectAsState(emptyList())
                Page("客户详情",back) {
                    item {Paper {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){BadgeIcon(DoctorMark,true);Text(c.name,style=MaterialTheme.typography.headlineSmall)}
                        Text(listOf(label(c.hospital),label(c.department),label(c.title)).joinToString(" · "))
                        if(c.phone.isNotBlank()) Text(c.phone.mask())
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            if(!c.archived)FilledTonalButton({go("edit/"+c.id)},Modifier.weight(1f)) {Text("编辑")}
                            val ink=if(c.archived)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            Button({action=if(c.archived)"恢复" else "删除"},Modifier.weight(1f),
                                colors=ButtonDefaults.buttonColors(containerColor=ink.copy(.09f),contentColor=ink)){
                                Text(if(c.archived)"恢复医生" else "删除")
                            }
                        }
                    }}
                    item {Button({go("account/"+c.id)},Modifier.fillMaxWidth().heightIn(min=64.dp),shape=paperShape){
                        Icon(androidx.compose.material.icons.Icons.Outlined.AccountBalanceWallet,null,Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("个人账本",fontSize=18.sp,fontWeight=FontWeight.Bold)
                    }}
                    item {Paper {
                        Text("备注",fontWeight=FontWeight.SemiBold)
                        if(c.note.isBlank())Caption("暂无备注") else Text(c.note)
                    }}
                    items(fields.filter { it.visible }) { f->
                        val v=saved[f.id]
                        if(v!=null && f.type==FieldType.SECRET) SecretRow(f.name,v,repo,submit)
                        else Paper {Caption(f.name);Text(v?.value?.replace("\n","、") ?: "—")}
                    }
                    item {Paper {
                        Strip("归属历史"){Caption("共 "+history.size+" 条")}
                        history.forEachIndexed {i,h->
                            val current=h.until==null
                            val accent=if(current)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            if(i>0)HorizontalDivider(Modifier.padding(start=22.dp),color=MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                Box(Modifier.padding(top=7.dp).size(10.dp).background(accent,androidx.compose.foundation.shape.CircleShape))
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
                                    Row(verticalAlignment=Alignment.CenterVertically){
                                        Text(h.snapshot,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                                        if(current)Text("当前",Modifier.background(accent.copy(.10f),paperShape).padding(9.dp,3.dp),color=accent,fontSize=12.sp)
                                    }
                                    Caption(stamp(h.since).take(10)+"  —  "+(h.until?.let {stamp(it).take(10)}?:"至今"))
                                }
                            }
                        }
                    }}
                    item {Paper {
                        listOf("创建于" to c.created,"修改于" to c.modified).forEach {(label,date)->
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                                Caption(label)
                                Text(stamp(date),fontSize=14.sp,fontWeight=FontWeight.Medium)
                            }
                        }
                    }}
                }
                if(action.isNotBlank()) AlertDialog({action=""},title={Text(action+"这份档案？")},
                    text={Text(if(c.archived)"恢复「${c.name}」后，可继续录入业务。" else "「${c.name}」无业务记录时将永久删除。有关联账目的客户会移出在册名单，保留历史记录与余额，可从已删除名单恢复。")},
                    confirmButton={TextButton({action="";submit {if(c.archived)repo.archive(c) else repo.removeProfile(c);back()}}) { Text("确认"+action) }},
                    dismissButton={TextButton({action=""}) { Text("取消") }})
            } else {
                val initial=remember { c?:Customer() }
                var person by remember { mutableStateOf(initial) }
                val edits=remember { mutableStateMapOf<String,String>() }
                var discard by remember { mutableStateOf(false) }
                val original=remember {listOf(names[initial.hospital].orEmpty(),names[initial.department].orEmpty(),names[initial.title].orEmpty())}
                val labels=remember {original.toMutableStateList()}
                var bulk by rememberSaveable {mutableStateOf(false)}
                var raw by remember {mutableStateOf("")}
                var leaving by remember {mutableStateOf(false)}
                fun exit(){
                    if(leaving || busy)return
                    leaving=true
                    discard=false
                    back()
                }
                fun leave(){
                    if(leaving || busy || discard || duplicate)return
                    val changed=edits.any {(key,v)->
                        val secret=fields.any {it.id==key && it.type==FieldType.SECRET}
                        if(secret)v.isNotEmpty() else v!=saved[key]?.value.orEmpty()
                    }
                    if(person!=initial || changed || labels.toList()!=original || raw.isNotBlank())discard=true else exit()
                }
                fun save(confirmed:Boolean){submit {repo.saveNamed(person,labels[0],labels[1],labels[2],edits.filterKeys {key->fields.any {it.id==key && it.visible}},confirmed);back()}}
                var managingFields by remember {mutableStateOf(false)}
                if(managingFields){
                    BackHandler {managingFields=false}
                    FieldsPage(fields,repo,submit){managingFields=false}
                } else if(bulk) BatchContacts(repo,raw,{raw=it},{v->
                    person=person.copy(name=v[0],phone=v[4],note=v[5])
                    repeat(3){labels[it]=v[it+1]}
                    raw="";bulk=false
                },{if(raw.isBlank() && person==initial && labels.toList()==original && edits.isEmpty())leave() else bulk=false}) else {
                BackHandler {leave()}
                Page(if(c==null) "新增客户" else "编辑客户",{if(!busy) leave()}) {
                    if(c==null)item {OutlinedButton({bulk=true},Modifier.fillMaxWidth(),enabled=!busy && person==initial && labels.toList()==original && edits.isEmpty()){Text("粘贴名单，智能识别")}}
                    item { Input("姓名 *",person.name) { person=person.copy(name=it) } }
                    item { Input("手机号",person.phone) { person=person.copy(phone=it) } }
                    items(listOf(Kind.HOSPITAL,Kind.DEPARTMENT,Kind.TITLE)){k->
                        val i=when(k){Kind.HOSPITAL->0;Kind.DEPARTMENT->1;else->2}
                        val parent=if(i==1)dict.find {it.kind==Kind.HOSPITAL && it.name==labels[0].trim()}?.id else ""
                        var focused by remember {mutableStateOf(false)}
                        val manager=LocalFocusManager.current
                        val suggestions=dict.filter {it.active && it.kind==k && it.parent==parent && it.name.contains(labels[i]) && it.name!=labels[i]}
                        Input(if(i==0)"医院名称" else if(k==Kind.DEPARTMENT)"科室" else "职称",labels[i],focus={focused=it}){labels[i]=it}
                        if(focused && suggestions.isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState())){
                            suggestions.take(15).forEach {a->TextButton({labels[i]=a.name;manager.clearFocus()}){Text(a.name)}}
                        }
                    }
                    item { Input("备注",person.note,multi=true) { person=person.copy(note=it) } }
                    item {MenuRow("客户自定义字段",androidx.compose.material.icons.Icons.Outlined.Tune){managingFields=true}}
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
                }
                if(duplicate || discard) AlertDialog({duplicate=false;discard=false},title={Text(if(duplicate) "已有同名或同手机号客户，仍要保存？" else "放弃本次修改？")},
                    confirmButton={TextButton({if(duplicate) {duplicate=false;save(true)} else exit()}) { Text("确认") }},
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
                if(f.type==FieldType.SECRET) Text("本机加密。卸载前请先创建加密备份并妥善保管备份密码。")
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

internal fun decimalValue(raw:String,scale:Int):String? {
    if(raw.isEmpty())return ""
    if(raw.any {it !in '0'..'9' && it!='.'} || raw.count {it=='.'}>1 || raw.substringAfter('.', "").length>scale)return null
    val whole=raw.substringBefore('.').trimStart('0').ifEmpty {"0"}
    return if('.' in raw)whole+"."+raw.substringAfter('.') else whole
}
