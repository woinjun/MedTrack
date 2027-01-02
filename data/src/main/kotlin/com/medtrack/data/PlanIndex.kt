package com.medtrack.data

import kotlinx.coroutines.flow.first
import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.YearMonth
import java.util.TreeMap

const val UNKNOWN_SHOP="@unassigned"
fun ActivityRow.terminalKey()=stockTerminal()?.takeIf {it.isNotBlank()}?:UNKNOWN_SHOP

class PlanIndex(product:String,rows:List<TerminalPlan>,goals:List<MonthlyGoal>){
    private val scopes=TreeMap<String,MutableSet<String>>()
    private val targets=mutableMapOf<String,MutableMap<String,Long>>()
    val totals=goals.filter {it.unit=="product:"+product}.associate {it.month to it.quantity}
    init {
        for(row in rows)if(row.product==product){
            if(row.scope){
                val ids=scopes.getOrPut(row.month){mutableSetOf()}
                if(row.terminal.isNotEmpty())ids.add(row.terminal)
            }else targets.getOrPut(row.month){mutableMapOf()}[row.terminal]=row.quantity
        }
    }
    fun scope(month:String):Set<String>?=scopes.floorEntry(month)?.value
    fun includes(row:ActivityRow)=scopes.isEmpty() || scope(row.month)?.contains(row.terminalKey())!=false
    fun targets(month:String):Map<String,Long> = targets[month].orEmpty()
    fun target(month:String,id:String)=targets[month]?.get(id)?.takeIf {scope(month)?.contains(id)!=false}
}

suspend fun SalesRepository.savePlan(product:String,month:String,total:Long,targets:Map<String,Long>,
    scope:Set<String>?,rule:PerformanceRule?)=db.withTransaction {
    YearMonth.parse(month)
    val dao=db.sales()
    require(dao.product(product)?.active==true)
    require(total in 0..1000000000000L && targets.all {it.key.isNotBlank() && it.value in 0..1000000000000L})
    if(rule!=null){
        require(rule.product==product && rule.start==month)
        if(dao.exactRule(product,month)!=rule)saveRule(rule)
    }
    val key="product:"+product
    if(dao.goalValue(month,key)!=total.takeIf {it>0}){
        if(total==0L)dao.clearGoal(month,key) else dao.save(MonthlyGoal(month,key,total))
    }
    // A null scope inherits the previous selection. An explicit empty scope still needs its marker.
    val old=dao.monthPlan(product,month).filter {scope!=null || !it.scope}.toSet()
    val next=buildSet {
        for((id,q) in targets)if(q>0)add(TerminalPlan(product,month,false,id,q))
        if(scope!=null)for(id in scope+"")add(TerminalPlan(product,month,true,id))
    }
    if(old!=next){
        dao.removePlan((old-next).toList())
        dao.savePlan((next-old).toList())
    }
}

suspend fun SalesRepository.loadPlan(id:String)=PlanIndex(id,plans.first(),goals.first())
