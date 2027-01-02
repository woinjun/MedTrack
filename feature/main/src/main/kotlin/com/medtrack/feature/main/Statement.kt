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

import android.content.*
import android.graphics.Bitmap
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import java.io.File

@Composable
internal fun ShareAction(open:()->Unit){
    IconButton(open){Icon(Icons.Outlined.Share,"分享对账单",tint=MaterialTheme.colorScheme.primary)}
}

internal fun LedgerEvent.description(d:Desk,p:Product,names:Boolean,privateView:Boolean=false):String {
    val s=sale
    if(s==null)return listOfNotNull(date,method.takeIf {kind==1 && it.isNotBlank()},related?.takeIf {names}?.let {d.name(it)}).joinToString(" · ")
    val channel=if(privateView && d.mode.channels && d.modes.mode(s.month).channels)" · "+(s.shop?.ifBlank {"药店"}?:"医院") else ""
    return (s.day?:s.month)+(s.through?.let {" 至 "+it}?:"")+channel+" · "+displayQty(s.quantity)+p.unit+(price?.let {" × "+displayMoney(it)}?:"")
}

private data class PrintRow(val kind:Int,val label:String,val text:String,val amount:String,val summary:Boolean=false)
private data class Receipt(val title:String,val affiliation:String,val product:String,val dates:String,val data:StatementData,val partial:Boolean,val rows:List<PrintRow>){
    // A total and its first detail always travel together.
    val pages=buildList<List<PrintRow>> {
        var page=mutableListOf<PrintRow>()
        for(row in rows){
            if(page.size==14 || row.summary && page.size==13){
                add(page)
                page=mutableListOf()
            }
            page.add(row)
        }
        if(page.isNotEmpty())add(page)
    }
    fun height(index:Int)=464+pages[index].size*114
    fun bitmap(index:Int):Bitmap {
        val page=pages[index]
        val height=height(index)
        val image=createBitmap(920,height)
        val canvas=android.graphics.Canvas(image)
        canvas.drawColor(0xfff2f6fc.toInt())
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        val navy=0xff183766.toInt()
        val muted=0xff536887.toInt()
        fun text(value:String,x:Int,y:Int,size:Int,color:Int=navy,right:Boolean=false,width:Int=822,center:Boolean=false,bold:Boolean=false){
            paint.color=color
            paint.textSize=size.toFloat()
            paint.isFakeBoldText=bold
            paint.textAlign=when {center->Paint.Align.CENTER;right->Paint.Align.RIGHT;else->Paint.Align.LEFT}
            val count=paint.breakText(value,true,width.toFloat(),null)
            canvas.drawText(if(count<value.length)value.take((count-1).coerceAtLeast(0))+"…" else value,x.toFloat(),y.toFloat(),paint)
        }
        text(title,44,66,39,width=400,bold=true)
        text(dates,875,62,24,muted,right=true,width=410)
        text(affiliation,44,109,25,muted)
        text(product,44,148,23,muted)
        paint.color=navy
        canvas.drawRoundRect(36f,176f,884f,316f,24f,24f,paint)
        listOf("期初余额" to data.opening,"期末余额" to data.closing).forEachIndexed {i,pair->
            text(pair.first,64+416*i,225,24,0xffbfdbff.toInt())
            val amount=balanceText(pair.second)
            text(amount,64+416*i,281,if(amount.length>16)24 else 36,-1,width=392)
        }
        text(if(data.missing>0)"含 "+data.missing+" 笔待定价，余额仅含已定价款项" else if(partial)"已选明细 · 余额按完整账本计算" else "个人对账单 · 销量按区间结束日入账",44,361,24,muted)
        val inks=intArrayOf(0xff096540.toInt(),0xffa32a40.toInt(),0xff804900.toInt(),0xff194275.toInt())
        val fills=intArrayOf(0xffd9f6ea.toInt(),0xffffe4e8.toInt(),0xffffedba.toInt(),0xffdceaff.toInt())
        page.forEachIndexed {i,row->
            val y=384+i*114
            paint.color=if(row.summary)fills[row.kind] else android.graphics.Color.WHITE
            canvas.drawRoundRect(36f,y.toFloat(),884f,y+104f,17f,17f,paint)
            if(row.summary){
                text(row.label+"   ·   "+row.text,460,y+37,24,inks[row.kind],center=true)
                text(row.amount,460,y+82,34,inks[row.kind],center=true,bold=true)
            }else{
                text(row.label,62,y+42,26,navy)
                text(row.amount,858,y+42,27,inks[row.kind],right=true,width=640)
                text(row.text,62,y+82,23,muted,width=794)
            }
        }
        text((index+1).toString()+" / "+pages.size,875,height-27,23,muted,true)
        return image
    }
}

