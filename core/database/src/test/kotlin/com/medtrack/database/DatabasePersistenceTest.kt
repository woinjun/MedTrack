package com.medtrack.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35])
class DatabasePersistenceTest {
    @Test fun upgradeFromStageOnePreservesSettingsAndWidgets() = upgrade(1)
    @Test fun upgradeFromStageTwoPreservesCustomer() = upgrade(2)
    @Test fun upgradeFromStageThreePreservesSales() = upgrade(3)
    @Test fun upgradeFromStageFourPreservesAdvanceAndAllocation() = upgrade(4)
    @Test fun upgradeFromReleasePreservesLedger() = upgrade(5)
    @Test fun upgradeFrom152PreservesLedger() = upgrade(6)
    @Test fun upgradeFrom160PreservesLedger() = upgrade(7)
    @Test fun upgradeFrom161PreservesBusiness() = upgrade(8)
    @Test fun upgradeFrom181PreservesPurchaseScope() = upgrade(9)
    @Test fun upgradeFrom185LinksLegacyPharmacies() = upgrade(10)
    @Test fun upgradeFrom188KeepsPastRules() = upgrade(11)
    @Test fun upgradeFrom191PreservesPurchases() = upgrade(12)
    @Test fun upgradeFrom192KeepsLedger() = upgrade(13)
    @Test fun upgradeFrom212KeepsLedger() = upgrade(14)
    @Test fun upgradeFrom220KeepsLedger() = upgrade(15)
    @Test fun upgradeFrom223KeepsTerminalSettingsAndLedger() = upgrade(16)
    @Test fun upgradeFrom350KeepsBooks() = upgrade(20)
    @Test fun upgradeFrom321KeepsPlans() = upgrade(19)
    @Test fun upgradeFrom300PreservesSortedLedger() = upgrade(18)
    @Test fun upgradeFrom250PreservesUnsortedLedger() = upgrade(17)
    private fun upgrade(version:Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = java.io.File("build/tmp/room-test").apply { mkdirs() }
        val file = java.io.File.createTempFile("upgrade-", ".db", directory)
        val schema = org.json.JSONObject(java.io.File("schemas/com.medtrack.database.MedTrackDatabase/$version.json").readText())
            .getJSONObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                old.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
                e.optJSONArray("indices")?.let { indices->
                    for(j in 0 until indices.length()) old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}",e.getString("tableName")))
                }
            }
            if(version>=2) {
                old.execSQL("INSERT INTO DirectoryItem(id,kind,parent,name,active) VALUES('h','HOSPITAL','','示例医院',1)")
                old.execSQL("INSERT INTO Customer VALUES('c','示例客户','','h',NULL,NULL,'',0,1,1" + if(version>=18)",7)" else ")")
                old.execSQL("INSERT INTO Affiliation VALUES('a','c','h',NULL,1,NULL,'示例医院')")
            }
            if(version>=3) {
                old.execSQL("INSERT INTO Product(id,name,spec,unit,cost,price,stock,note,active,created) VALUES('p','示例产品','','盒',NULL,NULL,NULL,'',1,1)")
                old.execSQL("INSERT INTO Sale(id,batch,bucket,customer,product,channel,month,day,hospital,department,hospitalName,departmentName,quantity,unit,description,note,voided,created) VALUES('s','b','k','c','p','_','2025-01',NULL,'h',NULL,'示例医院','',30000,'盒','示例产品','',0,1)")
                old.execSQL("INSERT INTO SourceChoice VALUES(1,'k',1,1)")
            }
            if(version>=8){
                old.execSQL("INSERT INTO PerformanceRule(product,start,inside,outside) VALUES('p','2025-01',0,1)")
                old.execSQL("INSERT INTO Purchase(id,product,hospital,date,monthly,quantity,outlet,note,counted,created) VALUES('o','p','h','2025-01-01',1,300000,NULL,'',1,1)")
            }
            if(version>=15){
                old.execSQL("INSERT INTO StockProduct(product) VALUES('p')")
                old.execSQL("INSERT INTO StockLink(product,terminal) VALUES('p','h')")
                old.execSQL("INSERT INTO StockCount(product,terminal,day,quantity) VALUES('p','h','2025-01-31',42000)")
            }
            if(version>=16){
                old.execSQL("INSERT INTO PurchaseExclusion(product,terminal) VALUES('p','h')")
                old.execSQL("UPDATE StockCount SET manual=1 WHERE terminal='h'")
            }
            if(version==20)old.execSQL("INSERT INTO BookEntry(id,product,customer,cents,date,method,note,created) VALUES('pay','p','c',12345,'2025-01-01','现金','',1)")
            if(version==10)old.execSQL("UPDATE Sale SET outlet='康宁药店'")
            if(version>=7)old.execSQL("UPDATE Sale SET lockedPrice=8000")
            if(version>=4) {
                old.execSQL("INSERT INTO Voucher VALUES('pay',1,'c',200000,'2025-01-10','2025-01','现金','依据','','','h','','a','','',0,'',0,'',1,1,NULL,1)")
                old.execSQL("INSERT INTO Voucher VALUES('cost',0,'c',60000,'2025-02-01','2025-02','讲课费','依据','活动','','h','','a','','',0,'',0,'',1,1,NULL,1)")
                old.execSQL("INSERT INTO Allocation VALUES('link','pay','cost',60000,'2025-02-01','',1,NULL)")
            }
            old.execSQL("INSERT INTO app_settings VALUES(1,'旧空间','DARK')")
            old.execSQL("INSERT INTO dashboard_widgets VALUES('w','SALES',1,1,'LARGE','YEAR')")
            old.version = version
        }
        val db = Room.databaseBuilder(context, MedTrackDatabase::class.java, file.absolutePath).build()
        try {
            if(version==20){
                val entry=requireNotNull(db.sales().entry("pay"))
                assertEquals(false,entry.adjustment)
                assertEquals(12345L,entry.cents)
            }
            if(version>=18)assertEquals(7L,db.contacts().customer("c")?.sortOrder)
            assertEquals(true,db.sales().plans().first().isEmpty())
            assertEquals(AppSettingsEntity(1,"旧空间","DARK"), db.settingsDao().observe().first())
            assertEquals("YEAR", db.settingsDao().observeWidgets().first().single().periodRule)
            if(version>=4) {
                val paid=db.finance().documents().single {it.payment}.cents
                assertEquals(140000L,paid-db.finance().links().single().cents)
            } else assertEquals(0, db.finance().documents().size)
            if(version>=15){
                assertEquals(StockCount("p","h","2025-01-31",42000,manual=if(version>=16)true else null),db.stock().counts().first().single())
                assertEquals(StockLink("p","h"),db.stock().links().first().single())
                assertEquals(StockProduct("p"),db.stock().products().first().single())
                assertEquals(version>=16,db.stock().excluded("p","h"))
            }
            if(version>=8){assertEquals(false,db.sales().purchases().first().single().unified);assertEquals(true,db.sales().purchases().first().single().restorable);val rules=db.sales().rules().first();assertEquals(0,rules.single {!it.paired}.inside);if(version<12)assertEquals(java.time.YearMonth.now().toString(),rules.single {it.paired}.start);assertEquals(null,db.sales().purchases().first().single().through)}
            if(version>=3) {
                val line=db.sales().lines().first().single()
                if(version>=7)assertEquals(8000L,line.sale.lockedPrice)
                if(version==10){
                    val pharmacy=requireNotNull(db.contacts().byName(Kind.PHARMACY,"康宁药店"))
                    assertEquals(pharmacy.id,line.sale.pharmacyId)
                    assertEquals("h",line.sale.hospital)
                    assertEquals("h",db.sales().purchases().first().single().hospital)
                }else assertEquals(null,line.sale.outlet)
                assertEquals(true,line.counted)
                assertEquals(30000L,line.sale.quantity)
            } else assertEquals(0, db.sales().lines().first().size)
            if(version>=2) {
                assertEquals("示例客户",db.contacts().customers().first().single().name)
                assertEquals("示例医院",db.sales().affiliations("c").single().snapshot)
            } else assertEquals(0, db.contacts().customers().first().size)
        } finally { db.close();file.delete() }
    }
    @Test fun settingsSurviveDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Keep sqlite4java's journal and WAL paths below the Windows path limit.
        val directory = java.io.File("build/tmp/room-test").apply { mkdirs() }
        val dbFile = java.io.File.createTempFile("settings-", ".db", directory)
        val name = dbFile.absolutePath
        fun open() = Room.databaseBuilder(context, MedTrackDatabase::class.java, name).build()
        val first = open()
        try { first.settingsDao().save(AppSettingsEntity(spaceName = "测试空间", theme = "DARK")) }
        finally { first.close() }
        val reopened = open()
        try { assertEquals(AppSettingsEntity(spaceName = "测试空间", theme = "DARK"), reopened.settingsDao().observe().first()) }
        finally { reopened.close(); dbFile.delete() }
    }
}
