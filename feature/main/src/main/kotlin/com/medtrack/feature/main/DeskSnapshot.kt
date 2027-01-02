package com.medtrack.feature.main

import androidx.compose.runtime.compositionLocalOf
import com.medtrack.data.*
import com.medtrack.database.*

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
    val rows:List<Sale>,
    val rates:List<ProductRate>,
    val bills:List<BookEntry>,
    val people:List<Customer>,
    val directory:List<DirectoryItem>,
    val rules:List<PerformanceRule>,
    val productOrders:List<Purchase>,
    val defaults:List<BusinessMode>,
    val overrides:List<ProductMode>,
    val stock:Inventory=Inventory(),
    previous:Desk?=null,
    val plans:List<TerminalPlan> = emptyList(),
    val goals:List<MonthlyGoal> = emptyList(),
    val accounts:Accounts=Accounts(),
    val select:(String)->Unit
) {
    val current=products.find {it.id==selected}?:products.firstOrNull {it.active}
    fun settings(id:String)=defaults.forProduct(id,overrides)
    val fees=accounts.flags(current?.id.orEmpty())
    val funding=accounts.history(fees.product).at(java.time.YearMonth.now().toString())
    val modes=settings(current?.id.orEmpty())
    val mode=modes.mode()
    val tracking=current?.active==true && current.id in stock.products
    val excluded=stock.excluded[current?.id].orEmpty()
    val linked=stock.terminals(current?.id.orEmpty())
    fun terminals(channels:Boolean)=directory.filter {it.active && (it.kind==Kind.HOSPITAL || channels && it.kind==Kind.PHARMACY && !isPharmacyHeader(it.name))}
    val tracked:List<DirectoryItem> = previous?.takeIf {it.directory===directory && it.tracking==tracking && it.mode.channels==mode.channels && it.linked==linked}?.tracked?:if(tracking)terminals(mode.channels).filter {it.id in linked}.sortedBy {it.kind!=Kind.HOSPITAL} else emptyList()
    val counts:Map<String,List<StockCount>> = previous?.takeIf {it.current?.id==current?.id && it.stock.counts===stock.counts}?.counts?:stock.counts.filter {it.product==current?.id}.groupBy {it.terminal}
    val latest:List<StockCount> = previous?.takeIf {it.tracked===tracked && it.counts===counts}?.latest?:tracked.mapNotNull {counts[it.id]?.firstOrNull()}

    val stockSections:Map<Kind,List<DirectoryItem>> = previous?.takeIf {it.tracked===tracked}?.stockSections?:tracked.groupBy {it.kind}

    val pharmacies:Set<String> = previous?.takeIf {it.directory===directory}?.pharmacies?:directory.asSequence().filter {it.kind==Kind.PHARMACY}.map {it.id}.toSet()
    val activity:List<ActivityRow> = previous?.takeIf {it.rows===rows && it.productOrders===productOrders && it.pharmacies==pharmacies}?.activity?:activityRows(current?.id.orEmpty(),rows,productOrders,pharmacies)
    val activityMonths:Map<String,List<ActivityRow>> = previous?.takeIf {it.activity===activity}?.activityMonths?:activity.groupBy {it.month}
    val unknownShop:Boolean=previous?.takeIf {it.activity===activity}?.unknownShop?:activity.any {it.terminalKey()==UNKNOWN_SHOP}
    val stockActivity:Map<String?,List<ActivityRow>> = previous?.takeIf {it.tracking==tracking && it.activity===activity}?.stockActivity?:if(tracking)activity.groupBy {it.stockTerminal()} else emptyMap()
    val estimates:Map<String,Estimate> = previous?.takeIf {it.stockActivity===stockActivity && it.counts===counts && it.tracked==tracked && it.mode.purchases==mode.purchases && it.excluded==excluded}?.estimates?:tracked.associate {it.id to stockActivity[it.id].orEmpty().estimate(counts[it.id]?.firstOrNull(),mode.purchases && it.id !in excluded)}
    val stockTotal:Long? = if(previous!=null && previous.estimates===estimates)previous.stockTotal else estimates.values.asSequence().mapNotNull {it.quantity}.reduceOrNull(Long::plus)
    val plan:PlanIndex=previous?.takeIf {it.current?.id==current?.id && it.plans===plans && it.goals===goals}?.plan?:PlanIndex(current?.id.orEmpty(),plans,goals)
    val performance:List<ActivityRow> = previous?.takeIf {it.current?.id==current?.id && it.activity===activity && it.rules===rules && it.modes==modes && it.plans===plans}?.performance?:activity.performance(current?.id.orEmpty(),rules,modes,plan)
    val months:Map<String,List<ActivityRow>> = previous?.takeIf {it.performance===performance}?.months?:performance.groupBy {it.month}
    val monthly:Map<String,Long> = previous?.takeIf {it.performance===performance}?.monthly?:months.mapValues {(_,rows)->rows.sumOf {it.quantity}}
    val book:AccountBook=previous?.takeIf {it.accounts===accounts && it.activity===activity && it.bills===bills && it.fees==fees}?.book?:if(fees.company)accounts.book(fees.product,activity,bills) else AccountBook()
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
