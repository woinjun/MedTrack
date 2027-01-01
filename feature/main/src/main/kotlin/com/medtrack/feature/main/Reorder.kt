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
    private var center=0f
    private var translation by mutableFloatStateOf(0f)
    private fun item()=scroll.layoutInfo.visibleItemsInfo.find {it.key==active}

    fun start(y:Float):Boolean {
        val key=scroll.layoutInfo.visibleItemsInfo.find {y>=it.offset && y<it.offset+it.size}?.key ?:return false
        val row=rows.find {id(it)==key}?:return false
        section=group(row)
        original=rows
        active=id(row)
        translation=0f
        center=item()!!.let {it.offset+it.size/2f}
        return true
    }
    fun move(delta:Float){
        val current=item()?:return
        center+=delta
        translation=center-current.offset-current.size/2f
        val target=scroll.layoutInfo.visibleItemsInfo.find {
            center>=it.offset && center<it.offset+it.size
        }?:return
        if(target.key==active)return
        val from=rows.indexOfFirst {id(it)==active}
        val to=rows.indexOfFirst {id(it)==target.key && group(it)==section}
        if(to<0 || from<0 || target.index-current.index!=to-from)return
        rows=rows.toMutableList().apply {add(to,removeAt(from))}
    }
    fun finish(cancel:Boolean){
        if(active==null)return
        active=null
        if(cancel){rows=original;return}
        fun ids(list:List<T>)=list.filter {group(it)==section}.map(id)
        if(rows!=original)writer?.invoke(kind,ids(original),ids(rows)){rows=source}
    }
    suspend fun tick(edge:Float){
        val layout=scroll.layoutInfo
        val dy=when{
            center<edge ->center-edge
            center>layout.viewportEndOffset-edge ->center-layout.viewportEndOffset+edge
            else->0f
        }
        if(dy!=0f && item()!=null && scroll.layoutInfo.visibleItemsInfo.let {items->
            val edgeItem=if(dy<0)items.firstOrNull() else items.lastOrNull()
            rows.any {id(it)==edgeItem?.key && group(it)==section}
        })scroll.scrollBy(dy.coerceIn(-edge,edge)*0.14f)
        move(0f)
    }
    @Composable fun cell(scope:LazyItemScope,key:String,body:@Composable ()->Unit){
        val style=if(active==key) Modifier.zIndex(1f).graphicsLayer {
            translationY=translation
            scaleX=1.02f
            scaleY=1.02f
            shape=paperShape
            shadowElevation=10.dp.toPx()
        } else with(scope){Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null)}
        Box(style){body()}
    }
    @Composable fun gesture():Modifier {
        if(writer==null)return Modifier
        val feedback=LocalHapticFeedback.current
        val edge=with(androidx.compose.ui.platform.LocalDensity.current){56.dp.toPx()}
        LaunchedEffect(this,active){
            while(active!=null){withFrameNanos {};if(active!=null)tick(edge)}
        }
        return Modifier.pointerInput(this){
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
