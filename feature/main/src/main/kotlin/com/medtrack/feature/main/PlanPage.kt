package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.Color
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*

internal fun Desk.terminalName(id:String)=if(id==UNKNOWN_SHOP)"未指定药店" else names[id]?:"历史终端"

@Composable
internal fun SelectObjects(title:String,options:Map<String,String>,initial:Set<String>,close:()->Unit,
    limit:Int?=null,groups:Map<String,String> = emptyMap(),instant:Boolean=false,apply:(Set<String>)->Unit){
    var search by remember {mutableStateOf("")}
    var draft by remember {mutableStateOf(initial)}
    val selected=if(instant)initial else draft
    fun choose(next:Set<String>){if(instant)apply(next) else draft=next}
    val matches=remember(search,options,groups){
        options.keys.filter {(options[it].orEmpty()+" "+groups[it].orEmpty()).matchesSearch(search)}.groupBy {groups[it].orEmpty()}
    }
    Sheet(title,close){
        Input("搜索",search){search=it}
        Strip("已选 "+selected.size+(limit?.let {" / "+it}?:"")){
            TextButton({choose(emptySet())}){Text("清空")}
        }
        LazyColumn(Modifier.heightIn(max=310.dp).weight(1f,false)){
            matches.forEach {(label,ids)->
                if(label.isNotBlank() || limit==null)item {
                    Strip(label.ifBlank {"全部"}){
                        if(limit==null){
                            val all=selected.containsAll(ids)
                            TextButton({choose(if(all)selected-ids.toSet() else selected+ids)}){Text(if(all)"取消全选" else "全选")}
                        }
                    }
                }
                items(ids,key={it}){id->
                    val checked=id in selected
                    val enabled=checked || limit==null || selected.size<limit
                    Row(Modifier.fillMaxWidth().clickable(enabled=enabled){choose(if(checked)selected-id else selected+id)}.padding(vertical=12.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        Text(options.getValue(id),Modifier.weight(1f))
                        Checkbox(checked,null,enabled=enabled)
                    }
                }
            }
            if(matches.isEmpty())item {Caption("没有匹配的记录")}
        }
        if(!instant)Button({apply(selected)},Modifier.fillMaxWidth(),enabled=limit==null || selected.isNotEmpty()){Text("确认选择")}
    }
}

@Composable
internal fun PlanPage(repo:SalesRepository,go:(String)->Unit,back:()->Unit){
    val d=LocalDesk.current
    val p=d.current
    if(p==null || !p.active){
        Page("业绩管理",back){item {Line("请先选择在用产品","","",Icons.Outlined.Inventory2){go("products")}}}
        return
    }
    var month by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    key(month,p.id){
        val mode=d.modes.mode(month)
        val base=d.rules.policy(p.id,month)
        val inherited=d.plan.scope(month)
        val activity=d.activityMonths[month].orEmpty()
        val options=remember(d.directory,activity,d.unknownShop,mode.channels,inherited){
            val ids=d.terminals(mode.channels).map {it.id}.toMutableSet()
            if(mode.channels && d.unknownShop)ids.add(UNKNOWN_SHOP)
            for(row in activity)ids.add(row.terminalKey())
            ids.addAll(inherited.orEmpty())
            ids.associateWith {d.terminalName(it)}
        }
        val groups=remember(options,d.pharmacies){options.keys.associateWith {if(it in d.pharmacies || it==UNKNOWN_SHOP)"药店" else "医院"}}
        var selection by remember {mutableStateOf<Set<String>?>(null)}
        val selected=selection?:inherited?:options.keys
        val allTerminals=selection==null && inherited==null
        var source by remember {mutableStateOf<PerformanceRule?>(null)}
        val rule=source?:base
        val effective=mode.resolve(rule)
        var goal by remember {mutableStateOf(d.plan.totals[month]?:0L)}
        var targets by remember {mutableStateOf(d.plan.targets(month))}
        val allocated=selected.sumOf {targets[it]?:0L}
        val delta=goal-allocated
        val trial by produceState<Long?>(null,activity,month,effective,selected,allTerminals){
            value=withContext(Dispatchers.Default){
                activity.sumOf {if(it.matches(effective) && (allTerminals || it.terminalKey() in selected))it.quantity else 0L}
            }
        }
        var picker by remember {mutableStateOf(false)}
        var calendar by remember {mutableStateOf(false)}
        var edit by remember {mutableStateOf<String?>(null)}
        var confirm by remember {mutableStateOf<(() -> Unit)?>(null)}
        var busy by remember {mutableStateOf(false)}
        var error by remember {mutableStateOf("")}
        val scope=rememberCoroutineScope()
        var leave by remember {mutableStateOf(false)}
        var revision by remember {mutableIntStateOf(0)}
        fun persist(){
            revision++
            if(busy)return
            busy=true
            scope.launch(Dispatchers.Main.immediate){
                try {
                    do {
                        val writing=revision
                        repo.savePlan(p.id,month,goal,targets,selection,source)
                    }while(writing!=revision)
                    if(leave)back()
                }catch(e:CancellationException){throw e}
                catch(_:Exception){
                    leave=false;picker=false;selection=null;source=null
                    val fresh=try {repo.loadPlan(p.id)}catch(e:CancellationException){throw e}catch(_:Exception){d.plan}
                    goal=fresh.totals[month]?:0L;targets=fresh.targets(month)
                    error="保存失败，请检查目标和存储空间"
                }finally {busy=false}
            }
        }
        fun close(){if(busy)leave=true else back()}
        val editing=edit
        if(editing!=null){
            val value=if(editing.isEmpty())goal else targets[editing]?:0L
            EditPlanGoal(if(editing.isEmpty())"月度总目标" else options[editing].orEmpty(),p.unit,value,{edit=null}) {q->
                if(editing.isEmpty())goal=q else targets=if(q==0L)targets-editing else targets+(editing to q)
                edit=null;persist()
            }
        }else{
        BackHandler {close()}
        Page("业绩管理",::close){
            item {Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                if(d.products.count {it.active}>1)Box(Modifier.weight(1f)){ProductPicker(!busy,compact=true)}
                Box(Modifier.weight(1f)){PlanSelector(YearMonth.parse(month).cn(),Icons.Outlined.DateRange){if(!busy)calendar=true}}
            }}
            item {Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xff203e78),Color(0xff2867ac))),paperShape).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                CompositionLocalProvider(LocalContentColor provides Color.White){
                Strip("月度总目标"){TextButton({edit=""},colors=ButtonDefaults.textButtonColors(contentColor=Color.White)){Text(d.qty(goal)+"  ",style=MaterialTheme.typography.titleLarge);Icon(Icons.Outlined.Edit,"编辑总目标",Modifier.size(18.dp))}}
                GoalBar(allocated,goal,Color(0xff8fe5ff))
                Strip("已分配 "+d.qty(allocated)){Text(if(delta==0L)"已分配完毕" else (if(delta<0)"超出 " else "待分配 ")+d.qty(kotlin.math.abs(delta)),fontSize=13.sp,color=if(delta<0)Color(0xffffdd98) else Color.White)}
                Strip("业绩试算"){Text(trial?.let {d.qty(it)}?:"…",color=Color(0xffa3eaff),fontWeight=FontWeight.Bold)}
                }
            }}
            item {Paper {
                Strip("考核来源"){Caption("当月起生效")}
                if(mode.purchases){
                    fun paired()=PerformanceRule(p.id,month,if(rule.inside==0)0 else 1,if(rule.outside==0)0 else 1)
                    SourceRow(false,rule.inside){if(it!=rule.inside || !rule.paired){source=paired().copy(inside=it);persist()}}
                    if(mode.channels)SourceRow(true,rule.outside){if(it!=rule.outside || !rule.paired){source=paired().copy(outside=it);persist()}}
                    if(!rule.paired)Caption("沿用历史规则 · "+effective.label(mode.channels))
                }else Caption("纯销")
            }}
            item {Strip("终端指标"){TextButton({picker=true}){Text("考核终端 "+selected.size+"/"+options.size+" ›")}}}
            listOf("医院","药店").forEach {label->
                val ids=options.keys.filter {it in selected && groups[it]==label}
                if(ids.isNotEmpty())item {SectionLabel(label+" · "+d.qty(ids.sumOf {targets[it]?:0L}))}
                items(ids,key={it}){id->
                    Line(options.getValue(id),"",targets[id]?.let {d.qty(it)}?:"未设置",if(label=="医院")HospitalMark else PharmacyMark){edit=id}
                }
            }
            if(selected.isEmpty())item {Caption("本月没有参与考核的终端")}
            item {OutlinedButton({
                val prev=YearMonth.parse(month).minusMonths(1).toString()
                val last=d.plan.totals[prev]
                if(last==null && d.plan.targets(prev).isEmpty())error="上月没有设置目标"
                else {
                    confirm={
                    goal=last?:0L
                    targets=(targets-selected)+selected.mapNotNull {id->d.plan.target(prev,id)?.let {id to it}}
                    persist()}
                }
            },Modifier.fillMaxWidth()){Text("沿用上月目标")}}
        }
        if(calendar)Months(month,close={calendar=false}){calendar=false;month=it}
        if(picker)SelectObjects("考核终端",options,selected,{picker=false},instant=true,groups=groups){selection=it;persist()}
        confirm?.let {action->AlertDialog({confirm=null},title={Text("用上月目标覆盖本月指标？")},
            confirmButton={TextButton({confirm=null;action()}){Text("沿用")}},
            dismissButton={TextButton({confirm=null}){Text("取消")}})}
        Failure(error){error=""}
        }
    }
}

