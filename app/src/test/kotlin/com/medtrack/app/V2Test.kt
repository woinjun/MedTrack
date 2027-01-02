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
import java.time.YearMonth
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29,35],application=Application::class)
class V2Test {
    @Test fun reportsMatchCountedLedger()=runBlocking {
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val db=Room.inMemoryDatabaseBuilder(ctx,MedTrackDatabase::class.java).build()
        try {
            val dao=db.sales()
            val repo=SalesRepository(db)
            val hospital=DirectoryItem(kind=Kind.HOSPITAL,name="示例医院")
            val contacts=ContactRepository(db)
            contacts.saveItem(hospital)
            for(c in listOf("甲","乙"))contacts.save(Customer(id=c,name=c,hospital=hospital.id),emptyMap(),false)
            val month="2024-02"
            val day=month+"-29"
            for(p in listOf("A","B")){
                repo.product(Product(id=p,name=p))
                val row=Sale(batch=newId(),bucket=p,customer="甲",product=p,channel="_",month=month,day=null,
                    hospital=hospital.id,department=null,hospitalName=hospital.name,departmentName="",quantity=12000,unit="盒",description="",note="",lockedPrice=10)
                dao.add(row)
                dao.add(row.copy(id=newId(),day=day,quantity=8000))
                dao.add(row.copy(id=newId(),voided=true))
                dao.add(row.copy(id=newId(),bucket=p+"s",channel="default-5",quantity=4000))
                dao.decide(SourceChoice(bucket=p+"s",monthly=true))
                dao.decide(SourceChoice(bucket=p,monthly=false))
                dao.decide(SourceChoice(bucket=p,monthly=true))
                val pay=BookEntry(product=p,customer="甲",cents=20,date=day,method="现金")
                repo.post(pay);repo.post(pay)
                repo.post(pay.copy(id=newId(),recipient="乙",cents=120))
                assertTrue(runCatching {repo.post(pay.copy(id=newId(),recipient="乙",cents=21))}.isFailure)
                assertTrue(dao.duplicatePayment("甲",p,day,20))
                dao.save(Purchase(product=p,hospital=hospital.id,date=day,monthly=false,quantity=6000))
                dao.save(Purchase(product=p,hospital=hospital.id,date=day,monthly=false,quantity=1000,counted=false))
            }
            assertEquals(RecordCounts(4,2,4,2),dao.recordCounts().first())
            val exchange=Exchange(db)
            for((kind,count) in mapOf("销量" to 8,"进货" to 4,"结算" to 2,"余额转账" to 2)){
                assertEquals(count+1,exchange.export(kind,columns.getValue(kind),month,month).size)
                assertEquals(1,exchange.export(kind,columns.getValue(kind),"2024-03","2024-03").size)
            }
            assertEquals(ProductVolume("A",12000,4000),repo.catalog(month).first()["A"])
            assertEquals(listOf("现金"),dao.paymentMethods())
            val records=repo.records("A").first()
            val all=repo.lines.first().filter {it.counted}.map {it.sale}
            assertEquals(all.filter {it.product=="A"}.toSet(),records.sales.toSet())
            assertEquals(2,records.bills.size)
            assertEquals(2,records.orders.size)
            for(c in listOf("甲","乙")){
                assertEquals(ledger(c,"A",all,emptyList(),repo.entries.first()),repo.statementEvents(c,"A"))
            }
            dao.decide(SourceChoice(bucket="A",monthly=false))
            assertEquals(ProductVolume("A",8000,4000),repo.catalog(month).first()["A"])
            assertEquals(12000L,repo.records("A").first().sales.sumOf {it.quantity})
            repo.savePlan("A",month,3000,mapOf("h" to 2000),setOf("h"),null)
            repo.savePlan("A",month,3000,mapOf("h" to 1000),null,null)
            assertEquals(1000L,repo.loadPlan("A").target(month,"h"))
            repo.savePlan("A",month,0,emptyMap(),emptySet(),null)
            assertEquals(emptySet<String>(),repo.loadPlan("A").scope(month))
            assertNull(dao.goalValue(month,"product:A"))
        }finally{db.close()}
    }

