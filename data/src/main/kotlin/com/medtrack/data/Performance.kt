package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.YearMonth
import kotlinx.coroutines.flow.first

// null = 院内, empty string = 院外未细分, otherwise the pharmacy within this hospital.
val Sale.shop:String? get()=outlet ?: if(channel=="default-5") "" else null
val Purchase.month:String get()=date.take(7)

fun List<PerformanceRule>.policy(product:String,month:String)=
    filter {it.product==product && it.start<=month}.maxByOrNull {it.start}?:PerformanceRule(product,month)

fun List<BusinessMode>.mode(month:String=YearMonth.now().toString())=
    filter {it.start<=month}.maxByOrNull {it.start}?:BusinessMode("0001-01")

fun List<BusinessMode>.forProduct(product:String,overrides:List<ProductMode>):List<BusinessMode>{
    val own=overrides.filter {it.product==product}.sortedBy {it.start}
    val first=own.firstOrNull()?.start?:return this
    return filter {it.start<first}+own.map {BusinessMode(it.start,it.channels,it.purchases)}
}
suspend fun SalesRepository.settingsFor(product:String)=modes.first().forProduct(product,productModes.first())
suspend fun SalesRepository.setBusiness(product:String,channels:Boolean,purchases:Boolean)=db.withTransaction {
    require(db.sales().product(product)?.active==true) {"请选择启用的产品"}
    db.sales().save(ProductMode(product,YearMonth.now().toString(),channels,purchases))
}

fun BusinessMode.resolve(rule:PerformanceRule):PerformanceRule=when {
    !purchases->rule.copy(inside=1,outside=1)
    channels->rule
    rule.paired->rule.copy(outside=2)
    else->{
        val source=if(rule.inside==0 && rule.outside==0)0 else 1
        rule.copy(inside=source,outside=source)
    }
}

suspend fun SalesRepository.setBusiness(channels:Boolean,purchases:Boolean){
    db.sales().save(BusinessMode(YearMonth.now().toString(),channels,purchases))
}

suspend fun SalesRepository.saveRule(rule:PerformanceRule) {
    YearMonth.parse(rule.start)
    require(rule.paired && rule.inside in 0..1 && rule.outside in 0..1) {"请为医院和药店各选一种来源"}
    db.sales().save(rule)
}

data class ActivityRow(val hospital:String,val month:String,val shop:String?,val quantity:Long,
    val start:String,val end:String,val sale:Sale?=null,val order:Purchase?=null,val pharmacy:Boolean) {
    fun matches(rule:PerformanceRule)=
        if(rule.paired) (if(pharmacy)rule.outside else rule.inside)==(if(order!=null)0 else 1) else
        if(order?.unified==true) rule.inside==0 || rule.outside==0 else
        (if(shop==null)rule.inside else rule.outside)==(if(order!=null)0 else 1)
}
fun activityRows(product:String,sales:List<Sale>,orders:List<Purchase>,pharmacies:Set<String>)=buildList {
    val ends=mutableMapOf<String,String>()
    fun end(month:String)=ends.getOrPut(month){YearMonth.parse(month).atEndOfMonth().toString()}
    for(s in sales)if(s.product==product && !s.voided)add(ActivityRow(s.hospital,s.month,s.shop,s.quantity,
        s.day?:s.month+"-01",s.through?:s.day?:end(s.month),sale=s,pharmacy=s.shop!=null))
    for(o in orders)if(o.product==product && o.counted)add(ActivityRow(o.hospital,o.month,o.outlet,o.quantity,
        o.date,if(o.monthly)end(o.month) else o.through?:o.date,order=o,pharmacy=o.hospital in pharmacies))
}
fun List<ActivityRow>.performance(product:String,rules:List<PerformanceRule>,modes:List<BusinessMode> = emptyList(),plan:PlanIndex=PlanIndex(product,emptyList(),emptyList())):List<ActivityRow> {
    val policies=mutableMapOf<String,PerformanceRule>()
    return filter {plan.includes(it) && it.matches(policies.getOrPut(it.month){modes.mode(it.month).resolve(rules.policy(product,it.month))})}
}

