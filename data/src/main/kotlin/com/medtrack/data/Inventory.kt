package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.combine

data class Inventory(val products:Set<String> = emptySet(),val links:List<StockLink> = emptyList(),
    val counts:List<StockCount> = emptyList()){
    fun terminals(product:String)=links.filter {it.product==product}.map {it.terminal}.toSet()
}

val SalesRepository.inventory get()=with(db.stock()){
    combine(products(),links(),counts()){p,l,c->Inventory(p.map {it.product}.toSet(),l,c)}
}

suspend fun SalesRepository.businessSettings(product:String,channels:Boolean,purchases:Boolean,
    enabled:Boolean,terminals:Set<String>)=db.withTransaction {
    val mode=settingsFor(product).mode()
    require(db.sales().product(product)?.active==true)
    if(channels!=mode.channels || purchases!=mode.purchases)setBusiness(product,channels,purchases)
    val dao=db.stock()
    if(enabled){
        dao.enable(StockProduct(product))
        dao.unlink(product)
        dao.link(terminals.map {
            require(db.contacts().item(it)?.kind in listOf(Kind.HOSPITAL,Kind.PHARMACY))
            StockLink(product,it)
        })
    }else dao.disable(product)
}

suspend fun SalesRepository.takeStock(product:String,day:String,values:Map<String,Long>,
    expected:Map<String,Long> = emptyMap())=db.withTransaction {
    val date=LocalDate.parse(day)
    require(date.toString()==day && date<=LocalDate.now()){"盘点日期不能晚于今天"}
    require(values.isNotEmpty() && db.sales().product(product)?.active==true){"请核对产品和盘点数量"}
    val dao=db.stock()
    val channels=settingsFor(product).mode().channels
    dao.save(values.map {(id,q)->
        val terminal=db.contacts().item(id)
        require(terminal?.active==true && (terminal.kind==Kind.HOSPITAL || channels && terminal.kind==Kind.PHARMACY)
            && dao.enabled(product,id)==1){"终端未开启盘点"}
        require(q in 0..999999999999L){"库存数量超出范围"}
        require(dao.quantity(product,id,day)==expected[id]){"盘点记录已变化，请重新确认"}
        StockCount(product,id,day,q)
    })
}

fun ActivityRow.stockTerminal()=if(order!=null || !pharmacy)hospital else sale?.pharmacyId
private fun ActivityRow.belongsTo(count:StockCount)=
    (order?.product?:sale?.product)==count.product && stockTerminal()==count.terminal

data class StockCheck(val received:Long,val sold:Long,val expected:Long,val difference:Long)
fun List<ActivityRow>.reconcile(previous:StockCount,current:StockCount):StockCheck? {
    require(previous.product==current.product && previous.terminal==current.terminal && previous.day<current.day)
    val period=filter {it.belongsTo(current) && it.end>previous.day && it.start<=current.day}
    if(period.any {it.start<=previous.day || it.end>current.day} ||
        period.none {it.sale!=null} || period.none {it.order!=null})return null
    val received=period.filter {it.order!=null}.sumOf {it.quantity}
    val sold=period.filter {it.sale!=null}.sumOf {it.quantity}
    val expected=previous.quantity+received-sold
    return StockCheck(received,sold,expected,current.quantity-expected)
}

// Only use the last three closed months with recorded sales in each.
fun List<ActivityRow>.supplyDays(count:StockCount):Long? {
    val date=LocalDate.parse(count.day)
    val last=YearMonth.from(date).let {if(date==it.atEndOfMonth())it else it.minusMonths(1)}
    val months=(0L..2L).map {last.minusMonths(it)}
    val keys=months.map(YearMonth::toString)
    val sales=filter {it.sale!=null && it.belongsTo(count) && it.month in keys}
    if(sales.map {it.month}.distinct().size!=3)return null
    val total=sales.sumOf {it.quantity}
    return if(total>0)count.quantity*months.sumOf {it.lengthOfMonth()}/total else null
}
