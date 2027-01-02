package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.math.RoundingMode
import java.time.*
import kotlinx.coroutines.flow.first

data class Position(val due:Long=0,val paid:Long=0,val moved:Long=0,val adjusted:Long=0) {
    val left get()=Math.subtractExact(Math.addExact(Math.subtractExact(due,paid),moved),adjusted)
}
// Quantities are thousandths, prices are cents. Round once per row, including half cents.
internal fun lineCents(quantity:Long,price:Long):Long {
    if(price==0L)return 0L
    if(price>0 && quantity in 0..(Long.MAX_VALUE-500)/price)return (quantity*price+500)/1000
    return quantity.toBigDecimal().multiply(price.toBigDecimal()).movePointLeft(3)
        .setScale(0,RoundingMode.HALF_UP).longValueExact()
}
fun Sale.earned(rates:List<ProductRate>)=unitCents(rates)?.let {lineCents(quantity,it)}
fun positions(product:String,rows:List<Sale>,rates:List<ProductRate>,entries:List<BookEntry>):Map<String,Position> {
    val result=mutableMapOf<String,Position>()
    fun add(id:String,d:Long=0,p:Long=0,m:Long=0,a:Long=0) {
        val old=result[id]?:Position()
        result[id]=Position(Math.addExact(old.due,d),Math.addExact(old.paid,p),Math.addExact(old.moved,m),Math.addExact(old.adjusted,a))
    }
    for(row in rows)if(row.product==product && !row.voided)add(row.customer,d=row.earned(rates)?:0)
    for(it in entries)if(it.product==product){
        val to=it.recipient
        if(it.adjustment)add(it.customer,a=it.cents) else if(to==null)add(it.customer,p=it.cents) else {
            add(it.customer,m=-it.cents)
            add(to,m=it.cents)
        }
    }
    return result
}

fun replacePeriod(old:List<ProductRate>,rate:ProductRate):List<ProductRate> {
    require(rate.cents>0 && rate.start<=rate.end) {"请检查价格与起止日期"}
    val result=mutableListOf(rate)
    for(r in old) {
        if(r.end<rate.start || r.start>rate.end)result.add(r)
        else {
            if(r.start<rate.start)result.add(r.copy(id=newId(),end=LocalDate.parse(rate.start).minusDays(1).toString()))
            if(r.end>rate.end)result.add(r.copy(id=newId(),start=LocalDate.parse(rate.end).plusDays(1).toString()))
        }
    }
    return result.sortedBy {it.start}
}
suspend fun SalesRepository.saveProfile(p:Product,prices:List<ProductRate>,rule:PerformanceRule?=null,funding:FundingRule?=null)=db.withTransaction {
    val dao=db.sales()
    require(p.unit.isNotBlank()) {"请填写单位"}
    if(options.first().none {!it.channel && it.name==p.unit}) option(SalesOption(name=p.unit,channel=false))
    product(p)
    if(rule!=null){require(rule.product==p.id);saveRule(rule)}
    if(funding!=null){require(funding.product==p.id);configure(funding)}
    val old=dao.prices(p.id)
    require((prices.isNotEmpty() || db.accounts().flags(p.id)?.payout==false) && prices.all {it.product==p.id && it.start<=it.end && it.cents>=0} &&
        prices.zipWithNext().all {it.first.end<it.second.start}) {"请设置有效兑现价格"}
    if(old==prices)return@withTransaction
    val candidates=old+prices
    for(row in dao.unlocked(p.id)) {
        val month=YearMonth.parse(row.month)
        val start=row.day?:month.atDay(1).toString()
        val end=row.through?:row.day?:month.atEndOfMonth().toString()
        val price=candidates.firstOrNull {it.start<=start && it.end>=end}?:continue
        row.copy(lockedPrice=price.cents).also {
            require(it.earned(emptyList())!!<=100000000000000L) {"金额过大"}
            dao.updateSale(it)
        }
    }
    dao.clearPrices(p.id)
    prices.forEach {dao.save(it)}
}
suspend fun SalesRepository.post(entry:BookEntry)=db.withTransaction {
    val dao=db.sales()
    if(dao.entry(entry.id)!=null)return@withTransaction
    LocalDate.parse(entry.date)
    require(!entry.adjustment)
    require(entry.cents in 1..100000000000000L) {"请填写有效金额"}
    require(dao.product(entry.product)?.active==true && db.contacts().customer(entry.customer)?.archived==false) {"请选择有效产品与客户"}
    val to=entry.recipient
    if(to==null) require(entry.method.isNotBlank()) {"请选择结算方式"}
    else {
        require(to!=entry.customer && db.contacts().customer(to)?.archived==false) {"请选择另一位在册客户"}
        val balance=positions(entry.product,dao.doctorSales(entry.product,entry.customer),dao.prices(entry.product),dao.doctorBills(entry.product,entry.customer))
        require(entry.cents<=(balance[entry.customer]?.left?:0)) {"转账金额超过可转余额"}
    }
    dao.addEntry(entry)
}
suspend fun SalesRepository.recordRange(parts:List<SaleInput>,accepted:Set<String>)=db.withTransaction {
    require(parts.isNotEmpty()) {"请填写销量"}
    require(parts.all {it.product==parts.first().product})
    val history=settingsFor(parts.first().product)
    for(input in parts) {
        val m=if(input.monthly)YearMonth.parse(input.date) else YearMonth.from(LocalDate.parse(input.date))
        input.through?.let {require(!input.monthly && it>=input.date && YearMonth.from(LocalDate.parse(it))==m) {"请按月拆分日期"}}
        val old=db.sales().existing(input.product,input.customer,m.toString())
        if(!history.mode().channels || !history.mode(m.toString()).channels){
            require(input.outlet==null && input.pharmacyId==null) {"该月份不区分渠道"}
            require(old.none {it.shop!=null && (input.monthly || it.day==null)}) {"该月已有分渠道记录，请先核对，避免整月重复入账"}
        }
        require(old.none {it.shop==input.outlet && it.channel!="_" && (input.monthly || it.day==null)}) {"本月已有旧渠道记录，请核对后按区间补录"}
        // Do not catch and retry a failed nested Room transaction: it marks the entire range for rollback.
        try {record(input,useMonth=input.monthly,accepted=accepted)} catch(e:ReviewSale) {
            throw ReviewSale("$m\n"+e.summary,e.conflict,e.signature,e.canAppend,e.crossing,e.appendSignature)
        }
    }
}

suspend fun SalesRepository.methods()=(listOf("会议","现金")+db.finance().options().filter {it.payment && it.active}.map {it.name}+
    db.sales().paymentMethods()).distinct()
suspend fun SalesRepository.addMethod(name:String)=db.withTransaction {
    require(name.trim().length in 1..16 && name !in methods()) {"名称重复或长度无效"}
    db.finance().save(FinanceOption(payment=true,name=name.trim()))
}
