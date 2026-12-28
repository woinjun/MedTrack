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
class BoardTest {
    @Test fun persistenceAndPeriods()=runBlocking {
        val ctx=ApplicationProvider.getApplicationContext<Application>()
        val dir=java.io.File("build/tmp/board").apply {mkdirs()}
        val file=java.io.File.createTempFile("layout-", ".db",dir)
        fun open()=Room.databaseBuilder(ctx,MedTrackDatabase::class.java,file.absolutePath).build()
        var db=open()
        try {
            val repo=DashboardRepository(db)
            val defaults=repo.board.first()
            assertEquals(16,defaults.tiles.size)
            val moved=defaults.move(3,0)
            val layout=moved.copy(look=Appearance(font=130,color="TEAL",period="LAST"),
                tiles=moved.tiles.dropLast(1).map {if(it.type=="YEAR") it.copy(visible=false,sizePreset="LARGE",periodRule="SIX") else it})
            repo.save(layout)
            db.close()
            db=open()
            val reopened=DashboardRepository(db)
            val board=reopened.board.first()
            assertEquals("PEOPLE",board.tiles.first().type)
            assertEquals(130,board.look.font)
            assertEquals("TEAL",board.look.color)
            assertEquals(15,board.tiles.size)
            val year=board.tiles.single {it.type=="YEAR"}
            assertFalse(year.visible)
            assertEquals("LARGE",year.sizePreset)
            val now=java.time.YearMonth.parse("2026-01")
            assertEquals(6,board.window(year,now,4).count)
            assertEquals("2025-12",board.window(defaultTile("SALES"),now,4).last.toString())
            assertEquals(10,board.window(defaultTile("AVG"),now,4).count)
            assertTrue(runCatching {reopened.save(board.copy(tiles=listOf(year.copy(sizePreset="INVALID"))))}.isFailure)
            assertEquals(board,reopened.board.first())
            reopened.save(Board(tiles=emptyList()))
            assertTrue(reopened.board.first().tiles.isEmpty())
            reopened.save(Board())
            assertEquals(defaults.tiles,reopened.board.first().tiles)
        } finally {db.close();file.delete()}
    }
}
