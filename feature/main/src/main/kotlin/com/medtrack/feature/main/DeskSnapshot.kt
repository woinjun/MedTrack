package com.medtrack.feature.main

import androidx.compose.runtime.compositionLocalOf
import com.medtrack.data.*
import com.medtrack.database.*

internal data class StockSection(val kind:Kind,val terminals:List<DirectoryItem>,val quantity:Long?)
internal data class BalanceTotals(val due:Long,val paid:Long,val outstanding:Long)

// Advances belong to individual doctors and must not cancel another doctor's balance.
internal fun summarizeBalances(balances:Collection<Position>):BalanceTotals {
    var due=0L
    var paid=0L
    var outstanding=0L
    for(position in balances){
        due+=position.due
        paid+=position.paid
        outstanding+=position.left.coerceAtLeast(0L)
    }
    return BalanceTotals(due,paid,outstanding)
}

// Built off the UI thread. Reuse only values whose source snapshots are unchanged.
internal class Desk(
    selected:String,
    val products:List<Product>,
    val all:List<Sale>,
    val rates:List<ProductRate>,
    val entries:List<BookEntry>,
    val people:List<Customer>,
    val directory:List<DirectoryItem>,
    val rules:List<PerformanceRule>,
    val orders:List<Purchase>,
    val defaults:List<BusinessMode>,
    val overrides:List<ProductMode>,
    val stock:Inventory=Inventory(),
    previous:Desk?=null,
    val plans:List<TerminalPlan> = emptyList(),
    val goals:List<MonthlyGoal> = emptyList(),
    val select:(String)->Unit
) {
    val current=products.find {it.id==selected}?:products.firstOrNull {it.active}
    fun settings(id:String)=defaults.forProduct(id,overrides)
    val modes=settings(current?.id.orEmpty())
    val mode=modes.mode()
    val tracking=current?.active==true && current.id in stock.products
    val excluded=stock.excluded[current?.id].orEmpty()
    val linked=stock.terminals(current?.id.orEmpty())
    fun terminals(channels:Boolean)=directory.filter {it.active && (it.kind==Kind.HOSPITAL || channels && it.kind==Kind.PHARMACY && !isPharmacyHeader(it.name))}
    val tracked=if(tracking)terminals(mode.channels).filter {it.id in linked}.sortedBy {it.kind!=Kind.HOSPITAL} else emptyList()
    val counts:Map<String,List<StockCount>> = previous?.takeIf {it.current?.id==current?.id && it.stock.counts===stock.counts}?.counts?:stock.counts.filter {it.product==current?.id}.groupBy {it.terminal}
    val latest=tracked.mapNotNull {counts[it.id]?.firstOrNull()}
    val stockTotal=latest.sumOf {it.quantity}
    val stockSections=tracked.groupBy {it.kind}.map { (kind,terminals)->
        val recorded=terminals.mapNotNull {counts[it.id]?.firstOrNull()}
        StockSection(kind,terminals,recorded.takeIf {it.isNotEmpty()}?.sumOf {it.quantity})
    }

    val rows:List<Sale> = previous?.takeIf {it.current?.id==current?.id && it.all===all}?.rows?:all.filter {it.product==current?.id}
    val pharmacies=directory.filter {it.kind==Kind.PHARMACY}.map {it.id}.toSet()
    val productOrders:List<Purchase> = previous?.takeIf {it.current?.id==current?.id && it.orders===orders}?.productOrders?:orders.filter {it.product==current?.id}
    val activity:List<ActivityRow> = previous?.takeIf {it.rows===rows && it.productOrders===productOrders && it.pharmacies==pharmacies}?.activity?:activityRows(current?.id.orEmpty(),rows,productOrders,pharmacies)
    val stockActivity:Map<String?,List<ActivityRow>> = previous?.takeIf {it.tracking==tracking && it.activity===activity}?.stockActivity?:if(tracking)activity.groupBy {it.stockTerminal()} else emptyMap()
    val plan:PlanIndex=previous?.takeIf {it.current?.id==current?.id && it.plans===plans && it.goals===goals}?.plan?:PlanIndex(current?.id.orEmpty(),plans,goals)
    val performance:List<ActivityRow> = previous?.takeIf {it.current?.id==current?.id && it.activity===activity && it.rules===rules && it.modes==modes && it.plans===plans}?.performance?:activity.performance(current?.id.orEmpty(),rules,modes,plan)
    val months:Map<String,List<ActivityRow>> = previous?.takeIf {it.performance===performance}?.months?:performance.groupBy {it.month}
    val monthly:Map<String,Long> = previous?.takeIf {it.performance===performance}?.monthly?:months.mapValues {(_,rows)->rows.sumOf {it.quantity}}
    val bills:List<BookEntry> = previous?.takeIf {it.current?.id==current?.id && it.entries===entries}?.bills?:entries.filter {it.product==current?.id}
    val balances:Map<String,Position> = previous?.takeIf {it.current?.id==current?.id && it.rows===rows && it.rates===rates && it.bills===bills}?.balances?:positions(current?.id.orEmpty(),rows,rates,bills)
    val totals:BalanceTotals=previous?.takeIf {it.balances===balances}?.totals?:summarizeBalances(balances.values)
    val missing:Int = previous?.takeIf {it.rows===rows && it.rates===rates}?.missing?:rows.count {it.lockedPrice==null && it.earned(rates)==null}
    val doctors:Map<String,Customer> = previous?.takeIf {it.people===people}?.doctors?:people.associateBy {it.id}
    val names:Map<String,String> = previous?.takeIf {it.directory===directory}?.names?:directory.associate {it.id to it.name}
    fun name(id:String)=doctors[id]?.name?:"已归档"
    fun info(id:String)=doctors[id]?.let {listOfNotNull(names[it.hospital],names[it.department]).joinToString(" · ")}.orEmpty()
    fun left(id:String)=balances[id]?.left?:0L
    fun qty(q:Long)=displayQty(q)+" "+current?.unit.orEmpty()
}
internal val LocalDesk=compositionLocalOf<Desk>{error("缺少产品信息")}
