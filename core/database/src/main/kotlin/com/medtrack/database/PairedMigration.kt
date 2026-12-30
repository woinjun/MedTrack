package com.medtrack.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.YearMonth

class PairedMigration : AutoMigrationSpec {
    override fun onPostMigrate(db:SupportSQLiteDatabase)=activatePairedRules(db)
}

// Keep closed months and legacy single-source exceptions unchanged.
fun activatePairedRules(db:SupportSQLiteDatabase) {
    val month=YearMonth.now().toString()
    db.execSQL("""INSERT OR IGNORE INTO PerformanceRule(product,start,inside,outside,paired)
        SELECT r.product,?,r.inside,r.outside,1 FROM PerformanceRule r
        WHERE r.inside<2 AND r.outside<2 AND r.start=(
            SELECT MAX(h.start) FROM PerformanceRule h WHERE h.product=r.product AND h.start<?)""",arrayOf(month,month))
    db.execSQL("UPDATE PerformanceRule SET paired=1 WHERE start>=? AND inside<2 AND outside<2",arrayOf(month))
}