internal fun intersects(a:String,b:String?,c:String,d:String?)=a<=(d?:c) && c<=(b?:a)

class ReviewPurchase(val row:Purchase,val signature:String,val overlap:List<Purchase>,val restore:List<Purchase>,
    val crossing:List<Purchase> = emptyList()):Exception()

suspend fun SalesRepository.buy(row:Purchase,review:String?=null,useNew:Boolean=true)=db.withTransaction {
    val dao=db.sales()
    require(dao.product(row.product)?.active==true) {"请选择启用的产品"}
    val terminal=db.contacts().item(row.hospital)
    require(terminal!=null && terminal.active && terminal.kind in setOf(Kind.HOSPITAL,Kind.PHARMACY)) {"请选择启用的归属终端"}
    val date=java.time.LocalDate.parse(row.date)
    require(!row.monthly || date.dayOfMonth==1)
    row.through?.let {end->
        require(!row.monthly && java.time.LocalDate.parse(end)>=date && end.take(7)==row.month) {"请按月分配进货量"}
    }
    require(row.quantity in 1000L..1000000000000L && row.quantity%1000L==0L) {"请输入有效的正整数进货量"}
    val modes=settingsFor(row.product)
    val current=modes.mode()
    val period=modes.mode(row.month)
    require(terminal.kind!=Kind.PHARMACY || current.channels && period.channels) {"该月份未启用药店终端"}
    require(current.purchases && period.purchases) {"该月份未启用进货管理"}
    require(!db.stock().excluded(row.product,row.hospital)) {"该终端未开启进货，请先在业务管理中勾选"}
    require(row.outlet==null) {"进货只按归属终端记录"}
    val all=dao.orders(row.product,row.hospital,row.month+"%")
    if(all.any {it.id==row.id})return@withTransaction
    val active=all.filter {it.counted}
    // A monthly purchase replaces all counted rows for the terminal, including legacy pharmacy rows.
    val overlap=active.filter {it.monthly || row.monthly}
    val restore=if(row.monthly || overlap.isEmpty())emptyList() else all.filter {old->
        old.restorable && !old.counted && !old.monthly && overlap.any {total->
            total.unified || total.outlet==old.outlet || total.outlet=="" && old.outlet!=null
        }}
    val crossing=if(row.monthly)emptyList() else (active+restore).filter {
        !it.monthly && intersects(it.date,it.through,row.date,row.through)
    }
    if(overlap.isNotEmpty() || crossing.isNotEmpty()){
        val signature=listOf(row.id,row.product,row.hospital,row.date,row.through,row.quantity,row.monthly,
            all.sortedBy {it.id}.map {listOf(it.id,it.date,it.through,it.monthly,it.quantity,it.counted,it.restorable)}).toString()
        if(review!=signature)throw ReviewPurchase(row,signature,overlap,restore,crossing)
    }
    if(useNew){
        for(o in restore+row){
            val end=if(o.monthly)YearMonth.parse(o.month).atEndOfMonth().toString() else o.through?:o.date
            db.stock().invalidateZero(o.product,o.hospital,o.date,end)
        }
        overlap.forEach {dao.save(it.copy(counted=false))}
        restore.forEach {dao.save(it.copy(counted=true))}
    }
    dao.save(row.copy(unified=true,counted=useNew,restorable=useNew))
}

suspend fun SalesRepository.buyRange(rows:List<Purchase>,decisions:Map<String,Pair<String,Boolean>>)=db.withTransaction {
    require(rows.isNotEmpty() && rows.distinctBy {it.month}.size==rows.size) {"请按月分配进货量"}
    for(row in rows){
        val decision=decisions[row.id]
        buy(row,decision?.first,decision?.second?:true)
    }
}
