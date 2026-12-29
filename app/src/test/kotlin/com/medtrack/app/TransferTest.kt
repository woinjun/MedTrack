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
            val bytes=Portable(a,dir).create("test-pass")
            val target=Portable(b,dir)
            b.settingsDao().save(AppSettingsEntity(spaceName="原账本"))
            val point=java.io.File(dir,"point")
            assertTrue(runCatching {target.restore(bytes.inputStream(),"wrong-pass",point)}.isFailure)
            assertTrue(runCatching {target.preview(bytes.copyOf(bytes.size-1).inputStream(),"test-pass")}.isFailure)
            assertEquals("原账本",b.settingsDao().observe().first()?.spaceName)
            assertTrue(target.preview(bytes.inputStream(),"test-pass").contains("客户 1"))
            target.restore(bytes.inputStream(),"test-pass",point)
            assertEquals("示例甲",b.contacts().customers().first().single().name)
            assertEquals(200000L,FinanceRepository(b).ledger.first().overview().advance)
            assertNotEquals(proof.name,b.finance().documents().single().receipt)
            target.audit()
            point.inputStream().use {target.restore(it,"test-pass",java.io.File(dir,"next"))}
            assertEquals("原账本",b.settingsDao().observe().first()?.spaceName)
            assertTrue(b.contacts().customers().first().isEmpty())
        } finally {a.close();b.close();dir.listFiles()?.forEach {it.delete()};dir.delete()}
    }
    @Test fun appPassword() {
        val lock=Protection(ctx)
        lock.change("","test-code",false,60)
        assertTrue(lock.verify("test-code"))
        assertFalse(lock.verify("other-code"))
        assertTrue(runCatching {lock.change("wrong","",false,0,true)}.isFailure)
        lock.change("test-code","",false,0,true)
        assertFalse(lock.enabled)
    }
}
