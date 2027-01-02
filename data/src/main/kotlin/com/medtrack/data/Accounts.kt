package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.flow.combine

data class Accounts(val flags:List<FeeSwitch> = emptyList(),val rules:List<FundingRule> = emptyList(),
    val credits:List<CompanyCredit> = emptyList()){
    fun flags(id:String)=flags.find {it.product==id}?:FeeSwitch(id)
    fun history(id:String)=rules.filter {it.product==id}.sortedBy {it.month}
}
val SalesRepository.accounts get()=db.accounts().run { combine(switches(),rules(),credits(),::Accounts) }

fun List<FundingRule>.at(month:String)=lastOrNull {it.month<=month}
suspend fun SalesRepository.configure(row:FundingRule)=db.withTransaction {
    val dao=db.accounts()
    require(dao.flags(row.product)?.company==true)
    val history=dao.history(row.product)
    val month=YearMonth.parse(row.month)
    require(month<=YearMonth.now() && (history.isEmpty() || month>=YearMonth.now())) {"已生效的历史月份不能修改"}
    require(row.price in 0..100000000L && row.opening in -100000000000000L..100000000000000L)
    require(row.inside in 0..1 && row.outside in 0..1)
    require(row.manual || dao.payments(row.product).none {it.day.take(7)>=row.month}) {"已有手动到账，请先核对到账记录"}
    dao.save(row.copy(opening=if(history.isEmpty())row.opening else history.firstOrNull {it.month==row.month}?.opening?:0))
}
suspend fun SalesRepository.receive(row:CompanyCredit)=db.withTransaction {
    val dao=db.accounts()
    require(row.cents in 1..100000000000000L && LocalDate.parse(row.day)<=LocalDate.now()) {"请检查日期和金额"}
    require(dao.flags(row.product)?.company==true && dao.history(row.product).at(row.day.take(7))?.manual==true) {"该月份未启用手动到账"}
    dao.insert(row)
}
suspend fun SalesRepository.reverse(row:CompanyCredit)=db.accounts().delete(row)

data class Movement(val day:String,val cents:Long,val label:String,val receipt:CompanyCredit?=null)
data class AccountBook(val opening:Long=0,val due:Long=0,val lines:List<Movement> = emptyList(),
    val income:Long=0,val spent:Long=0){
    val balance=opening+income-spent
}

// Derive automatic credits from counted rows only. Corrections and voids then need no compensating entries.
fun Accounts.book(id:String,activity:List<ActivityRow>,entries:List<BookEntry>,details:Boolean=true):AccountBook {
    val history=history(id)
    val start=history.firstOrNull()?:return AccountBook()
    val monthly=mutableMapOf<String,FundingRule>()
    val scopes=history.associateWith {it.terminals?.split('|')?.toSet()}
    val rows=mutableListOf<Movement>()
    var due=0L
    var income=0L
    var spent=0L
    for(a in activity){
        if(a.month<start.month || (a.order?.product?:a.sale?.product)!=id)continue
        val r=monthly.getOrPut(a.month){history.at(a.month)?:start}
        if(scopes[r]?.contains(a.terminalKey())==false)continue
        if((if(a.pharmacy)r.outside else r.inside)!=(if(a.order!=null)0 else 1))continue
        val value=lineCents(a.quantity,r.price)
        due+=value
        if(!r.manual && value!=0L){
            income+=value
            if(details)rows+=Movement(a.end,value,if(a.order!=null)"进货划入" else "纯销划入")
        }
    }
    for(credit in credits)if(credit.product==id && history.at(credit.day.take(7))?.manual==true){
        income+=credit.cents
        if(details)rows+=Movement(credit.day,credit.cents,credit.note.ifBlank {"公司到账"},credit)
    }
    for(entry in entries)if(!entry.adjustment && entry.product==id && entry.recipient==null && entry.date.take(7)>=start.month){
        spent+=entry.cents
        if(details)rows+=Movement(entry.date,-entry.cents,"兑现 · "+entry.method)
    }
    rows.sortByDescending {it.day}
    return AccountBook(start.opening,due,rows,income,spent)
}

data class Estimate(val quantity:Long?,val note:String)
fun List<ActivityRow>.estimate(last:StockCount?,allowOrders:Boolean):Estimate {
    if(last==null)return Estimate(null,"待首次盘点")
    if(!allowOrders)return Estimate(last.quantity,"仅实盘 · "+last.day)
    var q=last.quantity
    for(row in this){
        if(row.stockTerminal()!=last.terminal || (row.order?.product?:row.sale?.product)!=last.product || row.end<=last.day)continue
        if(row.start<=last.day)return Estimate(null,"跨盘点区间 · 待核对")
        q+=if(row.order!=null)row.quantity else -row.quantity
    }
    return Estimate(q,(if(q<0)"负库存 · 请核对" else "暂估")+" · "+last.day+" 实盘")
}
