package com.medtrack.app

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.medtrack.database.*
import com.medtrack.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29,35],application=Application::class)
class TerminalTest {
    @Test fun pharmacySalesStayWithTheDoctorAndPurchasesStaySeparate()=runBlocking {
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val db=Room.inMemoryDatabaseBuilder(ctx,MedTrackDatabase::class.java).build()
        val dir=java.io.File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val contacts=ContactRepository(db)
            val repo=SalesRepository(db)
            val doctor=Customer(name="王医生")
            contacts.saveNamed(doctor,"明湖医院","内科","",emptyMap(),false)
            val customer=requireNotNull(db.contacts().customer(doctor.id))
            val h=requireNotNull(customer.hospital)
            val store=DirectoryItem(kind=Kind.PHARMACY,name="康宁药店",parent=h)
            contacts.saveItem(store)
            assertTrue(runCatching {contacts.saveItem(store.copy(id=newId()))}.isFailure)
            val p=Product(name="产品 A")
            repo.saveProfile(p,listOf(ProductRate(product=p.id,start="2026-01-01",end="9999-12-31",cents=8000)))
            val s=SaleInput(doctor.id,p.id,"_","2026-12",true,10000,requirePrice=true,outlet=store.name,pharmacyId=store.id)
            val other=DirectoryItem(kind=Kind.HOSPITAL,name="其他医院")
            contacts.saveItem(other)
            val unrelated=store.copy(id=newId(),name="其他药店",parent=other.id)
            contacts.saveItem(unrelated)
            assertTrue(runCatching {repo.record(s.copy(pharmacyId=unrelated.id,outlet=unrelated.name))}.isFailure)
            repo.recordRange(listOf(s,s.copy(batch=newId(),quantity=3000,outlet="",pharmacyId=null)),emptySet())
            val o=Purchase(product=p.id,hospital=h,date="2026-12-01",monthly=true,quantity=20000)
            val drug=o.copy(id=newId(),hospital=store.id,quantity=50000)
            repo.buy(o);repo.buy(drug)
            val review=runCatching {repo.buy(drug.copy(id=newId()))}.exceptionOrNull() as ReviewPurchase
            assertEquals(listOf(drug.id),review.overlap.map {it.id})
            assertTrue(runCatching {repo.buy(o.copy(id=newId(),hospital=requireNotNull(customer.department)))}.isFailure)
            val sales=repo.lines.first().filter {it.counted}.map {it.sale}
            assertTrue(sales.all {it.hospital==h && it.customer==doctor.id})
            assertEquals(104000L,positions(p.id,sales,repo.rates.first(),emptyList()).getValue(doctor.id).due)
            val rows=activityRows(p.id,sales,repo.purchases.first(),setOf(store.id))
            val grouped=rows.performance(p.id,listOf(PerformanceRule(p.id,"2026-12",0,1))).groupBy {it.hospital}
            assertEquals(33000L,grouped.getValue(h).sumOf {it.quantity})
            assertFalse(store.id in grouped)
            val both=rows+rows.first {it.sale!=null}.copy(shop=null,pharmacy=false,quantity=7000)
            for((choice,expected) in mapOf((1 to 1) to 20000L,(0 to 1) to 33000L,(1 to 0) to 57000L,(0 to 0) to 70000L)){
                repo.saveRule(PerformanceRule(p.id,"2026-12",choice.first,choice.second))
                assertEquals(expected,both.performance(p.id,repo.rules.first()).sumOf {it.quantity})
            }
            assertTrue(runCatching {repo.saveRule(PerformanceRule(p.id,"2026-12",1,2))}.isFailure)
            val hospitalOnly=BusinessMode("2026-12",false,true)
            assertEquals(20000L,both.performance(p.id,repo.rules.first(),listOf(hospitalOnly)).sumOf {it.quantity})
            repo.setBusiness(false,true)
            assertTrue(runCatching {repo.buy(drug.copy(id=newId(),date="2027-01-01"))}.isFailure)
            repo.setBusiness(true,true)
            val table=Exchange(db).export("进货",columns.getValue("进货"))
            assertTrue(table.any {it.contains("药店") && it.contains(store.name)})
            val renamed=store.copy(name="康宁一店")
            contacts.saveItem(renamed)
            assertTrue(runCatching {repo.record(s.copy(batch=newId(),outlet=renamed.name))}.exceptionOrNull() is ReviewSale)
            contacts.saveItem(renamed.copy(active=false))
            assertTrue(runCatching {repo.buy(drug.copy(id=newId(),date="2027-01-01"))}.isFailure)
            val range=o.copy(id=newId(),date="2026-11-02",monthly=false,through="2026-11-07")
            val invalid=range.copy(id=newId(),date="2026-10-30",through="2026-11-02")
            assertTrue(runCatching {repo.buyRange(listOf(range,invalid),emptyMap())}.isFailure)
            assertEquals(2,repo.purchases.first().size)
            repo.buyRange(listOf(range),emptyMap())
            assertEquals("2026-11-07",activityRows(p.id,emptyList(),repo.purchases.first(),emptySet()).single {it.month=="2026-11"}.end)
            repo.savePlan(p.id,"2026-12",200000,mapOf(h to 120000),setOf(h,UNKNOWN_SHOP),PerformanceRule(p.id,"2026-12",0,1))
            repo.savePlan(p.id,"2027-02",0,emptyMap(),emptySet(),null)
            val vault=Portable(db,dir)
            val bytes=vault.create("testing-188")
            vault.clearBusiness()
            vault.restore(bytes.inputStream(),"testing-188",java.io.File(dir,"point"))
            assertEquals(store.id,repo.lines.first().single {it.sale.quantity==10000L}.sale.pharmacyId)
            val plan=PlanIndex(p.id,repo.plans.first(),repo.goals.first())
            assertEquals(200000L,plan.totals["2026-12"])
            assertEquals(120000L,plan.target("2026-12",h))
            assertNull(plan.scope("2026-11"))
            assertEquals(setOf(h,UNKNOWN_SHOP),plan.scope("2027-01"))
            assertTrue(plan.scope("2027-03")!!.isEmpty())
            assertEquals(renamed.name,db.contacts().item(store.id)?.name)
            assertEquals(3,repo.purchases.first().size)
            assertEquals(h,db.contacts().item(store.id)?.parent)
            assertEquals("2026-11-07",repo.purchases.first().single {it.id==range.id}.through)
        }finally {db.close();dir.listFiles()?.forEach {it.delete()};dir.delete()}
    }
}
