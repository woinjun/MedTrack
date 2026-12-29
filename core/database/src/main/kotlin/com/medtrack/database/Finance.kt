package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(indices=[Index(value=["payment","name"],unique=true)])
data class FinanceOption(@PrimaryKey val id:String=newId(),val payment:Boolean,val name:String,val active:Boolean=true)

// A voucher represents either an expense or a cash payment. Only allocations settle expenses.
@Entity(indices=[Index("customer"),Index("month")],foreignKeys=[
    ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customer"])])
data class Voucher(@PrimaryKey val id:String=newId(),val payment:Boolean,val customer:String,
    val cents:Long,val date:String,val month:String=date.take(7),val category:String,val basis:String,
    val description:String="",val note:String="",val hospital:String="",val department:String="",
    val owner:String="",val receipt:String="",val mime:String="",val bytes:Long=0,val digest:String="",
    val draft:Boolean=false,val reason:String="",val created:Long=System.currentTimeMillis(),
    val confirmed:Long?=null,val cancelled:Long?=null,val revision:Int=0)

@Entity(indices=[Index("payment"),Index("expense")],foreignKeys=[
    ForeignKey(entity=Voucher::class,parentColumns=["id"],childColumns=["payment"]),
    ForeignKey(entity=Voucher::class,parentColumns=["id"],childColumns=["expense"])])
data class Allocation(@PrimaryKey val id:String=newId(),val payment:String,val expense:String,
    val cents:Long,val date:String,val reason:String="",val created:Long=System.currentTimeMillis(),val cancelled:Long?=null)

@Dao
interface FinanceDao {
    @Query("SELECT * FROM Voucher WHERE id=:id") suspend fun document(id:String):Voucher?
    @Query("SELECT * FROM Allocation WHERE id=:id") suspend fun link(id:String):Allocation?
    @Query("SELECT EXISTS(SELECT 1 FROM Voucher WHERE customer=:customer AND payment=:payment AND date=:date AND cents=:cents AND cancelled IS NULL)")
    suspend fun duplicate(customer:String,payment:Boolean,date:String,cents:Long):Boolean
    @Query("SELECT COALESCE(SUM(cents),0) FROM Allocation WHERE (expense=:id OR payment=:id) AND cancelled IS NULL")
    suspend fun applied(id:String):Long
    @Query("SELECT COALESCE(SUM(cents),0) FROM Voucher WHERE payment=:payment AND cancelled IS NULL AND draft=0")
    suspend fun total(payment:Boolean):Long
    @Query("SELECT EXISTS(SELECT 1 FROM Voucher WHERE customer=:customer)") suspend fun used(customer:String):Boolean
    @Query("SELECT * FROM Voucher ORDER BY date DESC,created DESC") suspend fun documents():List<Voucher>
    @Query("SELECT * FROM Allocation ORDER BY date DESC,created DESC") suspend fun links():List<Allocation>
    @Query("SELECT * FROM FinanceOption ORDER BY name") suspend fun options():List<FinanceOption>
    @Insert suspend fun insert(v:Voucher)
    @Insert suspend fun insert(a:Allocation)
    @Update suspend fun update(v:Voucher)
    @Update suspend fun update(a:Allocation)
    @Upsert suspend fun save(o:FinanceOption)
    @Query("SELECT (SELECT count(*) FROM Voucher)+(SELECT count(*) FROM Allocation)+(SELECT count(*) FROM FinanceOption)")
    fun changes():Flow<Long>
}
