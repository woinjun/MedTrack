package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.map

fun parseAmount(raw:String,scale:Int=3):Long {
    require(raw.trim().matches(Regex("[0-9]+([.][0-9]{1,$scale})?"))) { "请填写非负数，最多 $scale 位小数" }
    return try { BigDecimal(raw.trim()).movePointRight(scale).longValueExact() }
    catch(_:ArithmeticException) { throw IllegalArgumentException("数值过大") }
}
fun amount(value:Long,scale:Int=3)=BigDecimal.valueOf(value,scale).stripTrailingZeros().toPlainString()
fun List<Sale>.totals(divisor:Int=1):String {
    val sums=linkedMapOf<String,BigDecimal>()
    for(row in this) sums[row.unit]=(sums[row.unit]?:BigDecimal.ZERO)+BigDecimal.valueOf(row.quantity,3)
    return sums.entries.joinToString("\n") { (unit,total)->
        total.divide(divisor.toBigDecimal(),3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+" "+unit
    }.ifEmpty { "—" }
}

fun Sale.inside(start:LocalDate,end:LocalDate):Boolean {
    if(day!=null) return LocalDate.parse(day) in start..end && LocalDate.parse(through?:day)<=end
    val m=YearMonth.parse(month)
    return m.atDay(1)>=start && m.atEndOfMonth()<=end
}
fun financialStart(month:YearMonth,start:Int)=YearMonth.of(month.year-(if(month.monthValue<start) 1 else 0),start)

fun quarterStart(month:YearMonth,start:Int):YearMonth {
    val y=financialStart(month,start)
    return y.plusMonths(java.time.temporal.ChronoUnit.MONTHS.between(y,month)/3*3)
}

private val defaults=listOf("盒","支","瓶","套","院内渠道","院外渠道","其他渠道").mapIndexed { i,name->
    SalesOption("default-$i",name,i>=4)
}
private fun merge(rows:List<SalesOption>)=(defaults+rows).associateBy { it.id }.values.toList()
data class SaleInput(val customer:String,val product:String,val channel:String,val date:String,
    val monthly:Boolean,val quantity:Long,val note:String="",val batch:String=newId(),val split:Map<String,Long> = emptyMap(),val through:String?=null,val requirePrice:Boolean=false,val outlet:String?=null,val pharmacyId:String?=null)
class ReviewSale(val summary:String,val conflict:Boolean,val signature:String,val canAppend:Boolean=false,val crossing:List<Sale> = emptyList(),val appendSignature:String?=null):Exception()

class AllocateSale(val input:SaleInput,val choices:List<Affiliation>):
    IllegalArgumentException("该时段有多个医院或科室，请选择销量归属")

fun matchingHistory(history:List<Affiliation>,month:YearMonth,day:LocalDate?,through:LocalDate?=null):List<Affiliation> {
    val zone=ZoneId.systemDefault()
    val start=(day?:month.atDay(1)).atStartOfDay(zone).toInstant().toEpochMilli()
    val end=(through?:day?:month.atEndOfMonth()).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val matches=history.filter { it.since<end && (it.until?:Long.MAX_VALUE)>start }.sortedBy { it.since }
    return matches.ifEmpty { history.minByOrNull { it.since }?.let { listOf(it) }.orEmpty() }
}

@Singleton
class SalesRepository @Inject constructor(internal val db:MedTrackDatabase) {
    private val dao=db.sales()
    val products=dao.products()
    val purchases=dao.purchases()
    val rules=dao.rules()
    val modes=dao.modes()
    val productModes=dao.productModes()
    fun changes(product:String)=dao.changes(product)
    fun revisions(record:String)=dao.revisions(record)
    val options=dao.options().map(::merge)
    val config=dao.config().map { it?:SalesConfig() }
    val lines=dao.lines()
    val goals=dao.goals()
    val plans=dao.plans()
    val rates=dao.rates()
    val entries=dao.entries()
    suspend fun target(month:YearMonth,unit:String,quantity:Long) {
        require(quantity>0 && unit.isNotBlank()) {"目标必须大于零"}
        dao.save(MonthlyGoal(month.toString(),unit,quantity))
    }
    suspend fun price(rate:ProductRate)=db.withTransaction {
        require(rate.cents>=0 && LocalDate.parse(rate.start)<=LocalDate.parse(rate.end)) {"请检查单价与日期"}
        val previous=dao.prices(rate.product)
        val old=previous.find {it.id==rate.id}
        val adjusted=previous.filterNot {it.id==rate.id}.map { other ->
            when {
                old!=null && LocalDate.parse(other.end).plusDays(1).toString()==old.start ->
                    other.copy(end=LocalDate.parse(rate.start).minusDays(1).toString())
                old!=null && LocalDate.parse(other.start).minusDays(1).toString()==old.end ->
                    other.copy(start=LocalDate.parse(rate.end).plusDays(1).toString())
                else->other
            }
        }
        require(adjusted.all {it.start<=it.end && (it.end<rate.start || it.start>rate.end)}) {"日期重叠或相邻时段过短"}
        adjusted.filterNot {it in previous}.forEach {dao.save(it)}
        dao.save(rate)
    }
    suspend fun configure(cfg:SalesConfig) {
        require(cfg.yearStart in 1..12)
        dao.save(cfg)
    }
    suspend fun option(o:SalesOption)=db.withTransaction {
        val all=merge(dao.optionRows())
        val n=o.name.trim()
        require(n.isNotBlank() && n!="未分类" && all.none { it.id!=o.id && it.channel==o.channel && it.name==n }) { "名称为空、重复或保留" }
        val old=all.find { it.id==o.id }
        require(o.channel || old==null || old.name==n) { "请新增单位，保留原单位含义" }
        dao.save(o.copy(name=n))
    }
    suspend fun product(p:Product)=db.withTransaction {
        require(p.name.isNotBlank()) { "请填写产品名称" }
        require(!dao.duplicate(p.name.trim(),p.spec.trim(),p.unit,p.id)) {
            "已存在同名、同规格、同单位的产品"
        }
        val old=dao.product(p.id)
        require(old?.unit==p.unit || merge(dao.optionRows()).any { !it.channel && it.active && it.name==p.unit }) { "请选择有效单位" }
        if(old!=null && (dao.used(p.id)||dao.prices(p.id).isNotEmpty())) require(old.unit==p.unit && old.spec==p.spec) { "已有业务记录，变更规格或单位请新建产品" }
        dao.save(p.copy(name=p.name.trim(),spec=p.spec.trim(),sortOrder=if(old==null)dao.nextProduct() else old.sortOrder))
    }
    // 只更新启用状态，不能用编辑页尚未保存的草稿覆盖历史资料。
    suspend fun setProductActive(id:String,active:Boolean)=db.withTransaction {
        val stored=requireNotNull(dao.product(id)) { "产品已不存在" }
        dao.save(stored.copy(active=active))
    }
    suspend fun delete(p:Product)=db.withTransaction {
        require(!dao.used(p.id)) { "已有业务记录，请停用产品" }
        db.stock().resetPurchases(p.id)
        db.stock().disable(p.id)
        db.stock().unlink(p.id)
        dao.remove(p)
    }
    suspend fun switchSource(key:String,monthly:Boolean)=db.withTransaction {
        require(dao.bucket(key).any { (it.day==null)==monthly }) { "所选来源已不存在" }
        dao.decide(SourceChoice(bucket=key,monthly=monthly))
    }
    suspend fun void(s:Sale)=db.withTransaction {
        val remaining=dao.bucket(s.bucket).filterNot { it.batch==s.batch }
        val selected=dao.choice(s.bucket)?.monthly
        require(remaining.isEmpty() || remaining.any { (it.day==null)==selected }) { "请先切换至另一来源，再作废当前来源的最后一笔" }
        dao.cancel(s.batch)
    }
    suspend fun record(input:SaleInput,review:String?=null,useMonth:Boolean?=null,accepted:Set<String> = emptySet())=db.withTransaction {
        if(dao.submitted(input.batch)) return@withTransaction
        val p=dao.product(input.product)
        val c=db.contacts().customer(input.customer)
        require(p!=null && p.active && c!=null && !c.archived) { "请选择在册客户和启用的产品" }
        val channel=if(dao.settings()?.channels==false) "_" else input.channel
        require(channel=="_" || merge(dao.optionRows()).any { it.channel && it.active && it.id==channel }) { "请选择有效渠道" }
        val day=if(input.monthly) null else LocalDate.parse(input.date)
        val month=day?.let { YearMonth.from(it) }?:YearMonth.parse(input.date)
        val rate=dao.prices(p.id).singleOrNull {it.start<=(day?:month.atDay(1)).toString() && it.end>=(input.through?:(day?:month.atEndOfMonth()).toString())}
        if(rate!=null)require(input.quantity.toBigDecimal()*rate.cents.toBigDecimal()<=100000000000000000L.toBigDecimal()) {"结算金额过大"}
        if(input.requirePrice)require(rate!=null) {"所选期间没有统一结算价，请先设置单价或分段录入"}
        val contacts=db.contacts()
        val name=input.outlet?.trim()
        require(name==null || !isPharmacyHeader(name)) {"药店列包含表头，请检查导入内容"}
        val pharmacy=when {
            input.pharmacyId!=null->requireNotNull(contacts.item(input.pharmacyId)) {"药店不存在"}
            name.isNullOrEmpty()->null
            else->contacts.byName(Kind.PHARMACY,name) ?: DirectoryItem(kind=Kind.PHARMACY,name=name,parent=requireNotNull(c.hospital)).also {contacts.save(it)}
        }
        require(pharmacy==null || pharmacy.kind==Kind.PHARMACY && pharmacy.active) {"请选择启用的药店"}
        require(pharmacy==null || c.hospital in pharmacy.hospitalIds) {"请重新选择该客户所属医院的药店"}
        val outlet=pharmacy?.name ?: name
        // Continue using an old month's bucket after upgrading or renaming a pharmacy.
        val original=pharmacy?.let {store->dao.existing(p.id,c.id,month.toString()).firstOrNull {it.pharmacyId==store.id}?.bucket}
        val source=pharmacy?.let {"pharmacy:"+it.id} ?: if(outlet==null)channel else "outside:"
        val key=original ?: listOf(c.id,p.id,source,month).joinToString("/")
        val prior=dao.bucket(key)
        val history=matchingHistory(dao.affiliations(c.id),month,day,input.through?.let {LocalDate.parse(it)})
        require(history.isNotEmpty()) { "客户缺少归属信息" }
        if(history.size>1 && input.split.isEmpty() && input.quantity>0)
            throw AllocateSale(input,history)
        val split=if(history.size==1 && input.split.isEmpty()) mapOf(history.first().id to input.quantity) else input.split
        require(input.quantity>=0 && split.keys.all { id->history.any { it.id==id } } &&
            split.values.all { it>=0 } && split.values.fold(0L,Math::addExact)==input.quantity && split.isNotEmpty()) { "各归属分配之和必须等于销量" }
        val monthly=prior.filter { it.day==null }
        val daily=prior.filter { it.day!=null }
        val crossing=if(input.monthly)emptyList() else daily.filter {
            intersects(requireNotNull(it.day),it.through,input.date,input.through)
        }
        val duplicate=if(input.monthly)monthly.isNotEmpty() else crossing.isNotEmpty()
        val conflict=if(input.monthly) daily.isNotEmpty() else monthly.isNotEmpty()
        if(duplicate || conflict){
            val revision=prior.sortedBy {it.id}.map {it.id+":"+it.quantity}.toString()+dao.choice(key)?.seq
            val sig=input.toString()+revision
            if((review!=sig && sig !in accepted) || conflict && useMonth==null){
                val dailySum=daily.sumOf { BigDecimal.valueOf(it.quantity,3) }+if(input.monthly) BigDecimal.ZERO else BigDecimal.valueOf(input.quantity,3)
                val monthSum=if(input.monthly) input.quantity else monthly.sumOf { it.quantity }
                val canAppend=input.monthly && conflict && !duplicate
                val summary=buildList {
                    if(duplicate && input.monthly)add("原整月总量 "+amount(monthly.sumOf {it.quantity})+" "+p.unit+"，本次 "+amount(input.quantity)+" "+p.unit+"。确认后替换原总量。")
                    if(crossing.isNotEmpty())add("日期与已有销量交叉。仅在本次为额外销量时继续累计。")
                    if(canAppend){
                        add("已有分段销量 "+amount(daily.sumOf {it.quantity})+" "+p.unit+"，本次填写 "+amount(input.quantity)+" "+p.unit+"。")
                        add("补录后合计 "+amount(Math.addExact(daily.sumOf {it.quantity},input.quantity))+" "+p.unit+"，按整月核对则只计 "+amount(input.quantity)+" "+p.unit+"。")
                    }else if(conflict)add("保存后分段合计 "+dailySum.stripTrailingZeros().toPlainString()+" "+p.unit+"，整月总量 "+amount(monthSum)+" "+p.unit+"。本次按"+(if(input.monthly)"整月总量" else "分段合计")+"统计，两种记录均保留。")
                }.joinToString("\n")
                val appendSignature=if(canAppend)input.copy(monthly=false,date=month.atDay(1).toString(),
                    through=month.atEndOfMonth().toString()).toString()+revision else null
                throw ReviewSale(summary,conflict,sig,canAppend,crossing,appendSignature)
            }
        }
        if(input.monthly) monthly.map { it.batch }.distinct().forEach { dao.cancel(it) }
        for((id,q) in split) {
            val a=history.single { it.id==id }
            if(q==0L && (input.quantity>0 || id!=split.keys.first())) continue
            require(pharmacy==null || a.hospital in pharmacy.hospitalIds) {"药店与历史归属医院不一致，请按医院分开录入或不指定药店"}
            dao.add(Sale(batch=input.batch,bucket=key,customer=c.id,product=p.id,channel=channel,month=month.toString(),
                day=day?.toString(),hospital=a.hospital,department=a.department,hospitalName=a.snapshot.substringBefore(" · "),
                departmentName=a.snapshot.substringAfter(" · ",""),quantity=q,unit=p.unit,description=p.name+" "+p.spec,note=input.note,through=input.through,lockedPrice=rate?.cents,outlet=outlet,pharmacyId=pharmacy?.id))
        }
        dao.decide(SourceChoice(bucket=key,monthly=if(conflict) requireNotNull(useMonth) else input.monthly))
    }
}

fun Sale.unitCents(rates:List<ProductRate>):Long? {
    lockedPrice?.let {return it}
    val period=YearMonth.parse(month)
    val start=day?:period.atDay(1).toString()
    val end=through?:day?:period.atEndOfMonth().toString()
    val price=rates.singleOrNull {it.product==product && it.start<=start && it.end>=end}?:return null
    return price.cents
}
fun Sale.productCents(rates:List<ProductRate>):BigDecimal? {
    return unitCents(rates)?.let {BigDecimal.valueOf(quantity,3).multiply(it.toBigDecimal())}
}
