package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.flow.first
import java.time.LocalDate

data class RemovalRequest(val id:String,val terminal:Boolean=false,val customers:Boolean=false,val stores:Boolean=false,val historical:Boolean=false)
data class Impact(val product:Product,val balances:Map<String,Long>,val remaining:Map<String,Long>,val companyDelta:Long)
data class RemovalPlan(
    val request:RemovalRequest,val site:DirectoryItem?,val people:List<Customer>,val shops:List<DirectoryItem>,
    val sales:List<SalesLine>,val orders:List<Purchase>,val bills:List<BookEntry>,val impacts:List<Impact>
){
    val exclusive get()=shops.filter {it.hospitalIds.size==1}
    val count get()=sales.size+orders.size+bills.size
}
enum class RemovalPolicy { KEEP,CLEAR,DELETE }

suspend fun ContactRepository.previewRemoval(request:RemovalRequest):RemovalPlan=db.withTransaction {
    val id=request.id
    val contacts=db.contacts()
    val dao=db.sales()
    val directory=contacts.directory().first()
    val site=if(request.terminal)directory.single {it.id==id && it.active && it.kind in setOf(Kind.HOSPITAL,Kind.PHARMACY)} else null
    val hospital=site?.kind==Kind.HOSPITAL
    require(!request.terminal || !request.historical)
    require(hospital || (!request.customers && !request.stores))
    val shops=if(hospital)directory.filter {it.active && it.kind==Kind.PHARMACY && id in it.hospitalIds} else emptyList()
    val clients=when {
        hospital->contacts.customers().first().filter {!it.archived && it.hospital==id}
        site==null->listOf(requireNotNull(contacts.customer(id)).also {require(it.archived==request.historical)})
        else->emptyList()
    }
    val people=if(site==null || request.customers)clients.map {it.id} else emptyList()
    val sites=buildList {
        if(site!=null)add(id)
        if(request.stores)addAll(shops.filter {it.hospitalIds.size==1}.map {it.id})
    }
    // Chunk both IN clauses for Android 10. A linked sale or transfer is counted once.
    val sales=buildList {
        for(part in people.chunked(400))addAll(dao.linkedSales(part,emptyList()))
        for(part in sites.chunked(400))addAll(dao.linkedSales(emptyList(),part))
    }.distinctBy {it.sale.id}
    val orders=sites.chunked(400).flatMap {dao.linkedOrders(it)}
    val bills=people.chunked(400).flatMap {dao.linkedBills(it)}.distinctBy {it.id}
    val affected=(sales.map {it.sale.product}+orders.map {it.product}+bills.map {it.product}).toSet()
    val pharmacies=directory.filter {it.kind==Kind.PHARMACY}.mapTo(hashSetOf()){it.id}
    val impacts=affected.sorted().map {p->
        val removed=sales.filter {it.counted && it.sale.product==p}.map {it.sale}
        val entries=bills.filter {it.product==p}
        val rates=dao.prices(p)
        val delta=positions(p,removed,rates,entries)
        val before=mutableMapOf<String,Long>()
        for(part in delta.keys.chunked(400)){
            val subset=dao.linkedSales(part,emptyList()).filter {it.counted && it.sale.product==p}.map {it.sale}
            val totals=positions(p,subset,rates,dao.linkedBills(part))
            for(person in part)before[person]=totals[person]?.left?:0L
        }
        val account=Accounts(rules=db.accounts().history(p)).book(p,activityRows(p,removed,orders.filter {it.product==p && it.counted},pharmacies),entries,false)
        Impact(requireNotNull(dao.product(p)),before,before.mapValues {(key,n)->Math.subtractExact(n,delta.getValue(key).left)},account.spent-account.income)
    }
    RemovalPlan(request,site,clients,shops,sales,orders,bills,impacts)
}

suspend fun ContactRepository.applyRemoval(plan:RemovalPlan,policy:RemovalPolicy)=db.withTransaction {
    require(!plan.request.historical || policy==RemovalPolicy.CLEAR)
    require(previewRemoval(plan.request)==plan) {"关联数据已变化，请重新打开删除窗口"}
    val dao=db.sales()
    val contacts=db.contacts()
    val site=plan.site
    val now=System.currentTimeMillis()
    when(policy){
        RemovalPolicy.DELETE->{
            dao.removeSales(plan.sales.map {it.sale})
            dao.removeOrders(plan.orders)
            dao.removeBills(plan.bills)
        }
        RemovalPolicy.CLEAR->{
            require(site==null)
            for(impact in plan.impacts){
                val value=impact.balances[plan.request.id]?:0L
                if(value!=0L){
                    require(value!=Long.MIN_VALUE)
                    dao.addEntry(BookEntry(product=impact.product.id,customer=plan.request.id,cents=value,
                        date=LocalDate.now().toString(),note="删除客户时清零",adjustment=true))
                }
            }
        }
        RemovalPolicy.KEEP->Unit
    }
    if(plan.request.historical)return@withTransaction
    for(c in plan.people){
        if(site==null || plan.request.customers)removeProfile(c)
        else {
            contacts.closeHistory(c.id,now)
            contacts.save(c.copy(hospital=null,department=null,modified=now))
        }
    }
    if(site!=null){
        for(shop in plan.shops){
            val rest=shop.hospitalIds-site.id
            if(rest.isEmpty() && plan.request.stores)contacts.save(shop.copy(active=false))
            else contacts.save(shop.copy(parent=rest.firstOrNull().orEmpty(),additionalHospitals=rest.drop(1).joinToString("\n").ifBlank {null}))
        }
        // Preserve terminal IDs for historical reports, stock counts and foreign keys.
        contacts.save(site.copy(active=false))
    }
}
