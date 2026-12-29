package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(indices=[Index(value=["name","spec","unit"],unique=true)])
data class Product(@PrimaryKey val id:String=newId(),val name:String="",val spec:String="",
    val unit:String="盒",val cost:Long?=null,val price:Long?=null,val stock:Long?=null,
    val note:String="",val active:Boolean=true,val created:Long=System.currentTimeMillis())

@Entity(indices=[Index(value=["name","channel"],unique=true)])
data class SalesOption(@PrimaryKey val id:String=newId(),val name:String,val channel:Boolean,val active:Boolean=true)

@Entity
data class SalesConfig(@PrimaryKey val id:Int=1,val channels:Boolean=true,val yearStart:Int=1)

@Entity(indices=[Index("customer"),Index("product"),Index("bucket"),Index("batch"),Index("month")],
    foreignKeys=[ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customer"]),
        ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"])])
data class Sale(@PrimaryKey val id:String=newId(),val batch:String,val bucket:String,
    val customer:String,val product:String,val channel:String,val month:String,val day:String?,
    val hospital:String,val department:String?,val hospitalName:String,val departmentName:String,
    val quantity:Long,val unit:String,val description:String,val note:String,
    val voided:Boolean=false,val created:Long=System.currentTimeMillis())

@Entity(indices=[Index("bucket")])
data class SourceChoice(@PrimaryKey(autoGenerate=true) val seq:Long=0,val bucket:String,
    val monthly:Boolean,val changed:Long=System.currentTimeMillis())

data class SalesLine(@Embedded val sale:Sale,val counted:Boolean)

@Entity(primaryKeys=["month","unit"])
data class MonthlyGoal(val month:String,val unit:String,val quantity:Long)

@Entity(indices=[Index("product")],foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"],onDelete=ForeignKey.CASCADE)])
data class ProductRate(@PrimaryKey val id:String=newId(),val product:String,val start:String,val end:String,val cents:Long)

@Dao
interface SalesDao {
    @Query("SELECT * FROM MonthlyGoal ORDER BY month DESC") fun goals():Flow<List<MonthlyGoal>>
    @Upsert suspend fun save(goal:MonthlyGoal)
    @Query("SELECT * FROM ProductRate ORDER BY start") fun rates():Flow<List<ProductRate>>
    @Query("SELECT * FROM ProductRate WHERE product=:id ORDER BY start") suspend fun prices(id:String):List<ProductRate>
    @Upsert suspend fun save(rate:ProductRate)
    @Delete suspend fun remove(rate:ProductRate)
    @Query("SELECT EXISTS(SELECT 1 FROM Product WHERE name=:name AND spec=:spec AND unit=:unit AND id!=:id)")
    suspend fun duplicate(name:String,spec:String,unit:String,id:String):Boolean
    @Query("SELECT * FROM Product ORDER BY name,spec") fun products():Flow<List<Product>>
    @Query("SELECT * FROM Product WHERE id=:id") suspend fun product(id:String):Product?
    @Query("SELECT * FROM SalesOption ORDER BY name") fun options():Flow<List<SalesOption>>
    @Query("SELECT * FROM SalesConfig WHERE id=1") fun config():Flow<SalesConfig?>
    @Query("SELECT * FROM SalesConfig WHERE id=1") suspend fun settings():SalesConfig?
    @Query("SELECT * FROM SalesOption") suspend fun optionRows():List<SalesOption>
    @Query("SELECT * FROM Affiliation WHERE customerId=:customer ORDER BY since") suspend fun affiliations(customer:String):List<Affiliation>
    @Query("SELECT * FROM Sale WHERE bucket=:key AND voided=0") suspend fun bucket(key:String):List<Sale>
    @Query("SELECT EXISTS(SELECT 1 FROM Sale WHERE batch=:batch)") suspend fun submitted(batch:String):Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM Sale WHERE product=:id)") suspend fun used(id:String):Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM Sale WHERE customer=:id)") suspend fun hasSales(id:String):Boolean
    @Query("SELECT * FROM SourceChoice WHERE bucket=:key ORDER BY seq DESC LIMIT 1") suspend fun choice(key:String):SourceChoice?
    @Query("""SELECT s.*, (s.voided=0 AND (s.day IS NULL) =
        (SELECT monthly FROM SourceChoice WHERE bucket=s.bucket ORDER BY seq DESC LIMIT 1)) AS counted
        FROM Sale s ORDER BY s.month DESC, s.day DESC, s.created DESC""")
    fun lines():Flow<List<SalesLine>>
    @Upsert suspend fun save(p:Product)
    @Delete suspend fun remove(p:Product)
    @Upsert suspend fun save(opt:SalesOption)
    @Upsert suspend fun save(config:SalesConfig)
    @Insert suspend fun add(s:Sale)
    @Insert suspend fun decide(c:SourceChoice)
    @Query("UPDATE Sale SET voided=1 WHERE batch=:batch") suspend fun cancel(batch:String)
}
