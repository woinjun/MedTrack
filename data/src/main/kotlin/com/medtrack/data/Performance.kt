package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.YearMonth

// null = 院内, empty string = 院外未细分, otherwise the pharmacy within this hospital.
val Sale.shop:String? get()=outlet ?: if(channel=="default-5") "" else null
val Purchase.month:String get()=date.take(7)

fun List<PerformanceRule>.policy(product:String,month:String)=
    filter {it.product==product && it.start<=month}.maxByOrNull {it.start}?:PerformanceRule(product,month)

suspend fun SalesRepository.saveRule(rule:PerformanceRule) {
    YearMonth.parse(rule.start)
    require(rule.inside in 0..2 && rule.outside in 0..2 && (rule.inside!=2 || rule.outside!=2)) {"请至少选择一个考核来源"}
    db.sales().save(rule)
}

data class ActivityRow(val hospital:String,val month:String,val shop:String?,val quantity:Long,
    val start:String,val end:String,val sale:Sale?=null,val order:Purchase?=null) {
    fun matches(rule:PerformanceRule)=
        (if(shop==null)rule.inside else rule.outside)==(if(order!=null)0 else 1)
}
fun activityRows(product:String,sales:List<Sale>,orders:List<Purchase>)=buildList {
    for(s in sales)if(s.product==product && !s.voided)add(ActivityRow(s.hospital,s.month,s.shop,s.quantity,
        s.day?:s.month+"-01",s.through?:s.day?:YearMonth.parse(s.month).atEndOfMonth().toString(),sale=s))
    for(o in orders)if(o.product==product && o.counted)add(ActivityRow(o.hospital,o.month,o.outlet,o.quantity,
        o.date,if(o.monthly)YearMonth.parse(o.month).atEndOfMonth().toString() else o.date,order=o))
}
fun List<ActivityRow>.performance(product:String,rules:List<PerformanceRule>):List<ActivityRow> {
    val policies=mutableMapOf<String,PerformanceRule>()
    return filter {it.matches(policies.getOrPut(it.month){rules.policy(product,it.month)})}
}

class ReviewPurchase(val signature:String,val overlap:List<Purchase>,val restore:List<Purchase>):Exception()

suspend fun SalesRepository.buy(row:Purchase,review:String?=null,useNew:Boolean=true)=db.withTransaction {
    val dao=db.sales()
    require(dao.product(row.product)?.active==true && row.hospital.isNotBlank()) {"请选择产品与医院"}
    val date=java.time.LocalDate.parse(row.date)
    require(!row.monthly || date.dayOfMonth==1)
    require(row.quantity in 1000L..1000000000000L && row.quantity%1000L==0L) {"请输入有效的正整数进货量"}
    val all=dao.orders(row.product,row.hospital,row.month+"%").filter {(it.outlet==null)==(row.outlet==null)}
    if(all.any {it.id==row.id})return@withTransaction
    val active=all.filter {it.counted}
    require(!row.monthly || row.outlet.isNullOrEmpty() || active.none {!it.monthly && it.outlet==""}) {
        "已有未细分的逐笔进货，请改录院外月合计或先核对来源"
    }
    fun covers(total:Purchase,other:Purchase)=total.monthly &&
        (total.outlet==other.outlet || total.outlet=="" || other.outlet=="")
    val overlap=active.filter {covers(it,row) || covers(row,it)}
    val restore=if(row.monthly)emptyList() else all.filter {old->
        !old.counted && !old.monthly && overlap.any {covers(it,old)}}
    val duplicate=!row.monthly && (active+restore).any {!it.monthly && it.date==row.date &&
        it.quantity==row.quantity && it.outlet==row.outlet}
    val signature=all.sortedBy {it.id}.joinToString {it.id+it.counted}
    if((overlap.isNotEmpty() || duplicate) && review!=signature)throw ReviewPurchase(signature,overlap,restore)
    if(useNew){
        overlap.forEach {dao.save(it.copy(counted=false))}
        restore.forEach {dao.save(it.copy(counted=true))}
    }
    dao.save(row.copy(counted=useNew))
}
