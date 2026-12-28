package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.time.*

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag

private val accents=mapOf("BLUE" to "湖蓝","TEAL" to "青绿","VIOLET" to "紫罗兰")
private val fonts=mapOf(90 to "紧凑 90%",100 to "标准 100%",115 to "大号 115%",130 to "特大 130%")
private val sizes=mapOf("SMALL" to "小","MEDIUM" to "中","LARGE" to "大")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardEditor(board:Board,repo:DashboardRepository,back:()->Unit) {
    val scope=rememberCoroutineScope()
    val list=rememberLazyListState()
    var saving by remember {mutableStateOf(false)}
    var failed by remember {mutableStateOf(false)}
    var reset by remember {mutableStateOf(false)}
    var edit by rememberSaveable {mutableStateOf("")}
    var moving by remember {mutableStateOf("")}
    var landing by remember {mutableStateOf("")}
    val look=board.look
    fun save(next:Board) {
        if(saving) return
        saving=true
        scope.launch {
            try {repo.save(next)}
            catch(e:CancellationException) {throw e}
            catch(_:Exception) {failed=true}
            finally {saving=false}
        }
    }
    fun update(t:Tile)=save(board.copy(tiles=board.tiles.map {if(it.id==t.id) t else it}))
    Scaffold(topBar={TopAppBar(title={Text("看板组件与个性化")},
        navigationIcon={IconButton(back) {Icon(Icons.AutoMirrored.Outlined.ArrowBack,"返回")}},
        actions={TextButton({reset=true}) {Text("恢复默认")}})}) {padding->
        LazyColumn(Modifier.padding(padding).fillMaxSize(),state=list,contentPadding=PaddingValues(16.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item {
                Text("个性化",style=MaterialTheme.typography.titleMedium)
                Choice("主题颜色",accents[look.color].orEmpty(),accents.toList()) {save(board.copy(look=look.copy(color=it)))}
                Choice("字体大小",fonts[look.font].orEmpty(),fonts.map {it.key.toString() to it.value}) {save(board.copy(look=look.copy(font=it.toInt())))}
                Choice("默认周期",periods[look.period].orEmpty(),periods.toList()) {save(board.copy(look=look.copy(period=it)))}
            }
            item {
                Text("组件 · 已显示 "+board.tiles.count {it.visible},style=MaterialTheme.typography.titleMedium)
                Text("长按左侧手柄拖动，松开后保存。点名称调整尺寸、周期或移除。",style=MaterialTheme.typography.bodySmall)
                val absent=tileNames.filterKeys {key->board.tiles.none {it.type==key}}
                if(absent.isNotEmpty()) Choice("添加组件","选择组件",absent.toList()) {save(board.copy(tiles=board.tiles+defaultTile(it)))}
                if(saving) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            items(board.tiles,key={it.id}) {t->
                val i=board.tiles.indexOf(t)
                val name=tileNames.getValue(t.type)
                val bg=when(t.id) {
                    landing->MaterialTheme.colorScheme.primaryContainer
                    moving->MaterialTheme.colorScheme.secondaryContainer
                    else->MaterialTheme.colorScheme.surfaceContainer
                }
                Card(colors=CardDefaults.cardColors(containerColor=bg)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DragHandle,"拖动"+name,Modifier.size(44.dp).pointerInput(board,t.id) {
                            var y=0f
                            detectDragGesturesAfterLongPress(onDragStart={
                                moving=t.id;landing=t.id
                                val row=list.layoutInfo.visibleItemsInfo.find {it.key==t.id}
                                y=(row?.offset?:0)+(row?.size?:0)/2f
                            },onDragCancel={moving="";landing=""},onDragEnd={
                                val to=board.tiles.indexOfFirst {it.id==landing}
                                moving="";landing=""
                                if(to>=0 && i!=to) save(board.move(i,to))
                            }) {change,delta->
                                change.consume()
                                y+=delta.y
                                val info=list.layoutInfo
                                val edge=44.dp.toPx()
                                val shift=when {
                                    y>info.viewportEndOffset-edge->edge/2
                                    y<info.viewportStartOffset+edge->-edge/2
                                    else->0f
                                }
                                if(shift!=0f) scope.launch {list.scrollBy(shift)}
                                val nearest=info.visibleItemsInfo.filter {it.key is String}.minByOrNull {
                                    kotlin.math.abs(it.offset+it.size/2f-y)
                                }
                                if(nearest!=null) landing=nearest.key.toString()
                            }
                        }.padding(10.dp))
                        Column(Modifier.weight(1f).clickable {edit=t.id}.padding(vertical=14.dp).testTag("edit_"+t.type)) {
                            Text(name,style=MaterialTheme.typography.titleSmall)
                            val period=when {
                                t.type in snapshots->"当前"
                                t.periodRule=="ALL"->"累计"
                                else->periods[t.periodRule]?:"跟随默认"
                            }
                            Text(sizes[t.sizePreset]+" · "+period,style=MaterialTheme.typography.bodySmall)
                        }
                        IconButton({save(board.move(i,i-1))},enabled=i>0) {Icon(Icons.Outlined.KeyboardArrowUp,"上移"+name)}
                        IconButton({save(board.move(i,i+1))},enabled=i<board.tiles.lastIndex) {Icon(Icons.Outlined.KeyboardArrowDown,"下移"+name)}
                        IconButton({update(t.copy(visible=!t.visible))}) {
                            Icon(if(t.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,(if(t.visible) "隐藏" else "显示")+name)
                        }
                    }
                }
            }
        }
    }
    board.tiles.find {it.id==edit}?.let {t->
        var size by rememberSaveable(t.id) {mutableStateOf(t.sizePreset)}
        var period by rememberSaveable(t.id) {mutableStateOf(t.periodRule)}
        val choices=listOf("DEFAULT" to "跟随默认")+periods.toList()+
            if(t.type in setOf("DUE","SETTLED","PENDING")) listOf("ALL" to "累计") else emptyList()
        AlertDialog({edit=""},title={Text(tileNames.getValue(t.type))},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Choice("尺寸",sizes[size].orEmpty(),sizes.toList()) {size=it}
                if(t.type !in snapshots) Choice("统计周期",choices.toMap()[period].orEmpty(),choices) {period=it}
                else Text("该组件显示当前状态。")
                TextButton({save(board.copy(tiles=board.tiles-t));edit=""}) {Text("移除组件",color=MaterialTheme.colorScheme.error)}
            }
        },confirmButton={Button({update(t.copy(sizePreset=size,periodRule=period));edit=""}) {Text("应用")}},
            dismissButton={TextButton({edit=""}) {Text("取消")}})
    }
    if(reset) AlertDialog({reset=false},title={Text("恢复默认布局？")},text={Text("重置组件顺序、显示、尺寸及周期。保留字体、颜色和业务记录。")},
        confirmButton={TextButton({reset=false;save(Board(look.copy(period="MONTH")))}) {Text("恢复")}},
        dismissButton={TextButton({reset=false}) {Text("取消")}})
    if(failed) AlertDialog({failed=false},text={Text("保存失败，请检查本机存储后重试。")},
        confirmButton={TextButton({failed=false}) {Text("关闭")}})
}
