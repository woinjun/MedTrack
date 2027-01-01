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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures

private val inks=listOf(0xff2876db,0xff009482,0xffa269d1,0xffdc585d,0xffbc8927,0xff428fa8,0xff8e9838,0xffcd6596,0xff6480a0,0xff784cba).map {Color(it)}
private const val OVERALL="@total"
private class Series(val labels:Map<String,String>,val values:Map<String,LongArray>)

private fun aggregate(d:Desk,metric:Int,dimension:Int,start:YearMonth,end:YearMonth):Series{
    val names=linkedMapOf<String,String>()
    val sums=mutableMapOf<String,LongArray>()
    val n=(end.toTotalMonths()-start.toTotalMonths()+2).toInt()
    val first=start.minusMonths(1).toString()
    val last=end.toString()
    val months=HashMap<String,Int>()
    val base=start.toTotalMonths()
    if(dimension==0){
        for(t in d.terminals(true))names[t.id]=t.name
        if(metric==2)sums[OVERALL]=LongArray(n)
    }
    for(row in if(metric==2)d.performance else d.activity){
        if(row.month<first || row.month>last || metric==0 && row.sale==null || metric==1 && row.order==null)continue
        val i=months.getOrPut(row.month){(YearMonth.parse(row.month).toTotalMonths()-base+1).toInt()}
        val sale=row.sale
        val id=when(dimension){
            1->sale!!.customer
            2->row.hospital+"/"+sale!!.department.orEmpty()
            else->row.terminalKey()
        }
        names.getOrPut(id){when(dimension){
            1->d.name(id)+" · "+sale!!.hospitalName+" "+sale.departmentName
            2->sale!!.hospitalName+" · "+sale.departmentName.ifBlank {"未设科室"}
            else->d.terminalName(id)
        }}
        sums.getOrPut(id){LongArray(n)}[i]+=row.quantity
        if(metric==2)sums.getValue(OVERALL)[i]+=row.quantity
    }
    return Series(names,sums)
}
private fun YearMonth.toTotalMonths()=year*12L+monthValue

internal fun completion(value:Long,target:Long)=java.text.DecimalFormat("0.#").format(value*100.0/target)+"% · "+(if(value>=target)"超出 " else "差 ")+displayQty(kotlin.math.abs(value-target))

