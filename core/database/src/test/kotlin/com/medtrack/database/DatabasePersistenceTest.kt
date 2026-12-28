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
    @Test fun upgradeFromStageOnePreservesSettingsAndWidgets() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = java.io.File("build/tmp/room-test").apply { mkdirs() }
        val file = java.io.File.createTempFile("upgrade-", ".db", directory)
        val schema = org.json.JSONObject(java.io.File("schemas/com.medtrack.database.MedTrackDatabase/1.json").readText())
            .getJSONObject("database")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                old.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            }
            old.execSQL("INSERT INTO app_settings VALUES(1,'旧空间','DARK')")
            old.execSQL("INSERT INTO dashboard_widgets VALUES('w','SALES',1,1,'LARGE','YEAR')")
            old.version = 1
        }
        val db = Room.databaseBuilder(context, MedTrackDatabase::class.java, file.absolutePath).build()
        try {
            assertEquals(AppSettingsEntity(1,"旧空间","DARK"), db.settingsDao().observe().first())
            assertEquals("YEAR", db.settingsDao().observeWidgets().first().single().periodRule)
            assertEquals(0, db.contacts().customers().first().size)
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
