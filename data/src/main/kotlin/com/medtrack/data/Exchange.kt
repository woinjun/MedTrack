package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import java.time.*
import javax.inject.Inject

val columns=linkedMapOf(
    "客户" to listOf("姓名","医院","科室","职称","手机号","备注"),
    "产品" to listOf("产品","规格","单位","结算价","生效日期","截止日期","备注"),
    "销量" to listOf("客户","医院","产品","规格","单位","日期或月份","结束日期","数量","结算价","备注","院内外","药店"),
    "进货" to listOf("日期","终端类型","归属终端","产品","规格","单位","录入方式","数量","统计状态","备注"),
    "结算" to listOf("客户","医院","产品","规格","单位","日期","结算方式","金额","备注"),
    "余额转账" to listOf("转出医生","接收医生","产品","规格","单位","日期","金额","备注","编号"),
    "费用" to listOf("客户","医院","日期","月份","类型","金额","服务说明","依据","备注"),
    "付款" to listOf("客户","医院","日期","支付方式","金额","依据","备注"),
    "抵扣" to listOf("客户","付款单号","费用单号","日期","金额","状态")
)
private class Preview:Exception()
class Exchange @Inject constructor(val db:MedTrackDatabase) {
    private val contacts=ContactRepository(db)
    private val sales=SalesRepository(db)
    private val finance=FinanceRepository(db)
    suspend fun export(kind:String,selected:List<String>,from:String="",to:String=""):Grid=db.withTransaction {
        val start=if(from.isBlank()) YearMonth.of(1,1) else YearMonth.parse(from)
        val end=if(to.isBlank()) YearMonth.of(9999,12) else YearMonth.parse(to)
        require(start<=end) {"开始月份不能晚于结束月份"}
        fun inside(s:String)=YearMonth.parse(s.take(7)) in start..end
        fun created(ms:Long)=YearMonth.from(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())) in start..end
        val people=if(kind=="产品" || kind=="进货")emptyMap() else contacts.people.first().associateBy {it.id}
        val directory=if(kind=="产品" || kind=="销量")emptyMap() else contacts.directory.first().associateBy {it.id}
        val dir=directory.mapValues {it.value.name}
        val products=if(kind=="客户")emptyMap() else sales.products.first().associateBy {it.id}
        val prices=if(kind=="产品")sales.rates.first().groupBy {it.product} else emptyMap()
        val firstDay=start.atDay(1).toString()
        val lastDay=end.atEndOfMonth().toString()
        val header=columns.getValue(kind)+when(kind) {
            "费用","付款"->listOf("单号","状态","已抵扣","凭证摘要")
            "销量"->listOf("状态","批次")
            "客户","产品"->listOf("状态")
            else->emptyList()
        }
        val positions=header.indices.filter {header[it] in selected || header[it] !in columns.getValue(kind)}
        require(selected.isNotEmpty())
        val rows=mutableListOf<List<String>>()
        rows.add(positions.map {header[it]})
        fun add(vararg cells:String?) {rows.add(positions.map {cells[it].orEmpty()})}
        when(kind) {
            "客户"->people.values.filter {created(it.created)}.forEach {c->
                add(c.name,dir[c.hospital],dir[c.department],dir[c.title],c.phone,c.note,if(c.archived) "归档" else "在册")}
            "产品"->products.values.filter {created(it.created)}.forEach {p->
                prices[p.id].orEmpty().ifEmpty {listOf(null)}.forEach {r->
                    add(p.name,p.spec,p.unit,r?.let {amount(it.cents,2)},r?.start,r?.end,p.note,if(p.active)"启用" else "停用")
                }}
            "结算","余额转账"->db.sales().entryExport(firstDay,lastDay,kind=="结算").forEach {e->
                val p=products.getValue(e.product)
                val c=people.getValue(e.customer)
                if(e.recipient==null)add(c.name,dir[c.hospital],p.name,p.spec,p.unit,e.date,e.method,amount(e.cents,2),e.note)
                else add(c.name,people[e.recipient]?.name,p.name,p.spec,p.unit,e.date,amount(e.cents,2),e.note,e.id)
            }
            "进货"->db.sales().purchaseExport(firstDay,lastDay).forEach {o->
                val p=products[o.product]
                add(if(o.monthly)o.month else o.date+o.through?.let {" 至 "+it}.orEmpty(),if(directory[o.hospital]?.kind==Kind.PHARMACY)"药店" else "医院",dir[o.hospital],p?.name,p?.spec,p?.unit,
                    if(o.monthly)"整月" else if(o.through!=null)"区间" else "单日",
                    amount(o.quantity),if(o.counted)"已计入" else "留档",o.note)
            }
            "销量"->db.sales().salesExport(start.toString(),end.toString()).forEach {l->
                val s=l.sale
                add(people[s.customer]?.name,s.hospitalName,products[s.product]?.name,products[s.product]?.spec,s.unit,
                    s.day?:s.month,s.through,amount(s.quantity),s.lockedPrice?.let {amount(it,2)},s.note,if(s.shop==null)"院内" else "院外",s.shop,when {s.voided->"已作废";l.counted->"已计入";else->"未计入"},s.batch)}
            "抵扣"->{
                val book=finance.ledger.first()
                book.links.filter {inside(it.date)}.forEach {a->
                    add(people[book.byId[a.payment]?.customer]?.name,a.payment,a.expense,a.date,amount(a.cents,2),if(a.cancelled==null) "有效" else "已撤销")}
            }
            else->{
                val book=finance.ledger.first()
                book.docs.filter {it.payment==(kind=="付款") && inside(it.month)}.forEach {v->
                    val rest=arrayOf(v.id,book.status(v),amount(book.used(v),2),v.digest)
                    if(v.payment) add(people[v.customer]?.name,dir[v.hospital],v.date,v.category,amount(v.cents,2),v.basis,v.note,*rest)
                    else add(people[v.customer]?.name,dir[v.hospital],v.date,v.month,v.category,amount(v.cents,2),v.description,v.basis,v.note,*rest)
                }
            }
        }
        rows
    }

    suspend fun importRows(kind:String,grid:Grid,mapping:Map<String,String>,commit:Boolean) {
        require(grid.size in 2..5001 && kind!="进货" && kind!="抵扣" && kind!="余额转账") {"仅支持 1 至 5000 行新增记录"}
        val header=grid.first()
        require(header.distinct().size==header.size) {"列名不能重复"}
        val indexes=mapping.mapValues {header.indexOf(it.value)}
        require(indexes.values.filter {it>=0}.let {it.distinct().size==it.size}) {"一列只能映射到一个字段"}
        try {
            db.withTransaction {
                val dir=contacts.directory.first().toMutableList()
                val people=contacts.people.first()
                val products=sales.products.first()
                val opts=sales.options.first()
                val enabled=sales.config.first().channels
                val added=mutableMapOf<List<String>,Product>()
                val seen=hashSetOf<List<String>>()
                suspend fun item(type:Kind,name:String,parent:String=""):String? {
                    if(name.isBlank()) return null
                    val old=dir.firstOrNull {it.kind==type && it.name==name && it.parent==parent}
                    if(old!=null) return old.id
                    val value=DirectoryItem(kind=type,name=name,parent=parent)
                    contacts.saveItem(value);dir.add(value)
                    return value.id
                }
                grid.drop(1).forEachIndexed {i,row->
                    try {
                        fun cell(key:String)=row.getOrNull(indexes[key]?:-1)?.trim().orEmpty()
                        fun required(key:String)=cell(key).also {require(it.isNotEmpty()) {"缺少$key"}}
                        fun optional(key:String,scale:Int)=cell(key).takeIf {it!=""}?.let {parseAmount(it,scale)}
                        require(seen.add(columns.getValue(kind).map {cell(it)})) {"文件内存在重复记录"}
                        require(row.getOrNull(header.indexOf("状态")).orEmpty() !in setOf("已作废","未计入","归档","停用","已撤销")) {"请先移除无效或停用记录"}
                        val note=cell("备注")
                        when(kind) {
                            "客户"->{
                                val h=requireNotNull(item(Kind.HOSPITAL,required("医院")))
                                contacts.save(Customer(name=required("姓名"),hospital=h,department=item(Kind.DEPARTMENT,cell("科室"),h),
                                    title=item(Kind.TITLE,cell("职称")),phone=cell("手机号").removePrefix("'+").let {if(cell("手机号").startsWith("'+")) "+"+it else it},note=note),emptyMap(),false)
                            }
                            "产品"->{
                                val key=listOf(required("产品"),required("单位"),cell("规格"))
                                val p=added.getOrPut(key){Product(name=key[0],unit=key[1],spec=key[2],note=note)}
                                val price=optional("结算价",2)
                                if(price==null){
                                    require(db.sales().product(p.id)==null) {"产品重复"}
                                    sales.product(p)
                                }else {
                                    val r=ProductRate(product=p.id,start=LocalDate.parse(required("生效日期")).toString(),
                                        end=LocalDate.parse(cell("截止日期").ifBlank {"9999-12-31"}).toString(),cents=price)
                                    sales.saveProfile(p,(db.sales().prices(p.id)+r).sortedBy {it.start})
                                }
                            }
                            else->{
                                val customer=required("客户")
                                val c=people.singleOrNull {p->!p.archived && p.name==customer &&
                                    (cell("医院")=="" || dir.any {it.id==p.hospital && it.name==cell("医院")})}
                                require(c!=null) {"客户不存在或同名，请核对医院"}
                                if(kind=="销量" || kind=="结算") {
                                    val name=required("产品")
                                    val p=products.singleOrNull {it.active && it.name==name && it.spec==cell("规格") && it.unit==cell("单位")}
                                    require(p!=null) {"产品、规格或单位不匹配"}
                                    if(kind=="结算"){
                                        val e=BookEntry(product=p.id,customer=c.id,date=required("日期"),method=required("结算方式"),cents=parseAmount(required("金额"),2),note=note)
                                        require(!db.sales().duplicatePayment(e.customer,e.product,e.date,e.cents)) {"已有相同结算"}
                                        sales.post(e)
                                        return@forEachIndexed
                                    }
                                    val channel=if(enabled && cell("渠道").isNotBlank()) opts.singleOrNull {it.channel && it.name==cell("渠道")}?.id.orEmpty() else "_"
                                    require(enabled || cell("渠道") in listOf("","未分类")) {"请先启用渠道"}
                                    val date=required("日期或月份")
                                    require(cell("院内外") in listOf("","院内","院外") && (cell("药店").isBlank() || cell("院内外")=="院外")) {"请核对院内外和药店"}
                                    val outlet=if(cell("院内外")=="院外")cell("药店").trim() else null
                                    val input=SaleInput(c.id,p.id,channel,date,date.length==7,parseAmount(required("数量")),note,
                                        through=cell("结束日期").ifBlank {null},requirePrice=channel=="_",outlet=outlet)
                                    require(input.quantity>0) {"数量须大于零"}
                                    if(channel=="_"){
                                        sales.recordRange(listOf(input),emptySet())
                                        optional("结算价",2)?.let {price->require(db.sales().existing(p.id,c.id,date.take(7)).first {it.batch==input.batch}.lockedPrice==price) {"结算价不符，请核对历史价格"}}
                                    }else sales.record(input)
                                } else {
                                    val pay=kind=="付款"
                                    val date=required("日期")
                                    val v=Voucher(payment=pay,customer=c.id,cents=parseAmount(required("金额"),2),date=date,
                                        month=if(pay) date.take(7) else cell("月份").ifEmpty {date.take(7)},
                                        category=required(if(pay) "支付方式" else "类型"),basis=required("依据"),
                                        description=if(pay) "" else required("服务说明"),note=note,draft=!pay)
                                    require(!db.finance().duplicate(v.customer,pay,date,v.cents)) {"已有同客户同日同金额单据，请手工核对"}
                                    finance.save(v)
                                }
                            }
                        }
                    } catch(e:CancellationException) {throw e}
                    catch(e:Exception) {
                        val why=when(e) {
                            is DuplicateContact->"姓名或手机号重复"
                            is ReviewSale->"销量重复或日月来源冲突，请单独录入"
                            is DateTimeException->"日期请使用 YYYY-MM-DD，月份请使用 YYYY-MM"
                            is IllegalArgumentException->e.message
                            else->"记录无效，请检查必填项或重复项"
                        }
                        throw IllegalArgumentException("第 ${i+2} 行：$why。整批未写入。")
                    }
                }
                if(!commit) throw Preview()
            }
        } catch(_:Preview) { /* Validation deliberately rolls back. */ }
    }
}
