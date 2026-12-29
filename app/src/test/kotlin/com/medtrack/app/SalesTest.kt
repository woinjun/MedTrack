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
class SalesTest {
    @Test fun rejectStaleSourceReview()=runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try {
            val contacts=ContactRepository(db)
            val h=DirectoryItem(kind=Kind.HOSPITAL,name="医院")
            val c=Customer(name="示例",hospital=h.id)
            contacts.saveItem(h);contacts.save(c,emptyMap(),false)
            val sales=SalesRepository(db)
            val p=Product(name="产品")
            sales.product(p)
            val day=SaleInput(c.id,p.id,"default-4","2024-12-01",false,1000)
            val month=SaleInput(c.id,p.id,"default-4","2024-12",true,3000)
            sales.record(day)
            val previous=runCatching {sales.record(month)}.exceptionOrNull() as ReviewSale
            sales.record(day.copy(date="2024-12-02",batch=newId()))
            val current=runCatching {sales.record(month,previous.signature,true)}.exceptionOrNull() as ReviewSale
            assertNotEquals(previous.signature,current.signature)
            assertEquals(2,sales.lines.first().count {it.counted})
            sales.record(month,current.signature,true)
            sales.record(day.copy(channel="default-5",batch=newId()))
            assertEquals("4 盒",sales.lines.first().filter {it.counted}.map {it.sale}.totals())
        } finally {db.close()}
    }
    @Test fun salesLifecycle() = runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try {
            val contacts=ContactRepository(db)
            val repo=SalesRepository(db)
            val h=DirectoryItem(kind=Kind.HOSPITAL,name="甲院")
            contacts.saveItem(h)
            val c=Customer(name="甲",hospital=h.id)
            contacts.save(c,emptyMap(),false)
            val p=Product(name="示例产品",price=parseAmount("12.34",2))
            repo.product(p)
            assertTrue(runCatching {repo.product(p.copy(id=newId()))}.isFailure)
            assertEquals(1234L,repo.products.first().single().price!!)
            assertTrue(runCatching { parseAmount("0.0001") }.isFailure)
            val day=SaleInput(c.id,p.id,"default-4","2024-02-29",false,30000)
            val month=day.copy(batch=newId(),date="2024-02",monthly=true,quantity=35000)
            suspend fun counted()=repo.lines.first().filter {it.counted}.map {it.sale}
            repo.record(day)
            repo.record(day)
            assertEquals("30 盒",counted().totals())
            val review=runCatching {repo.record(month)}.exceptionOrNull() as ReviewSale
            assertTrue(review.conflict)
            assertEquals(1,repo.lines.first().size)
            repo.record(month,review.signature,true)
            val m=counted().single()
            assertEquals("35 盒",counted().totals())
            val feb=java.time.YearMonth.parse("2024-02")
            assertFalse(m.inside(feb.atDay(2),feb.atEndOfMonth()))
            assertTrue(m.inside(feb.atDay(1),feb.atEndOfMonth()))
            assertEquals("2023-12",quarterStart(feb,12).toString())
            assertEquals("2024-03",quarterStart(feb.plusMonths(1),12).toString())
            assertEquals("2023-04",financialStart(feb,4).toString())
            assertTrue(runCatching {repo.void(m)}.isFailure)
            repo.switchSource(m.bucket,false)
            assertEquals("30 盒",counted().totals())
            repo.void(m)
            val other=p.copy(id=newId(),unit="瓶")
            repo.product(other)
            repo.record(day.copy(batch=newId(),product=other.id,quantity=1250))
            assertEquals(setOf("30 盒","1.25 瓶"),counted().totals().lines().toSet())
            assertTrue(runCatching {repo.delete(p)}.isFailure)
            assertTrue(runCatching {repo.product(p.copy(spec="新规格"))}.isFailure)
            val b=h.copy(id=newId(),name="乙院")
            contacts.saveItem(b)
            kotlinx.coroutines.delay(5)
            contacts.save(c.copy(hospital=b.id),emptyMap(),false)
            val current=java.time.YearMonth.now().toString()
            val moved=month.copy(batch=newId(),date=current)
            val history=contacts.history(c.id).first()
            assertTrue(runCatching {repo.record(moved)}.isFailure)
            repo.record(moved.copy(split=mapOf(history.first().id to 5000L,history.last().id to 30000L)))
            val split=counted().filter {it.batch==moved.batch}
            assertEquals(2,split.distinctBy {it.hospital}.size)
            assertEquals("35 盒",split.totals())
            repo.void(split.first())
            assertFalse(counted().any {it.batch==moved.batch})
            repo.configure(SalesConfig(channels=false))
            repo.record(month.copy(batch=newId(),quantity=0))
            assertEquals("0 盒",counted().filter {it.channel=="_"}.totals())
            contacts.archive(c)
            assertTrue(runCatching {contacts.delete(c)}.isFailure)
        } finally {db.close()}
    }
}