@Composable
internal fun Trends(back:()->Unit){
    val d=LocalDesk.current
    var metric by rememberSaveable {mutableIntStateOf(2)}
    var salesDim by rememberSaveable {mutableIntStateOf(0)}
    val dim=if(metric==0)salesDim else 0
    val key=metric*3+dim
    val selections=remember(d.current?.id){mutableStateMapOf<Int,List<String>>()}
    val today=YearMonth.now()
    var first by rememberSaveable {mutableStateOf(today.minusMonths(11).toString())}
    var last by rememberSaveable {mutableStateOf(today.toString())}
    val start=YearMonth.parse(first)
    val end=YearMonth.parse(last)
    val n=(end.toTotalMonths()-start.toTotalMonths()+1).toInt()
    var cursor by remember(first,last){mutableIntStateOf(n-1)}
    var date by remember {mutableIntStateOf(0)}
    var sheet by remember {mutableIntStateOf(0)}
    val series by key(metric,dim,start,end){produceState<Series?>(null,d.activity,d.performance,d.doctors,d.names){
        value=null
        value=withContext(Dispatchers.Default){aggregate(d,metric,dim,start,end)}
    }}
    val data=series
    val chosen=selections[key].orEmpty()
    val overall=metric==2 && chosen.isEmpty()
    val ids=if(overall)listOf(OVERALL) else chosen
    var hidden by remember(key,ids){mutableStateOf(emptySet<String>())}
    var more by remember(key){mutableStateOf(false)}
    val labels=listOf("终端","客户","科室")
    val channels=if(d.mode.purchases || d.productOrders.isNotEmpty())listOf(2,0,1) else listOf(2,0)
    var dates by remember {mutableStateOf(false)}
    var from by remember {mutableStateOf(first)}
    if(dates && date==0)Sheet("选择月份",{dates=false}){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            listOf(3L,6L,12L).forEach {v->TextButton({last=today.toString();first=today.minusMonths(v-1).toString();dates=false}){Text("近"+v+"月")}}
        }
        Line("开始月","",from,Icons.Outlined.DateRange){date=1}
        Line("结束月","",last,Icons.Outlined.DateRange){date=2}
    }
    Page("趋势分析",back){
        item {Segments(channels.map {listOf("纯销","进货","业绩")[it]},channels.indexOf(metric)){metric=channels[it]}}
        item {Paper {
            Strip(d.current?.full.orEmpty()){
                if(metric==0)TextButton({sheet=1}){Text("按"+labels[dim]+" ▾")}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){
                TextButton({from=first;dates=true}){Text(start.cn()+"   至   "+end.cn()+"  ▾")}
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                OutlinedButton({sheet=2},Modifier.weight(1f),enabled=data!=null){
                    Text(if(overall)"全部考核终端 ▾" else "选择"+labels[dim]+"  "+chosen.size+"/10 ▾")
                }
                if(metric==2 && !overall)TextButton({selections.remove(key)}){Text("全部")}
            }
        }}
        if(data!=null && ids.isNotEmpty()){
            val month=start.plusMonths(cursor.toLong())
            val visible=ids.filterNot {it in hidden}
            val focus=visible.singleOrNull()
            val targets=List(n){i->
                val m=start.plusMonths(i.toLong()).toString()
                when {
                    metric!=2 || focus==null->null
                    focus==OVERALL->d.plan.totals[m]
                    else->d.plan.target(m,focus)
                }
            }
            val rows=ids.map {data.values[it]?:LongArray(n+1)}
            item {Paper {
                Strip(month.cn()){TextButton({hidden=emptySet()}){Text("恢复全部")}}
                val max=maxOf(1L,rows.maxOf {it.maxOrNull()?:0L},targets.filterNotNull().maxOrNull()?:0L)
                fun select(x:Float,w:Int){cursor=(x/w*n).toInt().coerceIn(0,n-1)}
                Canvas(Modifier.fillMaxWidth().height(176.dp).padding(vertical=8.dp)
                    .pointerInput(n){detectTapGestures {select(it.x,size.width)}}
                    .pointerInput(n){detectDragGestures {change,_->select(change.position.x,size.width)}}){
                    fun pt(i:Int,v:Long)=Offset(size.width*(i+.5f)/n,size.height*(1-v.toFloat()/max))
                    val grid=Color.Gray.copy(.28f)
                    repeat(4){val y=size.height*it/3;drawLine(grid,Offset(0f,y),Offset(size.width,y))}
                    drawLine(grid,pt(cursor,0),pt(cursor,max),2.dp.toPx())
                    rows.forEachIndexed {j,row->if(ids[j] !in hidden){
                        for(i in 0 until n){
                            val here=pt(i,row[i+1])
                            if(i>0)drawLine(inks[j],pt(i-1,row[i]),here,2.dp.toPx())
                            if(i==cursor || n<16)drawCircle(inks[j],if(i==cursor)5.dp.toPx() else 2.dp.toPx(),here)
                        }
                    }}
                    val dash=PathEffect.dashPathEffect(floatArrayOf(14f,8f))
                    targets.forEachIndexed {i,v->if(v!=null){
                        val color=Color(0xffe89332)
                        drawCircle(color,3.dp.toPx(),pt(i,v))
                        targets.getOrNull(i-1)?.let {drawLine(color,pt(i-1,it),pt(i,v),2.dp.toPx(),pathEffect=dash)}
                    }}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Caption(start.cn());Caption(end.cn())}
                targets[cursor]?.let {Caption("┄ 目标 "+d.qty(it)+" · "+completion(rows[ids.indexOf(focus!!)][cursor+1],it))}
                ids.take(if(more)10 else 5).forEachIndexed {j,id->
                    Row(Modifier.fillMaxWidth().combinedClickable(onClick={
                        hidden=if(id in hidden)hidden-id else if(visible.size==1)emptySet() else hidden+id
                    },onLongClick={hidden=ids.toSet()-id}).padding(vertical=7.dp)){
                        Text("●  ",color=if(id in hidden)Color.Gray else inks[j])
                        Text(if(id==OVERALL)"全部考核终端" else data.labels[id]?:d.names[id]?:"本期无记录",Modifier.weight(1f))
                        Text(d.qty(rows[j][cursor+1]))
                    }
                }
                if(ids.size>5)TextButton({more=!more}){Text(if(more)"收起图例" else "展开全部图例")}
            }}
            item {SectionLabel("月度明细 · "+month.cn())}
            items(ids.size){j->
                val id=ids[j]
                val row=rows[j]
                val v=row[cursor+1]
                val prev=row[cursor]
                Paper {
                    Strip(if(id==OVERALL)"全部考核终端" else data.labels[id]?:"本期无记录"){Text(d.qty(v))}
                    Caption("环比 "+if(prev==0L)"—" else "%+.1f%%".format((v-prev)*100.0/prev))
                    Caption("区间合计 "+d.qty(row.sum()-row[0]))
                }
            }
        }else item {Caption(if(data==null)"正在统计…" else "选择 1～10 个"+labels[dim]+"查看趋势")}
    }
    if(sheet==1)Sheet("按什么查看",{sheet=0}){labels.forEachIndexed {i,t->TextButton({salesDim=i;sheet=0},Modifier.fillMaxWidth()){Text("按"+t)}}}
    if(sheet==2 && data!=null)SelectObjects("选择"+labels[dim],data.labels,chosen.toSet(),{sheet=0},10,
        if(dim==0)data.labels.keys.associateWith {if(it in d.pharmacies || it==UNKNOWN_SHOP)"药店" else "医院"} else emptyMap(),instant=true){
        selections[key]=it.toList()
    }
    if(date!=0)key(date){
        Months(if(date==1)from else maxOf(last,from),close={date=0},minimum=if(date==2)from else null){
            if(date==1){from=it;date=2}
            else {first=from;last=it;dates=false;date=0}
        }
    }
}
