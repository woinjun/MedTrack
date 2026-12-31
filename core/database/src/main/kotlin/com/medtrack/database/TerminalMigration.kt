package com.medtrack.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

private val pharmacyHeaders=setOf("品规名称","产品名称","药品名称","药店名称","终端名称","品规")
fun isPharmacyHeader(name:String)=name.trim().trim('\uFEFF').trim() in pharmacyHeaders

class TerminalMigration : AutoMigrationSpec {
    override fun onPostMigrate(db:SupportSQLiteDatabase) = linkLegacyPharmacies(db)
}

// Used by Room upgrades and by restoration of backups written before version 11.
// Keep historical attribution, source selections and amounts untouched.
fun linkLegacyPharmacies(db:SupportSQLiteDatabase) {
    db.execSQL("""INSERT OR IGNORE INTO DirectoryItem(id,kind,parent,name,active)
        SELECT lower(hex(randomblob(16))), 'PHARMACY', '', shop, 1 FROM (
            SELECT trim(outlet) AS shop FROM Sale WHERE trim(outlet)<>''
            UNION SELECT trim(outlet) FROM Purchase WHERE trim(outlet)<>''
        ) WHERE shop NOT IN ('品规名称','产品名称','药品名称','药店名称','终端名称','品规')""")
    db.execSQL("""UPDATE Sale SET pharmacyId=(
        SELECT id FROM DirectoryItem WHERE kind='PHARMACY' AND parent='' AND name=trim(Sale.outlet)
    ) WHERE pharmacyId IS NULL AND trim(outlet)<>''""")
}
