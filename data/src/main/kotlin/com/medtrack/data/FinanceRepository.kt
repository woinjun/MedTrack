package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.map

private val standard=listOf("学术会议费用","讲课费","合法劳务费","其他合法业务费用","银行转账","现金","其他合法支付方式")
    .mapIndexed { i,name->FinanceOption("finance-$i",i>=4,name) }
fun money(n:Long)="¥"+n.toBigDecimal().movePointLeft(2).toPlainString()
val Voucher.valid get()=!draft && cancelled==null
fun Iterable<Long>.totalCents()=fold(0L,Math::addExact)
data class Overview(val due:Long,val settled:Long,val cash:Long) {
    val pending get()=due-settled
    val advance get()=cash-settled
    val rate:String get() {
        if(due==0L) return "—"
        val percent=settled.toBigDecimal().movePointRight(2).divide(due.toBigDecimal(),2,java.math.RoundingMode.HALF_UP)
        return when {
            settled<due && percent>=100.toBigDecimal()->">99.99%"
            settled>0 && percent.signum()==0->"<0.01%"
            else->percent.stripTrailingZeros().toPlainString()+"%"
        }
    }
}
data class Ledger(val docs:List<Voucher> = emptyList(),val links:List<Allocation> = emptyList(),
    val options:List<FinanceOption> = standard) {
    val byId=docs.associateBy {it.id}
    private val applied=buildMap<String,Long> {
        for(a in links) if(a.cancelled==null) {
            put(a.expense,Math.addExact(get(a.expense)?:0L,a.cents))
            put(a.payment,Math.addExact(get(a.payment)?:0L,a.cents))
        }
    }
    fun used(v:Voucher)=applied[v.id]?:0L
    fun left(v:Voucher)=v.cents-used(v)
    fun status(v:Voucher)=when {
        v.cancelled!=null->"已作废"
        v.draft->"草稿"
        v.payment->if(left(v)>0) "有预付款" else "已用完"
        left(v)==0L->"已全部结算"
        used(v)>0->"部分结算"
        else->"未结算"
    }
    fun overview(rows:List<Voucher> = docs):Overview {
        var due=0L
        var cash=0L
        var settled=0L
        for(v in rows) if(v.valid) {
            if(v.payment) cash=Math.addExact(cash,v.cents)
            else {
                due=Math.addExact(due,v.cents)
                settled=Math.addExact(settled,used(v))
            }
        }
        return Overview(due,settled,cash)
    }
}

@Singleton
class FinanceRepository @Inject constructor(private val db:MedTrackDatabase) {
    private val dao=db.finance()
    private suspend fun options()=(standard+dao.options()).associateBy {it.id}.values.toList()
    private suspend fun read()=Ledger(dao.documents(),dao.links(),options())
    val ledger=dao.changes().map { db.withTransaction {read()} }

    suspend fun option(o:FinanceOption)=db.withTransaction {
        val name=o.name.trim()
        require(name.isNotEmpty() && options().none {it.payment==o.payment && it.id!=o.id && it.name==name}) { "请填写不重复的名称" }
        dao.save(o.copy(name=name))
    }

    suspend fun save(v:Voucher,target:String="",apply:Long=0,editing:Boolean=false)=db.withTransaction {
        val old=dao.document(v.id)
        if(!editing && old!=null) return@withTransaction
        if(editing) require(old!=null && old.draft && old.cancelled==null && old.revision==v.revision &&
            old.customer==v.customer && !v.payment) { "草稿已更改，请刷新" }
        require(db.contacts().customer(v.customer)?.archived==false) { "请选择在册客户" }
        val day=LocalDate.parse(v.date)
        val month=YearMonth.parse(v.month)
        require(!v.payment || !v.draft && month==YearMonth.from(day)) { "付款月份须符合支付日期" }
        require(v.cents>0 && v.cancelled==null) { "金额必须大于零" }
        require(v.draft || (v.payment || v.description.isNotBlank()) && v.basis.isNotBlank()) { "请补充业务依据及费用服务说明" }
        require(options().any {it.payment==v.payment && it.active && it.name==v.category} || old?.category==v.category) { "请选择有效类型或支付方式" }
        val history=matchingHistory(db.sales().affiliations(v.customer),YearMonth.from(day),day)
        val a=history.singleOrNull()?:history.find {it.id==v.owner}
        require(a!=null) { "请选择发生日对应的医院和科室" }
        require(apply>=0 && (apply==0L && target.isEmpty() || apply>0 && v.payment && target.isNotEmpty())) { "请检查本次抵扣金额" }
        val saved=v.copy(hospital=a.hospital,department=a.department.orEmpty(),owner=a.id,
            created=old?.created?:System.currentTimeMillis(),confirmed=if(v.draft) null else System.currentTimeMillis(),revision=v.revision+1)
        if(!saved.draft) Math.addExact(dao.total(saved.payment),saved.cents)
        if(editing) dao.update(saved) else dao.insert(saved)
        if(apply>0) applyLink(Allocation(payment=v.id,expense=target,cents=apply,date=v.date))
        Unit
    }
    private suspend fun applyLink(a:Allocation) {
        if(dao.link(a.id)!=null) return
        val p=dao.document(a.payment)
        val e=dao.document(a.expense)
        require(p!=null && e!=null && p.valid && e.valid && p.payment && !e.payment && p.customer==e.customer) { "只能抵扣同一客户的有效费用" }
        require(LocalDate.parse(a.date)>=LocalDate.parse(p.date)) { "抵扣日期不能早于付款日期" }
        require(a.cents>0 && a.cents<=p.cents-dao.applied(p.id) && a.cents<=e.cents-dao.applied(e.id)) { "可用余额或未结算金额不足，请刷新后重试" }
        dao.insert(a.copy(cancelled=null,reason=""))
    }
    suspend fun allocate(a:Allocation)=db.withTransaction {applyLink(a)}
    suspend fun reverse(id:String,reason:String)=db.withTransaction {
        require(reason.isNotBlank()) { "请填写撤销原因" }
        val link=requireNotNull(dao.link(id))
        require(link.cancelled==null) { "已撤销" }
        dao.update(link.copy(reason=reason.trim(),cancelled=System.currentTimeMillis()))
    }
    suspend fun change(v:Voucher,reason:String,reopen:Boolean=false)=db.withTransaction {
        require(reason.isNotBlank()) { "请填写原因" }
        require(dao.document(v.id)==v && v.cancelled==null && dao.applied(v.id)==0L) { "单据已变化或存在有效抵扣，请先撤销抵扣" }
        require(!reopen || !v.payment && !v.draft)
        dao.update(v.copy(draft=reopen,reason=reason.trim(),revision=v.revision+1,
            cancelled=if(reopen) null else System.currentTimeMillis()))
    }
}

// Group by the hospital captured on the voucher, even after a customer transfers.
fun Ledger.byHospital()=docs.filter {it.valid}.groupBy {it.hospital}
    .mapValues {overview(it.value)}.entries.sortedByDescending {it.value.pending}

fun Ledger.byHospitalDoctors(hospital:String)=docs.filter {it.valid && it.hospital==hospital}
    .groupBy {it.customer}.mapValues {overview(it.value)}.entries.sortedByDescending {it.value.pending}