private fun Receipt.export(context:Context,share:Boolean):ArrayList<Uri>{
    val dir=File(context.cacheDir,"statements")
    if(share){
        dir.mkdirs()
        dir.listFiles()?.filter {it.lastModified()<System.currentTimeMillis()-86400000L}?.forEach {it.delete()}
    }
    val resolver=context.contentResolver
    val saved=arrayListOf<Uri>()
    val stamp=System.currentTimeMillis()
    try {
        for(i in pages.indices){
            val name="Medtrack-"+stamp+"-"+(i+1)+".png"
            val file=File(dir,name)
            val stream=if(share)file.outputStream() else {
                val uri=requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,ContentValues().apply {
                    put("_display_name",name);put("mime_type","image/png");put("relative_path","Pictures/Medtrack");put("is_pending",1)
                }))
                saved.add(uri)
                requireNotNull(resolver.openOutputStream(uri))
            }
            stream.use {
                val b=bitmap(i)
                try {check(b.compress(Bitmap.CompressFormat.PNG,100,it))} finally {b.recycle()}
            }
            if(share)saved.add(FileProvider.getUriForFile(context,context.packageName+".updates",file))
        }
        if(!share)saved.forEach {resolver.update(it,ContentValues().apply {put("is_pending",0)},null,null)}
        return saved
    }catch(e:Exception){
        if(!share)saved.forEach {runCatching {resolver.delete(it,null,null)}}
        throw e
    }
}

