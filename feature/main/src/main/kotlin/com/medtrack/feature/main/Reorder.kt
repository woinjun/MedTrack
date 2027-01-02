package com.medtrack.feature.main

import android.icu.text.Transliterator
import android.util.LruCache
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.medtrack.data.OrderList
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.tween

private val transliterator by lazy {runCatching {Transliterator.getInstance("Han-Latin; NFD; [:Nonspacing Mark:] Remove; NFC; Lower")}.getOrNull()}
private val aliases=LruCache<String,Pair<String,String>>(2048)
private val separators=Regex("[^a-z0-9]+")
internal fun String.matchesSearch(query:String):Boolean {
    val q=query.trim().lowercase()
    if(contains(q,true))return true
    if(q.isEmpty() || q.any {it !in 'a'..'z' && it !in '0'..'9'})return false
    val keys=aliases.get(this)?:run {
        val syllables=transliterator?.transliterate(this).orEmpty().split(separators)
        (syllables.joinToString("") to syllables.joinToString(""){it.take(1)}).also {aliases.put(this,it)}
    }
    return q in keys.first || q in keys.second
}

internal typealias Writer=(OrderList,List<String>,List<String>,()->Unit)->Unit
internal val LocalWriter=staticCompositionLocalOf<Writer?> { null }

internal class DragOrder<T>(
    val scroll:LazyListState, val source:List<T>, val id:(T)->String, val group:(T)->String,
    val kind:OrderList, val writer:Writer?
){
    var rows by mutableStateOf(source)
    var active by mutableStateOf<String?>(null)
    private var original=source
    private var section=""
    private var center by mutableFloatStateOf(0f)
    private var pointer by mutableFloatStateOf(0f)
    private var index=-1
    private var headerSize=0

    fun start(y:Float):Boolean {
        val info=scroll.layoutInfo.visibleItemsInfo.firstOrNull {y>=it.offset && y<it.offset+it.size}?:return false
        index=rows.indexOfFirst {id(it)==info.key}
        if(index<0)return false
        headerSize=info.index-index
        original=rows
        section=group(rows[index])
        center=info.offset+info.size/2f
        pointer=y
        active=id(rows[index])
        return true
    }

    fun move(delta:Float){
        pointer+=delta
        center+=delta
        place()
    }

    // Work in visible coordinates. Wait for the lazy list to adopt a move
    // before treating its offsets as the basis for the next one.
    private fun place(){
        val visible=scroll.layoutInfo.visibleItemsInfo
        val current=visible.firstOrNull {it.key==active}?:return
        if(current.index!=index+headerSize)return
        val offset=center-current.offset-current.size/2f
        if(offset==0f)return
        val down=offset>0
        val boundary=center+(if(down)current.size/2f else -current.size/2f)
        var destination=index
        for(info in visible){
            val target=info.index-headerSize
            if(target !in rows.indices || (if(down)target<=index else target>=index))continue
            val mid=info.offset+info.size/2f
            if(if(down)boundary<=mid else boundary>=mid)continue
            val row=rows[target]
            if(info.key!=id(row) || group(row)!=section)continue
            destination=if(down)maxOf(destination,target) else minOf(destination,target)
        }
        if(destination==index)return
        val first=scroll.firstVisibleItemIndex
        if(current.index==first || destination+headerSize==first)
            scroll.requestScrollToItem(first,scroll.firstVisibleItemScrollOffset)
        rows=rows.toMutableList().apply {add(destination,removeAt(index))}
        index=destination
    }

    fun finish(cancel:Boolean){
        if(active==null)return
        active=null
        if(cancel){rows=original;return}
        fun ids(list:List<T>)=list.filter {group(it)==section}.map(id)
        if(rows!=original)writer?.invoke(kind,ids(original),ids(rows)){rows=source}
    }

    private fun edgeFactor(edge:Float):Float {
        val layout=scroll.layoutInfo
        val remaining=layout.viewportEndOffset-layout.viewportStartOffset-pointer
        return when {
            pointer<edge -> (pointer/edge-1f).coerceAtLeast(-1f)
            remaining<edge -> (1f-remaining/edge).coerceAtMost(1f)
            else -> 0f
        }
    }

    private suspend fun autoScroll(edge:Float){
        snapshotFlow {edgeFactor(edge).compareTo(0f)}.collectLatest {direction->
            if(direction==0)return@collectLatest
            var previous=withFrameNanos {it}
            while(active!=null){
                val now=withFrameNanos {it}
                val factor=edgeFactor(edge)
                if(active==null || factor==0f)break
                val next=index+direction
                if(next !in rows.indices || group(rows[next])!=section)break
                val seconds=(now-previous).coerceAtMost(32_000_000L)/1_000_000_000f
                previous=now
                if(scroll.scrollBy(edge*8f*factor*seconds)==0f)break
                place()
            }
        }
    }
    @Composable fun Cell(scope:LazyItemScope,key:String,body:@Composable ()->Unit){
        val style=if(active==key) Modifier.zIndex(1f).graphicsLayer {
            val info=scroll.layoutInfo.visibleItemsInfo.firstOrNull {it.key==key}
            translationY=if(info==null)0f else center-info.offset-info.size/2f
            scaleX=1.02f
            scaleY=1.02f
            shape=paperShape
            shadowElevation=10.dp.toPx()
        } else with(scope){Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=tween(150))}
        Box(style){body()}
    }
    @Composable fun Modifier.gesture():Modifier {
        if(writer==null)return this
        val feedback=LocalHapticFeedback.current
        val edge=with(androidx.compose.ui.platform.LocalDensity.current){56.dp.toPx()}
        LaunchedEffect(this@DragOrder,active){
            if(active!=null)autoScroll(edge)
        }
        return pointerInput(this@DragOrder){
            detectDragGesturesAfterLongPress(
                onDragStart={if(start(it.y))feedback.performHapticFeedback(HapticFeedbackType.LongPress)},
                onDragCancel={finish(true)},onDragEnd={finish(false)}
            ){change,delta->if(active!=null){change.consume();move(delta.y)}}
        }
    }
}

@Composable internal fun <T> orderFor(rows:List<T>,kind:OrderList,enabled:Boolean,id:(T)->String,group:(T)->String={""}):DragOrder<T>{
    val writer=LocalWriter.current
    val state=rememberLazyListState()
    return remember(rows,kind,enabled){DragOrder(state,rows,id,group,kind,writer.takeIf {enabled})}
}
