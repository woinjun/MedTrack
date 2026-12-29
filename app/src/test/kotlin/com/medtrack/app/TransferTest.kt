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