@Composable
internal fun GoalBar(actual:Long,goal:Long,color:Color=MaterialTheme.colorScheme.primary){
    Canvas(Modifier.fillMaxWidth().height(5.dp)){
        drawRect(color.copy(alpha=.14f))
        if(goal>0 && actual>0)drawRect(color,size=size.copy(width=size.width*(actual.toFloat()/goal).coerceAtMost(1f)))
    }
}

@Composable
private fun EditPlanGoal(title:String,unit:String,value:Long,back:()->Unit,save:(Long)->Unit){
    var input by rememberSaveable {mutableStateOf(if(value==0L)"" else amount(value))}
    val q=if(input.isBlank())0L else runCatching {parseAmount(input)}.getOrNull()
    BackHandler {back()}
    Page(title,back){
        item { Paper {
            Input("目标（"+unit+"）",input,decimals=3){input=it}
            Button({q?.let(save)},Modifier.fillMaxWidth(),enabled=q!=null && q<=1000000000000L){Text("确定")}
        }}
    }
}

@Composable
internal fun PlanSelector(text:String,icon:androidx.compose.ui.graphics.vector.ImageVector,action:()->Unit){
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Surface(onClick=action,shape=paperShape,modifier=Modifier.fillMaxWidth().height(58.dp*scale)){
        BoxWithConstraints(Modifier.fillMaxSize()){
            val showIcon=maxWidth>=138.dp*scale
            val narrow=maxWidth<166.dp*scale
            Row(Modifier.fillMaxSize().padding(horizontal=if(narrow)6.dp else 10.dp),
                horizontalArrangement=Arrangement.spacedBy(if(narrow)4.dp else 7.dp),verticalAlignment=Alignment.CenterVertically){
                if(showIcon)Icon(icon,null,Modifier.size(if(narrow)18.dp else 21.dp),tint=MaterialTheme.colorScheme.primary)
                Text(text,Modifier.weight(1f),maxLines=1,softWrap=false,fontSize=if(narrow)14.sp else 15.sp,
                    fontWeight=FontWeight.SemiBold,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ChevronRight,null,Modifier.size(14.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
