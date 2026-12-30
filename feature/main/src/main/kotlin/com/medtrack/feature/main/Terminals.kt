package com.medtrack.feature.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medtrack.data.ContactRepository
import com.medtrack.database.*
import kotlinx.coroutines.*

internal val Kind.terminalLabel get()=if(this==Kind.PHARMACY)"药店" else "医院"
internal val Kind.terminalIcon get()=if(this==Kind.PHARMACY)Icons.Outlined.LocalPharmacy else Icons.Outlined.Domain
private val kinds=listOf(Kind.HOSPITAL,Kind.PHARMACY)

@Composable
internal fun TerminalManager(repo:ContactRepository,initial:Kind,back:()->Unit){
    val d=LocalDesk.current
    var type by rememberSaveable {mutableIntStateOf(kinds.indexOf(initial))}
    val kind=if(d.mode.channels)kinds[type] else Kind.HOSPITAL
    val label=kind.terminalLabel
    var query by rememberSaveable(kind){mutableStateOf("")}
    var edit by remember {mutableStateOf<DirectoryItem?>(null)}
    val list=d.directory.filter {it.kind==kind && it.name.contains(query.trim(),true)}.sortedByDescending {it.active}
    Page("终端管理",back){
        if(d.mode.channels)item {Segments(listOf("医院","药店"),type){type=it}}
        item {Input("搜索"+label,query){query=it}}
        item {Strip(label+" · "+list.size){
            Button({edit=DirectoryItem(kind=kind,name=query.trim())}){
                Icon(Icons.Outlined.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text("新增"+label)
            }
        }}
        if(list.isEmpty())item {Caption(if(query.isNotBlank())"没有匹配的"+label else if(type==0)"新增客户时填写的医院也会出现在这里。" else "药店可用于进货，也可在院外纯销时选填。")}
        items(list,key={it.id}){row->
            Line(row.name,if(row.active)"" else "已停用 · 保留历史记录","",kind.terminalIcon){edit=row}
        }
    }
    edit?.let {row->
        val exists=d.directory.any {it.id==row.id}
        var name by remember(row){mutableStateOf(row.name)}
        var error by remember {mutableStateOf("")}
        var busy by remember {mutableStateOf(false)}
        val scope=rememberCoroutineScope()
        fun save(value:DirectoryItem){
            if(busy)return
            busy=true
            scope.launch {
                try {repo.saveItem(value);edit=null;query=""}
                catch(e:CancellationException){throw e}
                catch(e:IllegalArgumentException){error=e.message.orEmpty()}
                catch(_:Exception){error="保存失败，请检查名称或重试。"}
                finally {busy=false}
            }
        }
        Sheet((if(exists)"编辑" else "新增")+label,{if(!busy)edit=null}){
            Input(label+"名称",name){name=it;error=""}
            if(exists)Caption("停用后不再出现在录入选项中，历史账目会保留。")
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
            Button({save(row.copy(name=name.trim()))},Modifier.fillMaxWidth(),enabled=!busy && name.isNotBlank()){Text("保存"+label)}
            if(exists)OutlinedButton({save(row.copy(active=!row.active))},Modifier.fillMaxWidth(),enabled=!busy){
                Text((if(row.active)"停用" else "恢复")+label)
            }
        }
    }
}

@Composable
internal fun TerminalPicker(pharmacyOnly:Boolean,allowPharmacy:Boolean,selected:String,close:()->Unit,manage:(Kind)->Unit,pick:(String)->Unit){
    val d=LocalDesk.current
    var query by remember {mutableStateOf("")}
    var filter by remember {mutableIntStateOf(if(pharmacyOnly)2 else 0)}
    val list=d.directory.filter {it.active && (allowPharmacy || it.kind==Kind.HOSPITAL) && it.kind in kinds && (filter==0 || it.kind==kinds[filter-1]) && it.name.contains(query.trim(),true)}
    Sheet(if(pharmacyOnly)"选择药店" else "选择终端",close){
        if(!pharmacyOnly && allowPharmacy)Segments(listOf("全部","医院","药店"),filter){filter=it}
        Input(if(pharmacyOnly)"搜索药店" else if(allowPharmacy)"搜索医院或药店" else "搜索医院",query){query=it}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            if(pharmacyOnly)TextButton({pick("")}){Text("不指定药店")}
            TextButton({manage(if(filter==2)Kind.PHARMACY else Kind.HOSPITAL)}){Text(if(pharmacyOnly)"管理药店" else "管理终端")}
        }
        LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            if(list.isEmpty())item {Caption("暂无匹配结果，可在终端管理中新增。")}
            items(list,key={it.id}){row->
                Line(row.name,if(pharmacyOnly)"" else row.kind.terminalLabel,if(row.id==selected)"已选" else "",row.kind.terminalIcon){pick(row.id)}
            }
        }
    }
}

@Composable
internal fun Channel(outlet:String?,go:(String)->Unit,set:(String?)->Unit){
    val d=LocalDesk.current
    var pick by remember {mutableStateOf(false)}
    Segments(listOf("院内","院外"),if(outlet==null)0 else 1){set(if(it==0)null else outlet.orEmpty())}
    if(outlet!=null){
        Selector("药店（选填）",d.names[outlet]?:"不指定",Icons.Outlined.LocalPharmacy){pick=true}
        if(pick)TerminalPicker(true,true,outlet,{pick=false},{pick=false;go("pharmacies")}){set(it);pick=false}
    }
}
