package com.medtrack.app

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.medtrack.database.*
import com.medtrack.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29,35],application=Application::class)
class FinanceTest {
    private val c=Customer(name="示例",hospital="h")
    private val second=c.copy(id=newId(),name="示例乙")
    private fun payment(n:Long)=Voucher(payment=true,customer=c.id,cents=n,date="2025-01-20",category="现金",basis="合同")
    private fun expense(n:Long)=Voucher(payment=false,customer=c.id,cents=n,date="2025-02-01",category="讲课费",basis="合同",description="活动")
    private fun runLedger(block:suspend FinanceRepository.(ContactRepository)->Unit)=runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try {
            val people=ContactRepository(db)
            people.saveItem(DirectoryItem(id="h",kind=Kind.HOSPITAL,name="示例医院"))
            listOf(c,second).forEach { people.save(it,emptyMap(),false) }
            FinanceRepository(db).block(people)
        } finally {db.close()}
    }

    @Test fun hospitalBalancesUseRecordedHospitalAndIgnoreDrafts(){
        val before=expense(12000).copy(hospital="old")
        val after=expense(7000).copy(hospital="new")
        val other=expense(3000).copy(hospital="old",customer=second.id)
        val payment=payment(20000).copy(hospital="new")
        val book=Ledger(listOf(before,after,other,payment,expense(1000).copy(hospital="old",draft=true),
            expense(3000).copy(hospital="old",cancelled=1L)),
            listOf(Allocation(payment=payment.id,expense=before.id,date="2025-02-02",cents=9000)))
        val hospitals=book.byHospital()
        assertEquals(listOf("new","old"),hospitals.map {it.key})
        assertEquals(listOf(7000L,6000L),hospitals.map {it.value.pending})
        assertEquals(listOf(3000L,3000L),book.byHospitalDoctors("old").map {it.value.pending})
        assertEquals(book.overview().pending,hospitals.sumOf {it.value.pending})
        assertEquals(11000L,book.overview().advance)
    }

    @Test fun partialRateAndOverflow()=runLedger {
        assertEquals(">99.99%",Overview(1000000,999999,999999).rate)
        assertEquals("<0.01%",Overview(1000000,1,1).rate)
        save(payment(Long.MAX_VALUE))
        assertTrue(runCatching {save(payment(1))}.isFailure)
        assertEquals(Long.MAX_VALUE,ledger.first().overview().advance)
    }

    @Test fun multipleExpensesAndReversal()=runLedger {
        val p=payment(200000)
        val first=expense(60000)
        val second=expense(150000)
        listOf(p,first,second).forEach {save(it)}
        val a=Allocation(payment=p.id,expense=first.id,cents=60000,date="2025-02-05")
        val b=a.copy(id=newId(),expense=second.id,cents=140000)
        allocate(a);allocate(b)
        assertEquals(Overview(210000,200000,200000),ledger.first().overview())
        reverse(a.id,"错单")
        assertEquals(60000L,ledger.first().overview().advance)
        allocate(a.copy(id=newId(),expense=second.id,cents=10000))
        assertEquals(Overview(210000,150000,200000),ledger.first().overview())
        assertTrue(runCatching {allocate(a.copy(id=newId(),cents=50001))}.isFailure)
        assertEquals(50000L,ledger.first().overview().advance)
    }

    @Test fun receiptIntegrityAndExport() {
        val file=java.io.File.createTempFile("test-proof",".bin")
        try {
            val digest=file.outputStream().use {copyProof("example".byteInputStream(),it)}
            val p=payment(200000).copy(bytes=file.length(),digest=digest)
            p.verifyProof(file)
            file.writeText("changed")
            assertTrue(runCatching {p.verifyProof(file)}.isFailure)
            assertTrue(runCatching {copyProof("".byteInputStream(),null)}.isFailure)
            val e=expense(60000)
            val a=Allocation(payment=p.id,expense=e.id,cents=e.cents,date="2025-02-05")
            val book=Ledger(listOf(p,e),listOf(a))
            val csv=book.csv(book.docs,mapOf(c.id to "=示例,甲"),emptyMap())
            assertTrue(csv.contains("'=示例,甲"))
            assertEquals(1,csv.lines().count {it.contains("抵扣（非付款）")})
            assertTrue(csv.contains("1400"))
            assertTrue(csv.contains(a.id))
        } finally {file.delete()}
    }

    @Test fun advanceAndCorrection()=runLedger { people->
        val p=payment(200000)
        save(p);save(p)
        assertEquals("—",ledger.first().overview().rate)
        assertEquals(200000L,ledger.first().overview().advance)
        val e=expense(60000).copy(draft=true)
        save(e)
        val a=Allocation(payment=p.id,expense=e.id,cents=60000,date="2025-02-05")
        assertTrue(runCatching {allocate(a)}.isFailure)
        val draft=ledger.first().byId.getValue(e.id)
        save(draft.copy(draft=false),editing=true)
        assertTrue(runCatching {save(draft,editing=true)}.isFailure)
        allocate(a);allocate(a)
        val b=ledger.first()
        assertEquals(Overview(60000,60000,200000),b.overview())
        assertEquals(140000L,b.overview().advance)
        assertEquals("100%",b.overview().rate)
        assertEquals(1,b.links.size)
        assertTrue(runCatching {change(b.byId.getValue(p.id),"误录")}.isFailure)
        reverse(a.id,"选错单据")
        assertEquals(200000L,ledger.first().overview().advance)
        assertEquals(60000L,ledger.first().overview().pending)
        change(b.byId.getValue(e.id),"修订",true)
        change(b.byId.getValue(p.id),"重复付款记录")
        assertEquals(Overview(0,0,0),ledger.first().overview())
        people.archive(c)
        assertTrue(runCatching {people.delete(c)}.isFailure)
    }
    @Test fun partialAndOverpayment()=runLedger {
        val e=expense(100000)
        save(e)
        val p=payment(50000).copy(date="2025-02-10",month="2025-02")
        save(p,e.id,50000)
        assertEquals("部分结算",ledger.first().status(e))
        val x=p.copy(id=newId(),cents=80000)
        assertTrue(runCatching {save(x,e.id,80000)}.isFailure)
        assertEquals(50000L,ledger.first().overview().cash)
        save(x,e.id,50000)
        val b=ledger.first()
        assertEquals(Overview(100000,100000,130000),b.overview())
        assertEquals(30000L,b.overview().advance)
        assertEquals("已全部结算",b.status(e))
        assertEquals("¥0.01",money(1))
    }
    @Test fun concurrentUseCannotOverdrawOrCrossCustomers()=runLedger {
        val p=payment(80000)
        val e=expense(60000)
        val f=expense(60000)
        val wrong=expense(5000).copy(customer=second.id)
        listOf(p,e,f,wrong).forEach {save(it)}
        fun link(v:Voucher)=Allocation(payment=p.id,expense=v.id,cents=v.cents,date="2025-02-10")
        assertTrue(runCatching {allocate(link(wrong))}.isFailure)
        val successes=coroutineScope {
            listOf(e,f).map {v->async(Dispatchers.IO) {runCatching {allocate(link(v))}.isSuccess}}.awaitAll()
        }
        assertEquals(1,successes.count {it})
        assertEquals(20000L,ledger.first().overview().advance)
        assertEquals(60000L,ledger.first().overview().settled)
    }
}
