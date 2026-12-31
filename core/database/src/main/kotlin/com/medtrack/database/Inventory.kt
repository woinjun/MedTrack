package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity data class StockProduct(@PrimaryKey val product:String)
@Entity(primaryKeys=["product","terminal"])
data class StockLink(val product:String,val terminal:String)
@Entity(primaryKeys=["product","terminal","day"])
data class StockCount(val product:String,val terminal:String,val day:String,val quantity:Long)

@Dao interface StockDao {
    @Query("SELECT * FROM StockProduct") fun products():Flow<List<StockProduct>>
    @Query("SELECT * FROM StockLink") fun links():Flow<List<StockLink>>
    @Query("SELECT * FROM StockCount ORDER BY day DESC") fun counts():Flow<List<StockCount>>
    @Query("SELECT quantity FROM StockCount WHERE product=:product AND terminal=:terminal AND day=:day")
    suspend fun quantity(product:String,terminal:String,day:String):Long?
    @Query("SELECT COUNT(*) FROM StockLink JOIN StockProduct USING(product) WHERE product=:product AND terminal=:terminal")
    suspend fun enabled(product:String,terminal:String):Int
    @Upsert suspend fun enable(row:StockProduct)
    @Query("DELETE FROM StockProduct WHERE product=:product") suspend fun disable(product:String)
    @Query("DELETE FROM StockLink WHERE product=:product") suspend fun unlink(product:String)
    @Query("DELETE FROM StockLink WHERE terminal=:terminal AND product=:product") suspend fun remove(terminal:String,product:String)
    @Upsert suspend fun link(rows:List<StockLink>)
    @Upsert suspend fun save(rows:List<StockCount>)
}