@Composable
internal fun Statement(id:String,repo:SalesRepository,back:()->Unit){
    val d=LocalDesk.current
    val context=LocalContext.current
    var product by rememberSaveable {mutableStateOf(d.current?.id)}
    val p=d.products.find {it.id==product}
    val now=YearMonth.now()
    var first by rememberSaveable {mutableStateOf(now.withMonth(1).toString())}
    var last by rememberSaveable {mutableStateOf(now.toString())}
    var kinds by remember {mutableStateOf(setOf(0,1,2,3))}
    var names by rememberSaveable {mutableStateOf(false)}
    var modal by remember {mutableIntStateOf(0)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf("")}
    val scope=rememberCoroutineScope()
    if(p==null){Page("个人对账单",back){item {Caption("暂无产品")}};return}
    val events by key(id,p.id,d.rows,d.rates,d.bills){produceState<List<LedgerEvent>?>(null){
        value=if(p.id==d.current?.id)withContext(Dispatchers.Default){ledger(id,p.id,d.rows,d.rates,d.bills)}
        else repo.statementEvents(id,p.id)
    }}
    val receipt by key(id,p,events,first,last,kinds,names,d.people,d.directory){produceState<Receipt?>(null){
        val list=events?:return@produceState
        val from=YearMonth.parse(first).atDay(1).toString()
        val to=YearMonth.parse(last).atEndOfMonth().toString()
        val showNames=names
        val showKinds=kinds
        value=withContext(Dispatchers.Default){
            val data=list.statement(from,to,showKinds)
            val rows=buildList {
                data.events.groupBy {it.label}.toSortedMap(compareBy {listOf("纯销","兑现","转入","转出","余额调整").indexOf(it)}).forEach {(label,group)->
                    val kind=group.first().kind
                    add(PrintRow(kind,label+"合计",group.size.toString()+" 笔"+if(kind==0)" · "+displayQty(group.sumOf {it.sale!!.quantity})+p.unit else "",
                        if(group.any {it.change==null})"含待定价" else displayMoney(kotlin.math.abs(group.sumOf {it.change!!})),summary=true))
                    for(e in group)add(PrintRow(kind,label,e.description(d,p,showNames),e.change?.let {(if(it<0)"−" else "+")+displayMoney(kotlin.math.abs(it))}?:"待定价"))
                }
            }
            Receipt(d.name(id),d.info(id),p.full,if(first==last)first else first+" 至 "+last,data,list.any {it.kind !in showKinds},rows)
        }
    }}
    fun export(share:Boolean){
        val image=receipt?:return
        busy=true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val uris=withContext(Dispatchers.IO){image.export(context,share)}
                if(share){
                    val send=Intent(if(uris.size==1)Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                        type="image/png"
                        if(uris.size==1)putExtra(Intent.EXTRA_STREAM,uris.first()) else putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
                        clipData=ClipData.newUri(context.contentResolver,"Medtrack",uris.first()).also {clip->uris.drop(1).forEach {clip.addItem(ClipData.Item(it))}}
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send,"分享对账单"))
                }else android.widget.Toast.makeText(context,"已保存到相册",android.widget.Toast.LENGTH_SHORT).show()
            }catch(e:CancellationException){throw e}
            catch(_:Exception){error="无法导出图片，请检查可用空间或分享应用"}
            finally {busy=false}
        }
    }
    Page("个人对账单",back){
        item {Paper {
            Strip(d.name(id)){TextButton({modal=2},Modifier.widthIn(max=168.dp)){
                Text(p.full+" ▾",fontSize=13.sp,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                OutlinedButton({modal=1},Modifier.weight(1f),contentPadding=PaddingValues(5.dp)){
                    Text("开始 "+first,fontSize=14.sp)
                }
                OutlinedButton({modal=3},Modifier.weight(1f),contentPadding=PaddingValues(5.dp)){
                    Text("结束 "+last,fontSize=14.sp)
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                (if(events.orEmpty().any {it.kind==3})listOf("纯销","兑现","转账","调整") else listOf("纯销","兑现","转账")).forEachIndexed {i,t->FilterChip(i in kinds,{kinds=if(i in kinds)kinds-i else kinds+i},{Text(t)})}
            }
            if(2 in kinds)Strip("显示转账对象姓名"){Switch(names,{names=it})}
            Caption("区间与整月销量按结束日入账，余额按完整账本计算。")
        }}
        receipt?.let {image->
            if(image.rows.isEmpty())item {Caption("所选范围暂无明细")}
            else {
                item {Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    OutlinedButton({export(false)},Modifier.weight(1f),enabled=!busy){Text("保存图片")}
                    Button({export(true)},Modifier.weight(1f),enabled=!busy){Text("分享图片")}
                }}
                items(image.pages.size){i->
                    key(image,i){
                        val bitmap by produceState<Bitmap?>(null){value=withContext(Dispatchers.Default){image.bitmap(i)}}
                        val modifier=Modifier.fillMaxWidth().aspectRatio(920f/image.height(i))
                        bitmap?.let {Image(it.asImageBitmap(),"对账单第"+(i+1)+"页",modifier)}?:Spacer(modifier)
                    }
                }
            }
        }
    }
    if(modal==1)Months(first,close={modal=0},maximum=last){first=it;modal=0}
    if(modal==3)Months(last,close={modal=0},minimum=first,maximum=now.toString()){last=it;modal=0}
    if(modal==2)Sheet("对账产品",{modal=0}){LazyColumn {items(d.products){item->TextButton({product=item.id;modal=0}){Text(item.full)}}}}
    Failure(error){error=""}
}
