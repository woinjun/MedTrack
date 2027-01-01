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
import com.medtrack.data.*
import com.medtrack.database.*
import kotlinx.coroutines.*

internal val Kind.terminalLabel get()=if(this==Kind.PHARMACY)"药店" else "医院"
internal val Kind.terminalIcon get()=if(this==Kind.PHARMACY)PharmacyMark else HospitalMark
private val DirectoryItem.visibleTerminal get()=kind!=Kind.PHARMACY || !isPharmacyHeader(name)
private val kinds=listOf(Kind.HOSPITAL,Kind.PHARMACY)

@Composable
internal fun TerminalManager(repo:ContactRepository,initial:Kind,back:()->Unit){
    val d=LocalDesk.current
    var type by rememberSaveable {mutableIntStateOf(kinds.indexOf(initial))}
    val kind=if(d.mode.channels)kinds[type] else Kind.HOSPITAL
    val label=kind.terminalLabel
    var query by rememberSaveable{mutableStateOf("")}
    var edit by remember {mutableStateOf<DirectoryItem?>(null)}
    var status by remember {mutableStateOf<DirectoryItem?>(null)}
    val list=d.directory.filter {it.visibleTerminal && it.kind==kind && (it.name.matchesSearch(query) || kind==Kind.PHARMACY && it.hospitalIds.any {id->d.names[id].orEmpty().matchesSearch(query)})}.sortedByDescending {it.active}
    val clientCounts=remember(d.people){d.people.asSequence().filterNot {it.archived}.groupingBy {it.hospital}.eachCount()}
    val storeCounts=remember(d.directory){d.directory.asSequence()
        .filter {it.visibleTerminal && it.kind==Kind.PHARMACY && it.active}
        .flatMap {it.hospitalIds.asSequence()}.groupingBy {it}.eachCount()}
    val order=orderFor(list,if(kind==Kind.HOSPITAL)com.medtrack.data.OrderList.HOSPITALS else com.medtrack.data.OrderList.PHARMACIES,query.isBlank(),{it.id},{it.active.toString()})
    Page("终端管理",back,order){
        item {ManagementSearch("搜索终端",query){query=it}}
        if(d.mode.channels)item {Segments(listOf("医院","药店"),type){type=it}}
        item {Strip(label+" · "+list.size){
            Button({edit=DirectoryItem(kind=kind,name=query.trim())}){
                Icon(Icons.Outlined.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text("新增"+label)
            }
        }}
        if(list.isEmpty())item {Caption("没有匹配的"+label)}
        items(order.rows,key={it.id}){row->order.Cell(this,row.id){
            val info=if(kind==Kind.PHARMACY)row.hospitalIds.mapNotNull {d.names[it]}.joinToString("、").ifBlank {"未关联医院"} else {
                val clients=clientCounts[row.id]?:0
                val stores=storeCounts[row.id]?:0
                "$clients 位客户"+if(d.mode.channels)" · $stores 家药店" else ""
            }
            val subtitle=listOfNotNull(info,if(!row.active)"已停用" else null).joinToString(" · ")
            LineWithAction(row.name,subtitle,"",kind.terminalIcon,{edit=row}){
                IconButton({status=row}){Icon(Icons.Outlined.MoreHoriz,row.name+"管理选项",tint=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
        }
        }
    }
    status?.let {row->
        val action=(if(row.active)"停用" else "恢复")+row.kind.terminalLabel
        val scope=rememberCoroutineScope()
        var busy by remember(row){mutableStateOf(false)}
        var error by remember(row){mutableStateOf("")}
        AlertDialog({if(!busy)status=null},title={Text(action)},text={
            Text(error.ifEmpty {if(row.active)"停用「"+row.name+"」后，录入时将无法选择该终端。历史账目会保留。" else "恢复「"+row.name+"」后可重新选择该终端。"})
        },confirmButton={TextButton({
            busy=true
            scope.launch {
                try {repo.saveItem(row.copy(active=!row.active));status=null}
                catch(e:CancellationException){throw e}
                catch(_:Exception){error="操作失败，请重试"}
                finally {busy=false}
            }
        },enabled=!busy){Text(action)}},dismissButton={TextButton({status=null},enabled=!busy){Text("取消")}})
    }
    edit?.let {row->
        val exists=d.directory.any {it.id==row.id}
        var links by remember(row){mutableStateOf(row.hospitalIds)}
        val parent=links.firstOrNull().orEmpty()
        val extra=links.drop(1).joinToString("\n").ifEmpty {null}
        var selecting by remember(row){mutableStateOf(false)}
        var name by remember(row){mutableStateOf(row.name)}
        var error by remember {mutableStateOf("")}
        var busy by remember {mutableStateOf(false)}
        val scope=rememberCoroutineScope()
        fun save(value:DirectoryItem){
            if(busy)return
            busy=true
            scope.launch {
                try {
                    repo.saveItem(value)
                    edit=null;query=""
                }
                catch(e:CancellationException){throw e}
                catch(e:IllegalArgumentException){error=e.message.orEmpty()}
                catch(_:Exception){error="保存失败，请检查名称或重试。"}
                finally {busy=false}
            }
        }
        if(selecting){
            Sheet("关联医院",{selecting=false}){
                var draft by remember {mutableStateOf(links)}
                var search by remember {mutableStateOf("")}
                Input("搜索医院",search){search=it}
                val hospitals=d.directory.filter {it.kind==Kind.HOSPITAL && (it.active || it.id in links) && it.name.matchesSearch(search)}
                Button({links=draft;selecting=false;error=""},Modifier.fillMaxWidth(),enabled=draft.isNotEmpty()){Text("确定关联")}
                LazyColumn(Modifier.heightIn(max=320.dp)){
                    if(hospitals.isEmpty())item {Caption("暂无匹配医院，请先在医院列表新增")}
                    items(hospitals,key={it.id}){h->
                        Line(h.name,"",if(h.id in draft)"已选" else "",if(h.id in draft)Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked){draft=if(h.id in draft)draft-h.id else draft+h.id}
                    }
                }
            }
        }else Sheet((if(exists)"编辑" else "新增")+label,{if(!busy)edit=null}){
            Input(label+"名称",name){name=it;error=""}
            if(kind==Kind.PHARMACY)Selector("关联医院",if(links.size>1)"已选 "+links.size+" 家" else d.names[parent].orEmpty(),Kind.HOSPITAL.terminalIcon){selecting=true}
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
            Button({
                val renamed=row.copy(name=name.trim())
                save(if(row.kind==Kind.PHARMACY)renamed.copy(parent=parent,additionalHospitals=extra) else renamed)
            },Modifier.fillMaxWidth(),enabled=!busy && name.isNotBlank() && (row.kind!=Kind.PHARMACY || parent.isNotEmpty())){
                Text("保存"+label)
            }
        }
    }
}

@Composable
internal fun TerminalPicker(pharmacyOnly:Boolean,allowPharmacy:Boolean,selected:String,close:()->Unit,manage:(Kind)->Unit,hospital:String?=null,pick:(String)->Unit){
    val d=LocalDesk.current
    var query by remember {mutableStateOf("")}
    var filter by remember {mutableIntStateOf(if(pharmacyOnly)2 else 0)}
    val list=d.directory.filter {it.visibleTerminal && it.active && (pharmacyOnly || it.id !in d.excluded) && (!pharmacyOnly || hospital!=null && hospital in it.hospitalIds) && (allowPharmacy || it.kind==Kind.HOSPITAL) && it.kind in kinds && (filter==0 || it.kind==kinds[filter-1]) && it.name.matchesSearch(query)}
    Sheet(if(pharmacyOnly)"选择药店" else "选择终端",close){
        if(pharmacyOnly)Caption(d.names[hospital]?:"请先选择客户")
        if(!pharmacyOnly && allowPharmacy)Segments(listOf("全部","医院","药店"),filter){filter=it}
        Input(if(pharmacyOnly)"搜索药店" else if(allowPharmacy)"搜索医院或药店" else "搜索医院",query){query=it}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            if(pharmacyOnly)TextButton({pick("")}){Text("不选药店")}
            TextButton({manage(if(filter==2)Kind.PHARMACY else Kind.HOSPITAL)}){Text(if(pharmacyOnly)"管理药店" else "管理终端")}
        }
        LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            if(list.isEmpty())item {Caption(if(!pharmacyOnly && d.excluded.isNotEmpty())"没有匹配的进货终端，可在业务管理中勾选。" else "暂无匹配结果，可在终端管理中新增。")}
            items(list,key={it.id}){row->
                Line(row.name,if(pharmacyOnly)"" else row.kind.terminalLabel,if(row.id==selected)"已选" else "",row.kind.terminalIcon){pick(row.id)}
            }
        }
    }
}

@Composable
internal fun Channel(outlet:String?,hospital:String?,go:(String)->Unit,set:(String?)->Unit){
    val d=LocalDesk.current
    var pick by remember {mutableStateOf(false)}
    Selector("药店（选填）",d.names[outlet]?:if(hospital==null)"请先选择客户" else "默认医院",PharmacyMark){
        if(hospital!=null)pick=true
    }
    if(pick)TerminalPicker(true,true,outlet.orEmpty(),{pick=false},{pick=false;go("pharmacies")},hospital){
        set(it.ifBlank {null});pick=false
    }
}
