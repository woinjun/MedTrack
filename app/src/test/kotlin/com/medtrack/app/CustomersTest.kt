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
class CustomersTest {
    @Test fun customerLifecycle() = runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try {
            val r=ContactRepository(db)
            val a=DirectoryItem(kind=Kind.HOSPITAL,name="示例医院甲")
            val b=DirectoryItem(kind=Kind.HOSPITAL,name="示例医院乙")
            val d=DirectoryItem(kind=Kind.DEPARTMENT,parent=a.id,name="心内科")
            listOf(a,b,d).forEach { r.saveItem(it) }
            val p=Customer(name="示例客户",hospital=a.id,department=d.id)
            val f=FieldDefinition(name="日期",type=FieldType.DATE,required=true)
            r.field(f)
            assertTrue(runCatching { r.save(p,mapOf(f.id to "2025-02-29"),false) }.isFailure)
            assertTrue(r.people.first().isEmpty())
            val v=mapOf(f.id to "2024-02-29")
            r.save(p,v,false)
            assertTrue(runCatching { r.save(p.copy(id=newId()),v,false) }.exceptionOrNull() is DuplicateContact)
            assertTrue(runCatching { r.save(p.copy(hospital=b.id),v,false) }.isFailure)
            r.save(p.copy(hospital=b.id,department=null),emptyMap(),false)
            assertEquals(2,r.history(p.id).first().size)
            assertEquals("2024-02-29",r.values(p.id).first().single().value)
            assertTrue(runCatching { r.deleteField(f) }.isFailure)
            assertTrue(runCatching { r.delete(p) }.isFailure)
            r.archive(p)
            assertTrue(r.people.first().single().archived)
            r.archive(p)
            assertFalse(r.people.first().single().archived)
            r.archive(p)
            r.delete(p)
            assertTrue(r.people.first().isEmpty())
            assertTrue(r.history(p.id).first().isEmpty())
            assertTrue(r.values(p.id).first().isEmpty())
        } finally { db.close() }
    }
}
