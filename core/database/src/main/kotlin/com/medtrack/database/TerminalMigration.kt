package com.medtrack.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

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
        )""")
    db.execSQL("""UPDATE Sale SET pharmacyId=(
        SELECT id FROM DirectoryItem WHERE kind='PHARMACY' AND parent='' AND name=trim(Sale.outlet)
    ) WHERE pharmacyId IS NULL AND trim(outlet)<>''""")
}
