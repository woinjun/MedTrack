package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity data class StockProduct(@PrimaryKey val product:String)
@Entity(primaryKeys=["product","terminal"])
data class StockLink(val product:String,val terminal:String)
@Entity(primaryKeys=["product","terminal","day"],indices=[Index("day")])
data class StockCount(val product:String,val terminal:String,val day:String,val quantity:Long,
    val zeroSince:String?=null,val manual:Boolean?=null)

@Entity(primaryKeys=["product","terminal"])
data class PurchaseExclusion(val product:String,val terminal:String)

data class StockTarget(val terminal:String,val quantity:Long?,val excluded:Boolean)

@Dao interface StockDao {
    @Query("SELECT terminal FROM StockLink WHERE product=:product") suspend fun linkedIds(product:String):List<String>
    @Query("SELECT terminal FROM PurchaseExclusion WHERE product=:product") suspend fun excludedIds(product:String):List<String>
    @Delete suspend fun removeLinks(rows:List<StockLink>)
    @Delete suspend fun removeExclusions(rows:List<PurchaseExclusion>)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun enableIfMissing(row:StockProduct)
    @Query("SELECT id FROM DirectoryItem WHERE kind IN ('HOSPITAL','PHARMACY')")
    suspend fun terminalIds():List<String>
    @Query("""SELECT l.terminal,c.quantity,(x.terminal IS NOT NULL) AS excluded
        FROM StockLink l JOIN StockProduct p ON p.product=l.product
        JOIN DirectoryItem d ON d.id=l.terminal
        LEFT JOIN StockCount c ON c.product=l.product AND c.terminal=l.terminal AND c.day=:day
        LEFT JOIN PurchaseExclusion x ON x.product=l.product AND x.terminal=l.terminal
        WHERE l.product=:product AND l.terminal IN (:ids) AND d.active=1
        AND (d.kind='HOSPITAL' OR (:channels AND d.kind='PHARMACY'))""")
    suspend fun targets(product:String,ids:List<String>,day:String,channels:Boolean):List<StockTarget>
    @Query("SELECT * FROM PurchaseExclusion") fun exclusions():Flow<List<PurchaseExclusion>>
    @Query("SELECT EXISTS(SELECT 1 FROM PurchaseExclusion WHERE product=:product AND terminal=:terminal)")
    suspend fun excluded(product:String,terminal:String):Boolean
    @Query("DELETE FROM PurchaseExclusion WHERE product=:product") suspend fun resetPurchases(product:String)
    @Upsert suspend fun exclude(rows:List<PurchaseExclusion>)
    @Query("SELECT MAX(day) FROM StockCount WHERE product=:product AND terminal=:terminal AND day<:day")
    suspend fun previous(product:String,terminal:String,day:String):String?
    @Query("SELECT EXISTS(SELECT 1 FROM Purchase WHERE product=:product AND hospital=:terminal AND counted=1 AND date<=:day AND (CASE WHEN monthly=1 THEN date(date,'+1 month','-1 day') ELSE COALESCE(through,date) END)>:since)")
    suspend fun received(product:String,terminal:String,since:String,day:String):Boolean
    @Query("UPDATE StockCount SET zeroSince=NULL WHERE product=:product AND terminal=:terminal AND zeroSince<:end AND day>=:start")
    suspend fun invalidateZero(product:String,terminal:String,start:String,end:String)
    @Query("UPDATE StockCount SET zeroSince=NULL WHERE product=:product AND terminal IN (:ids) AND zeroSince<:day AND day>:day")
    suspend fun splitInterval(product:String,ids:List<String>,day:String)
    @Query("SELECT * FROM StockProduct") fun products():Flow<List<StockProduct>>
    @Query("SELECT * FROM StockLink") fun links():Flow<List<StockLink>>
    @Query("SELECT * FROM StockCount ORDER BY day DESC") fun counts():Flow<List<StockCount>>
    @Query("SELECT quantity FROM StockCount WHERE product=:product AND terminal=:terminal AND day=:day")
    suspend fun quantity(product:String,terminal:String,day:String):Long?
    @Upsert suspend fun enable(row:StockProduct)
    @Query("DELETE FROM StockProduct WHERE product=:product") suspend fun disable(product:String)
    @Query("DELETE FROM StockLink WHERE product=:product") suspend fun unlink(product:String)
    @Query("DELETE FROM StockLink WHERE terminal=:terminal AND product=:product") suspend fun remove(terminal:String,product:String)
    @Upsert suspend fun link(rows:List<StockLink>)
    @Upsert suspend fun save(rows:List<StockCount>)
}