    @Test fun modesEditsAndRestore()=runBlocking {
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val db=Room.inMemoryDatabaseBuilder(ctx,MedTrackDatabase::class.java).build()
        val dir=File(ctx.filesDir,newId()).apply {mkdirs()}
        try {
            val contacts=ContactRepository(db)
            val repo=SalesRepository(db)
            val a=Product(name="甲")
            val b=Product(name="乙")
            val month=YearMonth.now()
            val date=month.atDay(1).toString()
            for(p in listOf(a,b))repo.saveProfile(p,listOf(ProductRate(product=p.id,start="2020-01-01",end="9999-12-31",cents=8000)))
            repo.setBusiness(a.id,false,false)
            assertFalse(repo.settingsFor(a.id).mode().channels)
            assertTrue(repo.settingsFor(a.id).mode(month.minusMonths(1).toString()).purchases)
            assertTrue(repo.settingsFor(b.id).mode().purchases)
            val h1=DirectoryItem(kind=Kind.HOSPITAL,name="一院")
            val h2=h1.copy(id=newId(),name="二院")
            val store=DirectoryItem(kind=Kind.PHARMACY,name="药店",parent=h1.id,additionalHospitals=h2.id)
            listOf(h1,h2,store).forEach {contacts.saveItem(it)}
            val x=Customer(name="甲医生",hospital=h1.id)
            val y=Customer(name="乙医生",hospital=h2.id)
            for(c in listOf(x,y))contacts.save(c,emptyMap(),false)
            val sale=SaleInput(x.id,b.id,"_",date,false,10000,outlet=store.name,pharmacyId=store.id)
            repo.recordRange(listOf(sale),emptySet())
            val first=repo.lines.first().single().sale
            repo.saveProfile(b,listOf(ProductRate(product=b.id,start="2020-01-01",end="9999-12-31",cents=6000)))
            repo.changeSale(first,sale.copy(customer=y.id,batch=newId(),quantity=12000))
            val moved=repo.lines.first().single().sale
            assertEquals(h2.id,moved.hospital)
            assertEquals(96000L,moved.earned(emptyList()))
            assertTrue(runCatching {repo.changeSale(first,null)}.isFailure)
            assertTrue(runCatching {repo.changeSale(moved,sale.copy(customer="missing",batch=newId()))}.isFailure)
            assertEquals(moved,repo.lines.first().single().sale)
            val payment=BookEntry(product=b.id,customer=y.id,date=date,cents=5000,method="现金")
            repo.post(payment)
            repo.changeEntry(payment,payment.copy(cents=1000))
            val transfer=payment.copy(id=newId(),recipient=x.id,cents=95000)
            repo.post(transfer)
            assertTrue(runCatching {repo.changeEntry(transfer,transfer.copy(cents=96000))}.isFailure)
            repo.changeEntry(transfer,transfer.copy(cents=90000))
            val order=Purchase(product=b.id,hospital=store.id,date=date,monthly=false,quantity=10000)
            assertTrue(runCatching {repo.buy(order.copy(product=a.id))}.isFailure)
            repo.buy(order)
            repo.changeOrder(repo.purchases.first().single(),order.copy(quantity=12000))
            assertEquals(12000L,repo.purchases.first().single().quantity)
            val flag=FeeSwitch(b.id,payout=false,company=true)
            repo.businessSettings(b.id,fees=flag)
            val rule=FundingRule(b.id,month.toString(),true,0,1,8000,2500)
            repo.configure(rule)
            val credit=CompanyCredit(newId(),b.id,date,3250,"首笔")
            repo.receive(credit)
            assertTrue(runCatching {repo.receive(credit)}.isFailure)
            assertTrue(runCatching {repo.configure(rule.copy(manual=false))}.isFailure)
            val vault=Portable(db,dir)
            vault.audit()
            val backup=vault.create("v2-checkpoint")
            vault.clearBusiness()
            assertTrue(repo.changes(b.id).first().isEmpty())
            vault.restore(backup.inputStream(),"v2-checkpoint",File(dir,"point"))
            val account=repo.accounts.first()
            assertEquals(flag,account.flags(b.id))
            assertEquals(listOf(rule),account.rules)
            assertEquals(listOf(credit),account.credits)
            assertEquals(4750L,account.book(b.id,emptyList(),repo.entries.first()).balance)
            repo.reverse(credit)
            assertTrue(repo.accounts.first().credits.isEmpty())
            assertEquals(4,repo.changes(b.id).first().size)
            assertEquals(store.hospitalIds,db.contacts().item(store.id)?.hospitalIds)
            assertFalse(repo.settingsFor(a.id).mode().purchases)
            repo.changeOrder(repo.purchases.first().single(),null)
            repo.entries.first().forEach {repo.changeEntry(it,null)}
            repo.changeSale(moved,null)
            assertTrue(repo.lines.first().isEmpty())
            assertTrue(repo.entries.first().isEmpty())
            assertTrue(repo.purchases.first().isEmpty())
            assertEquals(8,repo.changes(b.id).first().size)
        } finally {
            db.close()
            dir.listFiles()?.forEach {it.delete()}
            dir.delete()
        }
        Unit
    }
}
