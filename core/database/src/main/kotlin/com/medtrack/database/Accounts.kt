package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"])])
data class FeeSwitch(@PrimaryKey val product:String,val payout:Boolean=true,val company:Boolean=false)

@Entity(primaryKeys=["product","month"],foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"])])
data class FundingRule(val product:String,val month:String,val manual:Boolean,val inside:Int,val outside:Int,
    val price:Long,val opening:Long=0,val terminals:String?=null)

@Entity(indices=[Index("product")],foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"])])
data class CompanyCredit(@PrimaryKey val id:String,val product:String,val day:String,val cents:Long,val note:String="")

@Dao interface AccountDao {
    @Query("SELECT * FROM FeeSwitch") fun switches():Flow<List<FeeSwitch>>
    @Query("SELECT * FROM FundingRule ORDER BY month") fun rules():Flow<List<FundingRule>>
    @Query("SELECT * FROM CompanyCredit ORDER BY day DESC") fun credits():Flow<List<CompanyCredit>>
    @Query("SELECT * FROM FeeSwitch WHERE product=:id") suspend fun flags(id:String):FeeSwitch?
    @Query("SELECT * FROM FundingRule WHERE product=:id ORDER BY month") suspend fun history(id:String):List<FundingRule>
    @Query("SELECT * FROM CompanyCredit WHERE product=:id") suspend fun payments(id:String):List<CompanyCredit>
    @Upsert suspend fun save(row:FeeSwitch)
    @Upsert suspend fun save(row:FundingRule)
    @Insert suspend fun insert(row:CompanyCredit)
    @Delete suspend fun delete(row:CompanyCredit)
}
