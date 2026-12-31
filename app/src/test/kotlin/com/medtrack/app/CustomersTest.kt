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
    @Test fun reorderedAndCorrectedBatch()=runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try{
            val repo=ContactRepository(db)
            val rows=repo.batch("主治医师 心内科 明湖医院 林悦 13800000000\n南山医院 张三 骨科 副主任医师\n姓名：李四 医院：星河医院 职称：主任 科室：眼科")
            assertEquals(listOf("林悦","明湖医院","心内科","主治医师","13800000000",""),rows.rows.first())
            assertEquals("骨科",rows.rows[1][2])
            assertEquals("主任",rows.rows[2][3])
            val mapped=repo.batch("职称\t医院名称\t科室\t姓名\t备注\n教授\t南山医院\t骨科\t林一\t晚班")
            assertEquals(listOf("林一","南山医院","骨科","教授","","晚班"),mapped.rows.single())
            val edited=mapped.corrected(0,mapped.rows.single().toMutableList().apply {set(0,"林二")})
            val checked=repo.batch(edited)
            assertTrue(repo.people.first().isEmpty())
            repo.batch(edited,checked)
            assertEquals("林二",repo.people.first().single().name)
            assertTrue(isPharmacyHeader(" 品规名称 "))
            assertFalse(isPharmacyHeader("品规名称药房"))
        }finally {db.close()}
    }
    @Test fun repeatedBatchesUseFreshDirectory()=runBlocking {
        val db=Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),MedTrackDatabase::class.java).build()
        try {
            val r=ContactRepository(db)
            val a="姓名,医院,科室,职称,手机号\n张三,明湖医院,内科,,138-0000-0000"
            val first=r.batch(a)
            assertTrue(r.people.first().isEmpty())
            r.batch(a,first)
            assertTrue(runCatching {r.batch(a,first)}.isFailure)
            val b="张三 明湖医院 内科\n张三\t明湖医院\t外科\n张三，南山医院，内科\n李四,江湾医院,,,13800000000\n无医院\n赵五,江湾医院,,,123"
            val second=r.batch(b)
            assertEquals(2,second.rows.size)
            assertEquals(4,second.skipped.size)
            assertEquals(2,second.sameNames)
            r.batch(b,second)
            assertEquals(3,r.people.first().size)
            assertTrue(r.batch(b).rows.isEmpty())
            val unused=r.people.first().first()
            r.removeProfile(unused)
            assertNull(db.contacts().customer(unused.id))
        } finally {db.close()}
    }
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
