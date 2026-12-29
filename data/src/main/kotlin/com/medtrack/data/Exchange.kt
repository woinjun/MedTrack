package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import java.time.*
import javax.inject.Inject

val columns=linkedMapOf(
    "客户" to listOf("姓名","医院","科室","职称","手机号","备注"),
    "产品" to listOf("产品","规格","单位","成本价","销售价","库存","备注"),
    "销量" to listOf("客户","医院","产品","规格","单位","渠道","日期或月份","数量","备注"),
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
        val people=contacts.people.first().associateBy {it.id}
        val dir=contacts.directory.first().associate {it.id to it.name}
        val products=sales.products.first().associateBy {it.id}
        val channels=sales.options.first().associate {it.id to it.name}
        val book=finance.ledger.first()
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
                add(p.name,p.spec,p.unit,p.cost?.let {amount(it,2)},p.price?.let {amount(it,2)},p.stock?.let {amount(it)},p.note,if(p.active) "启用" else "停用")}
            "销量"->sales.lines.first().filter {inside(it.sale.month)}.forEach {l->
                val s=l.sale
                add(people[s.customer]?.name,s.hospitalName,products[s.product]?.name,products[s.product]?.spec,s.unit,
                    channels[s.channel]?:"未分类",s.day?:s.month,amount(s.quantity),s.note,when {s.voided->"已作废";l.counted->"已计入";else->"未计入"},s.batch)}
            "抵扣"->book.links.filter {inside(it.date)}.forEach {a->
                add(people[book.byId[a.payment]?.customer]?.name,a.payment,a.expense,a.date,amount(a.cents,2),if(a.cancelled==null) "有效" else "已撤销")}
            else->book.docs.filter {it.payment==(kind=="付款") && inside(it.month)}.forEach {v->
                val rest=arrayOf(v.id,book.status(v),amount(book.used(v),2),v.digest)
                if(v.payment) add(people[v.customer]?.name,dir[v.hospital],v.date,v.category,amount(v.cents,2),v.basis,v.note,*rest)
                else add(people[v.customer]?.name,dir[v.hospital],v.date,v.month,v.category,amount(v.cents,2),v.description,v.basis,v.note,*rest)
            }
        }
        rows
    }

    suspend fun importRows(kind:String,grid:Grid,mapping:Map<String,String>,commit:Boolean) {
        require(grid.size in 2..5001 && kind!="抵扣") {"仅支持 1 至 5000 行新增记录"}
        val header=grid.first()
        val indexes=mapping.mapValues {header.indexOf(it.value)}
        require(indexes.values.filter {it>=0}.let {it.distinct().size==it.size}) {"一列只能映射到一个字段"}
        try {
            db.withTransaction {
                val dir=contacts.directory.first().toMutableList()
                val people=contacts.people.first()
                val products=sales.products.first()
                val opts=sales.options.first()
                val enabled=sales.config.first().channels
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
                            "产品"->sales.product(Product(name=required("产品"),unit=required("单位"),spec=cell("规格"),
                                cost=optional("成本价",2),price=optional("销售价",2),stock=optional("库存",3),note=note))
                            else->{
                                val customer=required("客户")
                                val c=people.singleOrNull {p->!p.archived && p.name==customer &&
                                    (cell("医院")=="" || dir.any {it.id==p.hospital && it.name==cell("医院")})}
                                require(c!=null) {"客户不存在或同名，请核对医院"}
                                if(kind=="销量") {
                                    val name=required("产品")
                                    val p=products.singleOrNull {it.active && it.name==name && it.spec==cell("规格") && it.unit==cell("单位")}
                                    require(p!=null) {"产品、规格或单位不匹配"}
                                    val channel=if(enabled) opts.singleOrNull {it.channel && it.name==cell("渠道")}?.id.orEmpty() else "_"
                                    require(enabled || cell("渠道") in listOf("","未分类")) {"请先启用渠道"}
                                    val date=required("日期或月份")
                                    sales.record(SaleInput(c.id,p.id,channel,date,date.length==7,parseAmount(required("数量")),note))
                                } else {
                                    val pay=kind=="付款"
                                    val date=required("日期")
                                    val v=Voucher(payment=pay,customer=c.id,cents=parseAmount(required("金额"),2),date=date,
                                        month=if(pay) date.take(7) else cell("月份").ifEmpty {date.take(7)},
                                        category=required(if(pay) "支付方式" else "类型"),basis=required("依据"),
                                        description=if(pay) "" else required("服务说明"),note=note,draft=!pay)
                                    require(db.finance().documents().none {it.customer==v.customer && it.payment==pay && it.date==date && it.cents==v.cents && it.cancelled==null}) {"已有同客户同日同金额单据，请手工核对"}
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
