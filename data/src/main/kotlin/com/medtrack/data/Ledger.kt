package com.medtrack.data

import com.medtrack.database.*
import java.time.YearMonth

data class LedgerEvent(val id:String,val date:String,val time:Long,val kind:Int,val label:String,
    val change:Long?,val note:String,val sale:Sale?=null,val price:Long?=null,val related:String?=null,val method:String="")

fun ledger(id:String,product:String,sales:List<Sale>,rates:List<ProductRate>,entries:List<BookEntry>):List<LedgerEvent>{
    val events=mutableListOf<LedgerEvent>()
    for(s in sales)if(!s.voided && s.product==product && s.customer==id){
        val date=s.through?:s.day?:YearMonth.parse(s.month).atEndOfMonth().toString()
        events.add(LedgerEvent(s.id,date,s.created,0,"纯销",s.earned(rates),s.note,s,s.unitCents(rates)))
    }
    for(b in entries)if(b.product==product && (b.customer==id || b.recipient==id)){
        val inward=b.recipient==id
        val pay=b.recipient==null
        events.add(LedgerEvent(b.id,b.date,b.created,if(b.adjustment)3 else if(pay)1 else 2,if(b.adjustment)"余额调整" else if(pay)"兑现" else if(inward)"转入" else "转出",
            if(inward)b.cents else -b.cents,b.note,related=if(inward)b.customer else b.recipient,method=b.method))
    }
    events.sortWith(compareBy<LedgerEvent> {it.date}.thenBy {it.time}.thenBy {it.id})
    return events
}
data class StatementData(val opening:Long,val closing:Long,val missing:Int,val events:List<LedgerEvent>)
fun List<LedgerEvent>.statement(from:String,to:String,kinds:Set<Int>):StatementData {
    var opening=0L
    var closing=0L
    var missing=0
    val shown=mutableListOf<LedgerEvent>()
    for(e in this){
        if(e.date>to)continue
        val delta=e.change
        if(delta==null)missing++ else {
            closing=Math.addExact(closing,delta)
            if(e.date<from)opening=Math.addExact(opening,delta)
        }
        if(e.date>=from && e.kind in kinds)shown.add(e)
    }
    return StatementData(opening,closing,missing,shown)
}
