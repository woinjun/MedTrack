package com.medtrack.app

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.medtrack.database.*
import com.medtrack.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29,35],application=Application::class)
class TransferTest {
    private val ctx=ApplicationProvider.getApplicationContext<Application>()
    private fun open()=Room.inMemoryDatabaseBuilder(ctx,MedTrackDatabase::class.java).build()
    @Test fun hospitalOrderFilteredSlotsAndBackup()=runBlocking {
        val db=open()
        val dir=java.io.File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val repo=ContactRepository(db)
            val people=listOf("甲","乙","丙","丁").mapIndexed {index,name->
                val c=Customer(name=name)
                repo.saveNamed(c,if(index==3)"乙医院" else "甲医院",if(index==1)"外科" else "内科","主任",emptyMap(),false)
                requireNotNull(db.contacts().customer(c.id))
            }
            val ids=people.map {it.id}
            val hospitals=listOf(people[0].hospital!!,people[3].hospital!!)
            db.saveOrder(OrderList.HOSPITALS,hospitals,hospitals.reversed())
            val visible=listOf(ids[0],ids[2])
            db.saveOrder(OrderList.CUSTOMERS,visible,visible.reversed())
            suspend fun order()=db.contacts().customers().first().map {it.id}
            assertEquals(ids.reversed(),order())
            assertTrue(runCatching {db.saveOrder(OrderList.CUSTOMERS,ids,ids.reversed())}.isFailure)
            assertTrue(runCatching {db.saveOrder(OrderList.CUSTOMERS,visible,visible.reversed())}.isFailure)
            val vault=Portable(db,dir)
            var first=""
            val backup=vault.create("test-pass"){first=it}
            vault.create("test-pass"){assertEquals(first,it)}
            db.saveOrder(OrderList.HOSPITALS,hospitals.reversed(),hospitals)
            vault.create("test-pass"){assertNotEquals(first,it)}
            assertTrue(vault.preview(backup.inputStream(),"test-pass").contains("医院 2"))
            vault.restore(backup.inputStream(),"test-pass",java.io.File(dir,"saved.mtb"))
            assertEquals(ids.reversed(),order())
        }finally {db.close();dir.deleteRecursively()}
    }

    @Test fun channelPerformanceAndPurchaseOverlap()=runBlocking {
        val db=open()
        val dir=java.io.File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val repo=SalesRepository(db)
            val c=Customer(name="甲")
            ContactRepository(db).saveNamed(c,"中心医院","内科","主任",emptyMap(),false)
            val h=requireNotNull(db.contacts().customer(c.id)?.hospital)
            val p=Product(name="甲产品")
            repo.saveProfile(p,listOf(ProductRate(product=p.id,start="2026-01-01",end="9999-12-31",cents=8000)))
            val inSale=SaleInput(c.id,p.id,"_","2026-12",true,800000,requirePrice=true)
            repo.recordRange(listOf(inSale,inSale.copy(outlet="第一药店",quantity=400000,batch=newId())),emptySet())
            val inside=Purchase(product=p.id,hospital=h,date="2026-12-01",monthly=true,quantity=1000000)
            val a=inside.copy(id=newId(),monthly=false,outlet="第一药店",quantity=200000)
            val b=a.copy(id=newId(),outlet="第二药店",quantity=300000)
            // Seed pre-1.8.5 purchases, including the former pharmacy-specific entries.
            listOf(inside,a,b).forEach {db.sales().save(it)}
            val sales=repo.lines.first().filter {it.counted}.map {it.sale}
            val rows=activityRows(p.id,sales,repo.purchases.first(),emptySet())
            for((mix,q) in mapOf((0 to 0) to 1500,(0 to 1) to 1400,(1 to 0) to 1300,(1 to 1) to 1200,(2 to 0) to 500)){
                db.sales().save(PerformanceRule(p.id,"2026-12",mix.first,mix.second,paired=false))
                val rules=repo.rules.first()
                assertEquals(q*1000L,rows.performance(p.id,rules).sumOf {it.quantity})
                assertEquals(1,rules.policy(p.id,"2026-11").inside)
                assertEquals(1,rules.policy("other","2026-12").inside)
                assertEquals(9600000L,positions(p.id,sales,repo.rates.first(),emptyList()).getValue(c.id).due)
            }
            val total=inside.copy(id=newId(),outlet=null,quantity=620000)
            val review=runCatching {repo.buy(total)}.exceptionOrNull() as ReviewPurchase
            assertEquals(3,review.overlap.size)
            repo.buy(total,review.signature)
            assertEquals(620000L,repo.purchases.first().filter {it.counted}.sumOf {it.quantity})
            val unified=repo.purchases.first().single {it.counted}
            assertTrue(unified.unified)
            for(mix in listOf(0 to 0,0 to 1,1 to 0))assertEquals(620000L,activityRows(p.id,emptyList(),listOf(unified),emptySet()).performance(p.id,listOf(PerformanceRule(p.id,"2026-12",mix.first,mix.second,paired=false))).sumOf {it.quantity})
            val extra=b.copy(id=newId(),outlet=null,quantity=10000)
            val rejected=extra.copy(id=newId(),quantity=50000)
            val leave=runCatching {repo.buy(rejected)}.exceptionOrNull() as ReviewPurchase
            repo.buy(rejected,leave.signature,false)
            val change=runCatching {repo.buy(extra)}.exceptionOrNull() as ReviewPurchase
            assertEquals(2,change.restore.size)
            repo.buy(extra,change.signature)
            assertEquals(510000L,repo.purchases.first().filter {it.counted}.sumOf {it.quantity})
            val dupe=extra.copy(id=newId())
            assertTrue(runCatching {repo.buy(dupe)}.exceptionOrNull() is ReviewPurchase)
            assertEquals(7,Exchange(db).export("进货",columns.getValue("进货")).size)
            val vault=Portable(db,dir)
            val modes=listOf(BusinessMode("2027-01",true,false),BusinessMode("2027-03",false,true))
            val later=rows.map {it.copy(month="2027-01")}
            assertEquals(1700000L,(rows+later).performance(p.id,repo.rules.first(),modes).sumOf {it.quantity})
            assertEquals(0,modes.mode("2027-04").resolve(PerformanceRule(p.id,"2027-04",0,1)).inside)
            assertEquals(0,modes.mode("2027-04").resolve(PerformanceRule(p.id,"2027-04",0,0)).inside)
            repo.setBusiness(false,false)
            assertTrue(runCatching {repo.buy(extra.copy(id=newId()))}.isFailure)
            assertTrue(vault.audit().contains("来源重叠 0 组"))
            val bytes=vault.create("testing-161")
            vault.clearBusiness()
            assertTrue(repo.rules.first().isEmpty() && repo.purchases.first().isEmpty())
            vault.restore(bytes.inputStream(),"testing-161",java.io.File(dir,"point"))
            assertFalse(repo.modes.first().mode().purchases)
            assertEquals(6,repo.purchases.first().size)
            assertTrue(repo.purchases.first().single {it.id==extra.id}.unified)
            assertFalse(repo.purchases.first().single {it.id==inside.id}.unified)
            assertEquals(2,repo.rules.first().single().inside)
            assertEquals(1,repo.lines.first().count {it.sale.shop=="第一药店"})
        } finally {db.close();dir.listFiles()?.forEach {it.delete()};dir.delete()}
    }

    @Test fun productBookLifecycle()=runBlocking {
        val db=open()
        val dir=java.io.File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val repo=SalesRepository(db)
            val a=Customer(name="甲")
            val b=Customer(name="乙")
            for(c in listOf(a,b))ContactRepository(db).saveNamed(c,"中心医院","内科","主任",emptyMap(),false)
            assertEquals(3,db.contacts().directory().first().size)
            val p=Product(name="A",glyph=2,unit="小支")
            val other=Product(name="B")
            repo.product(other)
            val regular=ProductRate(product=p.id,start="2026-01-01",end="9999-12-31",cents=10000)
            val prices=replacePeriod(listOf(regular),ProductRate(product=p.id,start="2026-12-01",end="2026-12-31",cents=8000))
            assertEquals(listOf(10000L,8000L,10000L),prices.map {it.cents})
            assertEquals("2027-01-01",prices.last().start)
            repo.saveProfile(p,prices)
            val nov=SaleInput(a.id,p.id,"_","2026-11-25",false,1000,through="2026-11-30",requirePrice=true)
            val dec=SaleInput(a.id,p.id,"_","2026-12-01",false,1000000,through="2026-12-07",requirePrice=true)
            assertTrue(runCatching {repo.recordRange(listOf(nov,dec.copy(through="2027-01-01")),emptySet())}.isFailure)
            assertTrue(repo.lines.first().isEmpty())
            repo.recordRange(listOf(nov,dec),emptySet())
            repo.saveProfile(p,listOf(regular))
            val rows=repo.lines.first().filter {it.counted}.map {it.sale}
            assertEquals(8000000L,rows.single {it.month=="2026-12"}.earned(listOf(regular)))
            val transfer=BookEntry(product=p.id,customer=a.id,recipient=b.id,cents=40000,date="2027-01-05")
            assertTrue(runCatching {repo.post(transfer.copy(recipient=a.id))}.isFailure)
            assertTrue(runCatching {repo.post(transfer.copy(cents=8100000))}.isFailure)
            repo.post(transfer);repo.post(transfer)
            repo.addMethod("银行卡")
            repo.post(BookEntry(product=p.id,customer=b.id,cents=60000,date="2027-01-06",method="银行卡"))
            repo.post(BookEntry(product=other.id,customer=a.id,cents=50000,date="2027-01-07",method="现金"))
            val ex=Exchange(db)
            assertEquals(2,ex.export("余额转账",columns.getValue("余额转账")).size)
            assertEquals(3,ex.export("结算",columns.getValue("结算")).size)
            val vault=Portable(db,dir)
            val bytes=vault.create("testing-16")
            vault.clearBusiness()
            assertTrue(repo.entries.first().isEmpty() && repo.products.first().isEmpty() && db.contacts().customers().first().isEmpty())
            assertEquals(listOf("会议","现金"),repo.methods())
            vault.restore(bytes.inputStream(),"testing-16",java.io.File(dir,"point"))
            assertEquals(2,repo.products.first().single {it.id==p.id}.glyph)
            val result=positions(p.id,repo.lines.first().map {it.sale},repo.rates.first(),repo.entries.first())
            assertEquals(7970000L,result.getValue(a.id).left)
            assertEquals(-20000L,result.getValue(b.id).left)
        } finally {db.close();dir.listFiles()?.forEach {it.delete()};dir.delete()}
    }

    @Test fun spreadsheets() {
        val rows=listOf(listOf("姓名","备注"),listOf("陈,甲","换行\n\"测试\" & <文>"),listOf("王","=1+1"))
        for(excel in listOf(true,false)) {
            val out=java.io.ByteArrayOutputStream()
            Sheet.write(rows,excel,out)
            val read=Sheet.read(out.toByteArray().inputStream())
            assertEquals(rows.take(2),read.take(2))
            assertEquals(if(excel) "=1+1" else "'=1+1",read.last().last())
        }
        assertTrue(runCatching {Sheet.read("姓名,姓名\n甲,乙".byteInputStream())}.isFailure)
    }
    @Test fun invalidInputAndLimits() {
        val invalid=listOf("列一,列二\n\"未闭合,甲","甲,乙\n1,2,3","甲,,乙\n1,2,3","甲\n"+"a".repeat(32768))
        invalid.forEach {assertTrue(runCatching {Sheet.read(it.byteInputStream())}.isFailure)}
        val table=listOf(listOf("姓名"))+List(5000) {listOf("示例$it")}
        for(excel in listOf(false,true)) {
            val out=java.io.ByteArrayOutputStream()
            Sheet.write(table,excel,out)
            assertEquals(table,Sheet.read(out.toByteArray().inputStream()))
            assertTrue(runCatching {Sheet.write(table+listOf(listOf("多余")),excel,out)}.isFailure)
        }
    }

    @Test fun paymentAndExpenseImports()=runBlocking {
        val db=open()
        try {
            val ex=Exchange(db)
            suspend fun load(kind:String,row:List<String>) {
                val header=columns.getValue(kind)
                ex.importRows(kind,listOf(header,row),header.associateWith {it},true)
            }
            load("客户",listOf("林","医院","","","",""))
            val pay=listOf("林","医院","2026-01-02","现金","2000","测试合同","")
            load("付款",pay)
            load("费用",listOf("林","医院","2026-02-01","2026-02","讲课费","600","示例","测试合同",""))
            assertTrue(runCatching {load("付款",pay)}.isFailure)
            val book=FinanceRepository(db).ledger.first()
            assertEquals(Overview(0,0,200000),book.overview())
            assertTrue(book.docs.single {!it.payment}.draft)
            assertEquals(1,ex.export("付款",listOf("金额"),"2026-02","2026-02").size)
            assertEquals("2000",ex.export("付款",listOf("金额"),"2026-01","2026-01").last().first())
        } finally {db.close()}
    }

    @Test fun importRollback()=runBlocking {
        val db=open()
        try {
            val ex=Exchange(db)
            val rows=listOf(listOf("客户名","单位"),listOf("王","中心医院"))
            val map=mapOf("姓名" to "客户名","医院" to "单位")
            ex.importRows("客户",rows,map,false)
            assertTrue(db.contacts().directory().first().isEmpty())
            assertTrue(runCatching {ex.importRows("客户",rows+listOf(listOf("林","")),map,true)}.isFailure)
            assertTrue(db.contacts().customers().first().isEmpty())
            ex.importRows("客户",rows,map,true)
            assertTrue(runCatching {ex.importRows("客户",rows,map,true)}.isFailure)
            assertEquals("王",ex.export("客户",listOf("姓名")).last().first())
            val items=listOf(listOf("产品","单位"),listOf("示例","盒"))
            ex.importRows("产品",items,items.first().associateWith {it},true)
            val sales=listOf(listOf("客户","产品","单位","渠道","日期或月份","数量"),listOf("王","示例","盒","院内渠道","2025-01","15"))
            ex.importRows("销量",sales,sales.first().associateWith {it},true)
            assertEquals(15000L,db.sales().lines().first().single().sale.quantity)
        } finally {db.close()}
    }
    @Test fun inventoryIsolationAndCorrections()=runBlocking {
        val db=open()
        try {
            val repo=SalesRepository(db)
            val p=Product(name="A")
            val other=Product(name="B")
            repo.product(p);repo.product(other)
            val h=DirectoryItem(kind=Kind.HOSPITAL,name="医院")
            val shop=DirectoryItem(kind=Kind.PHARMACY,name="药店",parent=h.id)
            val contacts=ContactRepository(db)
            contacts.saveItem(h);contacts.saveItem(shop)
            val day="2025-01-31"
            val first=mapOf(h.id to 120000L,shop.id to 0L)
            assertTrue(runCatching {repo.takeStock(p.id,day,first)}.isFailure)
            repo.businessSettings(p.id,true,false,true,setOf(h.id))
            assertTrue(runCatching {repo.takeStock(p.id,day,first)}.isFailure)
            assertTrue(repo.inventory.first().counts.isEmpty())
            repo.businessSettings(p.id,terminals=setOf(h.id,shop.id))
            repo.takeStock(p.id,day,first)
            val snapshot=repo.inventory.first()
            contacts.saveItem(h.copy(name="新医院名称"))
            assertEquals("新医院名称",db.contacts().item(h.id)?.name)
            assertEquals(snapshot,repo.inventory.first())
            contacts.saveItem(shop.copy(name="新药店名称"))
            assertEquals("新药店名称",db.contacts().item(shop.id)?.name)
            assertEquals(snapshot,repo.inventory.first())
            assertEquals(h.id,db.contacts().item(shop.id)?.parent)
            assertTrue(runCatching {repo.takeStock(other.id,day,first)}.isFailure)
            assertTrue(runCatching {repo.takeStock(p.id,day,first)}.isFailure)
            assertTrue(runCatching {repo.product(p.copy(spec="改规格"))}.isFailure)
            repo.takeStock(p.id,day,mapOf(h.id to 110000L),first)
            assertEquals(0L,db.stock().quantity(p.id,shop.id,day))
            assertEquals(110000L,db.stock().quantity(p.id,h.id,day))
            repo.businessSettings(p.id,true,false,false,emptySet())
            assertTrue(repo.inventory.first().products.isEmpty())
            assertEquals(2,repo.inventory.first().counts.size)
            Portable(db,java.io.File(ctx.filesDir,newId())).clearBusiness()
            assertEquals(Inventory(),repo.inventory.first())
            assertTrue(repo.lines.first().isEmpty())
        }finally {db.close()}
    }

    @Test fun terminalPermissionAndZeroReceipt()=runBlocking {
        val db=open()
        try {
            val repo=SalesRepository(db)
            val hospital=DirectoryItem(kind=Kind.HOSPITAL,name="医院")
            val h=hospital.id
            ContactRepository(db).saveItem(hospital)
            val a=Product(name="A")
            val b=Product(name="B")
            repo.product(a);repo.product(b)
            val order=Purchase(product=a.id,hospital=h,date="2025-02-02",monthly=false,quantity=1000)
            repo.buy(order)
            repo.businessSettings(a.id,true,true,true,setOf(h),setOf(h))
            assertTrue(runCatching {repo.buy(order.copy(id=newId(),date="2025-02-04"))}.isFailure)
            assertEquals(1,repo.purchases.first().size)
            repo.buy(order.copy(id=newId(),product=b.id))
            repo.takeStock(a.id,"2025-02-28",mapOf(h to 11000L))
            assertEquals(true,repo.inventory.first().counts.single().manual)
            repo.businessSettings(a.id,true,true,true,setOf(h),emptySet())
            val zero=mapOf(h to "2025-02-28")
            repo.takeStock(a.id,"2025-03-31",mapOf(h to 0L),zeroSince=zero)
            assertEquals(zero[h],repo.inventory.first().counts.first().zeroSince)
            repo.buy(order.copy(id=newId(),date="2025-03-05"))
            assertNull(repo.inventory.first().counts.first().zeroSince)
            assertTrue(runCatching {repo.takeStock(a.id,"2025-03-31",mapOf(h to 1000L),mapOf(h to 0L),zero)}.isFailure)
            assertEquals(0L,repo.inventory.first().counts.first().quantity)
        }finally {db.close()}
    }

    @Test fun immediateBusinessChangesAreIsolated()=runBlocking {
        val db=open()
        try {
            val repo=SalesRepository(db)
            val p=Product(name="即时保存")
            repo.product(p)
            val h=DirectoryItem(kind=Kind.HOSPITAL,name="医院")
            val shop=DirectoryItem(kind=Kind.PHARMACY,name="药店",parent=h.id)
            val contacts=ContactRepository(db)
            contacts.saveItem(h)
            contacts.saveItem(shop)
            repo.businessSettings(p.id,true,true,true,setOf(h.id,shop.id),setOf(shop.id))
            repo.businessSettings(p.id,channels=false)
            repo.businessSettings(p.id,purchases=false)
            repo.businessSettings(p.id,enabled=false)
            repo.businessSettings(p.id,enabled=true)
            assertEquals(setOf(h.id,shop.id),repo.inventory.first().terminals(p.id))
            assertEquals(setOf(shop.id),repo.inventory.first().excluded[p.id])
            repo.businessSettings(p.id,terminals=setOf(shop.id))
            assertTrue(runCatching {repo.businessSettings(p.id,purchases=true,terminals=setOf("invalid"))}.isFailure)
            assertEquals(setOf(shop.id),repo.inventory.first().terminals(p.id))
            assertEquals(false,repo.settingsFor(p.id).mode().purchases)
            assertEquals(false,repo.settingsFor(p.id).mode().channels)
            repo.businessSettings(p.id,excluded=emptySet())
            assertTrue(repo.inventory.first().excluded[p.id].isNullOrEmpty())
            assertEquals(setOf(shop.id),repo.inventory.first().terminals(p.id))
        }finally {db.close()}
    }

    @Test fun intervalReviewsAndRollback()=runBlocking {
        val db=open()
        try {
            val repo=SalesRepository(db)
            val p=Product(name="A")
            repo.product(p)
            val c=Customer(name="甲")
            ContactRepository(db).saveNamed(c,"中心医院","内科","主任",emptyMap(),false)
            val h=requireNotNull(db.contacts().customer(c.id)?.hospital)
            val first=SaleInput(c.id,p.id,"_","2025-02-01",false,70000,through="2025-02-07")
            val next=first.copy(batch=newId(),date="2025-02-05",through="2025-02-10",quantity=60000)
            repo.recordRange(listOf(first),emptySet())
            val batch=listOf(first.copy(batch=newId(),date="2025-01-31",through=null),next)
            val review=runCatching {repo.recordRange(batch,emptySet())}.exceptionOrNull() as ReviewSale
            assertEquals(1,review.crossing.size)
            assertEquals(1,repo.lines.first().size)
            repo.recordRange(batch,setOf(review.signature))
            assertEquals(130000L,repo.lines.first().filter {it.counted && it.sale.month=="2025-02"}.sumOf {it.sale.quantity})
            val order=Purchase(product=p.id,hospital=h,date=first.date,through=first.through,quantity=70000,monthly=false)
            repo.buy(order)
            val second=order.copy(id=newId(),date="2025-02-07",through="2025-02-10",quantity=50000)
            val prompt=runCatching {repo.buy(second)}.exceptionOrNull() as ReviewPurchase
            assertEquals(order.id,prompt.crossing.single().id)
            assertEquals(1,repo.purchases.first().size)
            repo.buy(second,prompt.signature)
            repo.buy(second,prompt.signature)
            repo.buy(order.copy(id=newId(),date="2025-02-11",through=null))
            assertEquals(190000L,repo.purchases.first().filter {it.counted}.sumOf {it.quantity})
        }finally {db.close()}
    }

    @Test fun largeStocktakeIsAtomic()=runBlocking {
        val db=open()
        try {
            val repo=SalesRepository(db)
            val p=Product(name="A")
            repo.product(p)
            val ids=(1..501).map {n->
                val h=DirectoryItem(kind=Kind.HOSPITAL,name="医院"+n)
                db.contacts().save(h)
                h.id
            }
            repo.businessSettings(p.id,true,true,true,ids.toSet())
            val values=ids.associateWith {1000L}
            val day="2025-01-31"
            assertTrue(runCatching {repo.takeStock(p.id,day,values+(ids.last() to -1L))}.isFailure)
            assertTrue(repo.inventory.first().counts.isEmpty())
            repo.takeStock(p.id,day,values)
            assertEquals(501,repo.inventory.first().counts.size)
        }finally {db.close()}
    }

    @Test fun inventoryComparison(){
        val a=StockCount("p","h","2025-01-31",100000)
        val b=a.copy(day="2025-02-28",quantity=89000)
        val sale=ActivityRow("h","2025-02",null,30000,"2025-02-01",b.day,sale=Sale(batch="b",bucket="k",customer="c",product="p",channel="_",month="2025-02",day=null,hospital="h",department=null,hospitalName="H",departmentName="",quantity=30000,unit="盒",description="",note=""),pharmacy=false)
        val order=sale.copy(sale=null,order=Purchase(product="p",hospital="h",date="2025-02-01",monthly=true,quantity=20000),quantity=20000)
        val store=sale.copy(sale=sale.sale!!.copy(pharmacyId="store"),pharmacy=true)
        assertEquals("store",store.stockTerminal())
        assertNull(listOf(order).reconcile(a,b))
        assertNull(listOf(order,sale.copy(start=a.day)).reconcile(a,b))
        assertEquals(StockCheck(20000,30000,90000,-1000),listOf(order,store,sale).reconcile(a,b))
        assertNull(listOf(sale).supplyDays(b))
        val quarterly=listOf(sale,sale.copy(month="2025-01",start="2025-01-01",end="2025-01-31"),
            sale.copy(month="2024-12",start="2024-12-01",end="2024-12-31"))
        assertNull(quarterly.map {it.copy(end=it.start)}.supplyDays(b))
        assertNull(listOf(order,sale).reconcile(a,b.copy(day="2025-03-31")))
        assertNull(listOf(order,sale.copy(start="2025-02-02")).reconcile(a,b))
        assertNull(listOf(order,sale).reconcile(a,b.copy(manual=true)))
        assertNull(listOf(sale).reconcile(a,b))
        assertEquals(StockCheck(0,30000,70000,19000),listOf(sale).reconcile(a,b.copy(zeroSince=a.day)))
        assertNull(listOf(sale).reconcile(a,b.copy(zeroSince="2025-01-30")))
        assertEquals(90000L,listOf(order,sale).reconcile(a,b.copy(zeroSince=a.day))?.expected)
        assertEquals(89L,quarterly.supplyDays(b))
        assertNull(quarterly.supplyDays(b.copy(product="other")))
    }

    @Test fun backupAndRestore()=runBlocking {
        val a=open()
        val b=open()
        val dir=java.io.File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val contacts=ContactRepository(a)
            val h=DirectoryItem(kind=Kind.HOSPITAL,name="测试医院")
            contacts.saveItem(h)
            val c=Customer(name="示例甲",hospital=h.id)
            contacts.save(c,emptyMap(),false)
            val proof=java.io.File(dir,"proof-"+newId())
            val digest=proof.outputStream().use {copyProof("example".byteInputStream(),it)}
            val p=Voucher(payment=true,customer=c.id,cents=200000,date="2025-01-01",category="现金",basis="合同",
                receipt=proof.name,bytes=proof.length(),digest=digest)
            FinanceRepository(a).save(p)
            val fee=Voucher(payment=false,customer=c.id,cents=60000,date="2025-02-01",category="讲课费",basis="合同",description="示例")
            FinanceRepository(a).save(fee)
            FinanceRepository(a).allocate(Allocation(payment=p.id,expense=fee.id,cents=60000,date="2025-02-02"))
            val product=Product(name="产品甲")
            val sales=SalesRepository(a)
            sales.product(product)
            sales.target(java.time.YearMonth.of(2025,1),"盒",40000)
            sales.price(ProductRate(product=product.id,start="2025-01-01",end="2025-12-31",cents=8000))
            sales.record(SaleInput(c.id,product.id,"default-4","2025-01-11",false,30000))
            val total=SaleInput(c.id,product.id,"default-4","2025-01",true,35000)
            val review=runCatching {sales.record(total)}.exceptionOrNull() as ReviewSale
            sales.record(total,review.signature,true)
            DashboardRepository(a).save(Board(look=Appearance(font=115),tiles=listOf(defaultTile("SALES"))))
            sales.businessSettings(product.id,true,true,true,setOf(h.id))
            sales.takeStock(product.id,"2025-01-31",mapOf(h.id to 125000L))
            sales.takeStock(product.id,"2025-02-28",mapOf(h.id to 120000L),zeroSince=mapOf(h.id to "2025-01-31"))
            sales.businessSettings(product.id,true,true,true,setOf(h.id),setOf(h.id))
            val bytes=Portable(a,dir).create("test-pass")
            val target=Portable(b,dir)
            b.settingsDao().save(AppSettingsEntity(spaceName="原账本"))
            val point=java.io.File(dir,"point")
            assertTrue(runCatching {target.restore(bytes.inputStream(),"wrong-pass",point)}.isFailure)
            assertTrue(runCatching {target.preview(bytes.copyOf(bytes.size-1).inputStream(),"test-pass")}.isFailure)
            assertEquals("原账本",b.settingsDao().observe().first()?.spaceName)
            assertTrue(target.preview(bytes.inputStream(),"test-pass").contains("客户 1"))
            val unavailable=java.io.File(dir,"missing-directory")
            assertTrue(runCatching {Portable(b,unavailable).restore(bytes.inputStream(),"test-pass",java.io.File(dir,"failure-point"))}.isFailure)
            assertEquals("原账本",b.settingsDao().observe().first()?.spaceName)
            assertTrue(b.contacts().customers().first().isEmpty())
            target.restore(bytes.inputStream(),"test-pass",point)
            assertEquals("示例甲",b.contacts().customers().first().single().name)
            assertEquals(Overview(60000,60000,200000),FinanceRepository(b).ledger.first().overview())
            val restored=SalesRepository(b)
            assertEquals(sales.inventory.first(),restored.inventory.first())
            val line=restored.lines.first().single {it.counted}
            assertEquals(35000L,line.sale.quantity)
            restored.switchSource(line.sale.bucket,false)
            assertEquals(30000L,restored.lines.first().single {it.counted}.sale.quantity)
            assertEquals(40000L,b.sales().goals().first().single().quantity)
            assertEquals(8000L,b.sales().rates().first().single().cents)
            assertEquals(115,DashboardRepository(b).board.first().look.font)
            assertNotEquals(proof.name,b.finance().documents().single {it.payment}.receipt)
            target.audit()
            point.inputStream().use {target.restore(it,"test-pass",java.io.File(dir,"next"))}
            assertEquals("原账本",b.settingsDao().observe().first()?.spaceName)
            assertTrue(b.contacts().customers().first().isEmpty())
        } finally {a.close();b.close();dir.listFiles()?.forEach {it.delete()};dir.delete()}
    }
    @Test fun removeLegacyLockWithoutRemovingBackup() {
        val lock=Protection(ctx)
        lock.prefs.edit().putString("hash","legacy").putString("tree","test").apply()
        lock.retireLegacyOptions()
        assertFalse(lock.prefs.contains("hash"))
        assertTrue(lock.auto)
        lock.prefs.edit().remove("tree").apply()
    }
}
