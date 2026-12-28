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
