package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.combine

data class Inventory(val products:Set<String> = emptySet(),val links:List<StockLink> = emptyList(),
    val counts:List<StockCount> = emptyList(),val excluded:Map<String,Set<String>> = emptyMap()){
    fun terminals(product:String)=links.filter {it.product==product}.map {it.terminal}.toSet()
}

val SalesRepository.inventory get()=with(db.stock()){
    combine(products(),links(),counts(),exclusions()){p,l,c,e->
        Inventory(p.map {it.product}.toSet(),l,c,e.groupBy({it.product},{it.terminal}).mapValues {it.value.toSet()})
    }
}

suspend fun SalesRepository.businessSettings(product:String,channels:Boolean,purchases:Boolean,
    enabled:Boolean,terminals:Set<String>,excluded:Set<String>?=null)=db.withTransaction {
    val mode=settingsFor(product).mode()
    require(db.sales().product(product)?.active==true)
    if(channels!=mode.channels || purchases!=mode.purchases)setBusiness(product,channels,purchases)
    val dao=db.stock()
    if(excluded!=null || enabled){
        val valid=dao.terminalIds().toSet()
        require(valid.containsAll(excluded.orEmpty()) && (!enabled || valid.containsAll(terminals)))
    }
    if(excluded!=null){
        dao.resetPurchases(product)
        dao.exclude(excluded.map {PurchaseExclusion(product,it)})
    }
    if(enabled){
        dao.enable(StockProduct(product))
        dao.unlink(product)
        dao.link(terminals.map {StockLink(product,it)})
    }else dao.disable(product)
}

suspend fun SalesRepository.takeStock(product:String,day:String,values:Map<String,Long>,
    expected:Map<String,Long> = emptyMap(),zeroSince:Map<String,String> = emptyMap())=db.withTransaction {
    val date=LocalDate.parse(day)
    require(date.toString()==day && date<=LocalDate.now()){"盘点日期不能晚于今天"}
    require(values.isNotEmpty() && db.sales().product(product)?.active==true){"请核对产品和盘点数量"}
    val dao=db.stock()
    val mode=settingsFor(product).mode()
    // Stay below SQLite's variable limit. All batches share the outer transaction.
    for(ids in values.keys.chunked(500)){
        val targets=dao.targets(product,ids,day,mode.channels)
        require(targets.size==ids.size){"终端未开启盘点"}
        val counts=targets.map {target->
            val id=target.terminal
            val q=values.getValue(id)
            require(q in 0..999999999999L){"库存数量超出范围"}
            require(target.quantity==expected[id]){"盘点记录已变化，请重新确认"}
            val manual=!mode.purchases || target.excluded
            val since=zeroSince[id]
            if(since!=null){
                require(!manual && since==dao.previous(product,id,day)){"盘点区间已变化，请重新核对"}
                require(!dao.received(product,id,since,day)){"本期已有进货，请取消无进货确认"}
            }
            StockCount(product,id,day,q,since,manual)
        }
        val inserted=ids.filterNot {it in expected}
        if(inserted.isNotEmpty())dao.splitInterval(product,inserted,day)
        dao.save(counts)
    }
}

fun ActivityRow.stockTerminal()=if(order!=null || !pharmacy)hospital else sale?.pharmacyId
private fun ActivityRow.belongsTo(count:StockCount)=
    (order?.product?:sale?.product)==count.product && stockTerminal()==count.terminal

data class StockCheck(val received:Long,val sold:Long,val expected:Long,val difference:Long)
// Sales are reported for intervals. Adjacent intervals cover the period, a gap does not.
private fun List<ActivityRow>.covers(start:String,end:String):Boolean {
    var cursor=start
    for(row in sortedBy {it.start}){
        if(row.start>cursor)return false
        if(row.end>=end)return true
        if(row.end>=cursor)cursor=LocalDate.parse(row.end).plusDays(1).toString()
    }
    return false
}

fun List<ActivityRow>.reconcile(previous:StockCount,current:StockCount):StockCheck? {
    require(previous.product==current.product && previous.terminal==current.terminal && previous.day<current.day)
    if(current.manual==true)return null
    val period=filter {it.belongsTo(current) && it.end>previous.day && it.start<=current.day}
    if(period.any {it.start<=previous.day || it.end>current.day})return null
    val start=LocalDate.parse(previous.day).plusDays(1)
    val (sales,orders)=period.partition {it.sale!=null}
    if(!sales.covers(start.toString(),current.day))return null
    if(orders.isEmpty()){
        if(current.zeroSince!=previous.day)return null
    }else{
        val months=orders.map {it.month}.toSet()
        var month=YearMonth.from(start)
        val end=YearMonth.parse(current.day.take(7))
        while(month<=end){
            if(month.toString() !in months)return null
            month=month.plusMonths(1)
        }
    }
    val received=orders.sumOf {it.quantity}
    val sold=sales.sumOf {it.quantity}
    val expected=previous.quantity+received-sold
    return StockCheck(received,sold,expected,current.quantity-expected)
}

fun List<ActivityRow>.supplyDays(count:StockCount):Long? {
    val date=LocalDate.parse(count.day)
    val last=YearMonth.from(date).let {if(date==it.atEndOfMonth())it else it.minusMonths(1)}
    val first=last.minusMonths(2).atDay(1)
    val end=last.atEndOfMonth()
    val sales=filter {it.sale!=null && it.belongsTo(count) && it.start>=first.toString() && it.end<=end.toString()}
    if(!sales.covers(first.toString(),end.toString()))return null
    val total=sales.sumOf {it.quantity}
    return if(total>0)count.quantity*(end.toEpochDay()-first.toEpochDay()+1)/total else null
}
