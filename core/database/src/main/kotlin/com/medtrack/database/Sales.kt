package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(indices=[Index(value=["name","spec","unit"],unique=true)])
data class Product(@PrimaryKey val id:String=newId(),val name:String="",val spec:String="",
    val unit:String="盒",val cost:Long?=null,val price:Long?=null,val stock:Long?=null,
    val note:String="",val active:Boolean=true,val created:Long=System.currentTimeMillis(),val glyph:Int?=null,val sortOrder:Long?=null)

@Entity(indices=[Index(value=["name","channel"],unique=true)])
data class SalesOption(@PrimaryKey val id:String=newId(),val name:String,val channel:Boolean,val active:Boolean=true)

@Entity
data class SalesConfig(@PrimaryKey val id:Int=1,val channels:Boolean=true,val yearStart:Int=1)

@Entity(indices=[Index("customer"),Index("product"),Index("bucket"),Index("batch"),
    Index("product","customer","month","voided"),Index("month","day","created")],
    foreignKeys=[ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customer"]),
        ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"])])
data class Sale(@PrimaryKey val id:String=newId(),val batch:String,val bucket:String,
    val customer:String,val product:String,val channel:String,val month:String,val day:String?,
    val hospital:String,val department:String?,val hospitalName:String,val departmentName:String,
    val quantity:Long,val unit:String,val description:String,val note:String,
    val voided:Boolean=false,val created:Long=System.currentTimeMillis(),val through:String?=null,val lockedPrice:Long?=null,
    val outlet:String?=null,val pharmacyId:String?=null)

@Entity(indices=[Index("bucket")])
data class SourceChoice(@PrimaryKey(autoGenerate=true) val seq:Long=0,val bucket:String,
    val monthly:Boolean,val changed:Long=System.currentTimeMillis())

data class SalesLine(@Embedded val sale:Sale,val counted:Boolean)

@Entity(primaryKeys=["month","unit"])
data class MonthlyGoal(val month:String,val unit:String,val quantity:Long)

@Entity(indices=[Index("product")],foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"],onDelete=ForeignKey.CASCADE)])
data class ProductRate(@PrimaryKey val id:String=newId(),val product:String,val start:String,val end:String,val cents:Long)

@Entity(indices=[Index("customer"),Index("product"),Index("recipient"),Index("date","created")],foreignKeys=[
    ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"]),
    ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customer"]),
    ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["recipient"])])
data class BookEntry(@PrimaryKey val id:String=newId(),val product:String,val customer:String,
    val cents:Long,val date:String,val method:String="",val note:String="",val recipient:String?=null,
    val created:Long=System.currentTimeMillis())

@Entity(primaryKeys=["product","start"],foreignKeys=[
    ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"],onDelete=ForeignKey.CASCADE)])
data class PerformanceRule(val product:String,val start:String,val inside:Int=1,val outside:Int=1,
    @ColumnInfo(defaultValue="0") val paired:Boolean=true)

@Entity(indices=[Index("product","hospital","date"),Index("hospital"),Index("date","created")],foreignKeys=[
    ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"]),
    ForeignKey(entity=DirectoryItem::class,parentColumns=["id"],childColumns=["hospital"])])
// The existing hospital column references DirectoryItem.id for either type of terminal.
data class Purchase(@PrimaryKey val id:String=newId(),val product:String,val hospital:String,
    val date:String,val monthly:Boolean,val quantity:Long,val outlet:String?=null,val note:String="",
    val counted:Boolean=true,val created:Long=System.currentTimeMillis(),
    @ColumnInfo(defaultValue="1") val restorable:Boolean=true,
    @ColumnInfo(defaultValue="0") val unified:Boolean=false,val through:String?=null)

@Entity
data class BusinessMode(@PrimaryKey val start:String,val channels:Boolean=true,val purchases:Boolean=true)

@Entity(primaryKeys=["product","start"],foreignKeys=[ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"],onDelete=ForeignKey.CASCADE)])
data class ProductMode(val product:String,val start:String,val channels:Boolean,val purchases:Boolean)

@Entity(indices=[Index("record")])
data class Revision(@PrimaryKey(autoGenerate=true) val seq:Long=0,val record:String,val product:String,
    val changed:Long=System.currentTimeMillis(),val created:Long,val label:String,val before:String,val after:String?,val original:String)

@Dao
interface SalesDao {
    @Query("SELECT * FROM ProductMode ORDER BY start") fun productModes():Flow<List<ProductMode>>
    @Upsert suspend fun save(mode:ProductMode)
    @Insert suspend fun revise(value:Revision)
    @Query("SELECT * FROM Revision WHERE record=:id ORDER BY seq DESC") fun revisions(id:String):Flow<List<Revision>>
    @Query("SELECT * FROM Revision WHERE product=:product ORDER BY seq DESC") fun changes(product:String):Flow<List<Revision>>
    @Query("SELECT * FROM Sale WHERE id=:id AND voided=0") suspend fun sale(id:String):Sale?
    @Query("SELECT * FROM Purchase WHERE id=:id") suspend fun purchase(id:String):Purchase?
    @Delete suspend fun removeSale(row:Sale)
    @Delete suspend fun removeEntry(row:BookEntry)
    @Delete suspend fun removeOrder(row:Purchase)

    @Query("SELECT * FROM BusinessMode ORDER BY start") fun modes():Flow<List<BusinessMode>>
    @Upsert suspend fun save(mode:BusinessMode)
    @Query("SELECT * FROM TerminalPlan") fun plans():Flow<List<TerminalPlan>>
    @Query("DELETE FROM TerminalPlan WHERE product=:product AND month=:month AND scope=:scope")
    suspend fun clearPlan(product:String,month:String,scope:Boolean)
    @Query("DELETE FROM MonthlyGoal WHERE month=:month AND unit=:unit")
    suspend fun clearGoal(month:String,unit:String)
    @Upsert suspend fun savePlan(rows:List<TerminalPlan>)
    @Query("SELECT * FROM PerformanceRule ORDER BY start") fun rules():Flow<List<PerformanceRule>>
    @Query("SELECT * FROM Purchase ORDER BY date DESC, created DESC") fun purchases():Flow<List<Purchase>>
    @Query("SELECT * FROM Purchase WHERE product=:product AND hospital=:hospital AND date LIKE :period")
    suspend fun orders(product:String,hospital:String,period:String):List<Purchase>
    @Upsert suspend fun save(rule:PerformanceRule)
    @Upsert suspend fun save(order:Purchase)
    @Query("SELECT * FROM BookEntry ORDER BY date DESC,created DESC") fun entries():Flow<List<BookEntry>>
    @Insert suspend fun addEntry(entry:BookEntry)
    @Query("SELECT * FROM BookEntry WHERE id=:id") suspend fun entry(id:String):BookEntry?
    @Query("SELECT * FROM Sale WHERE product=:product AND lockedPrice IS NULL") suspend fun unlocked(product:String):List<Sale>
    @Update suspend fun updateSale(row:Sale)
    @Query("DELETE FROM ProductRate WHERE product=:id") suspend fun clearPrices(id:String)
    @Query("SELECT EXISTS(SELECT 1 FROM BookEntry WHERE customer=:id OR recipient=:id)") suspend fun inBook(id:String):Boolean
    @Query("SELECT * FROM Sale WHERE product=:product AND customer=:customer AND month=:month AND voided=0") suspend fun existing(product:String,customer:String,month:String):List<Sale>
    @Query("SELECT * FROM MonthlyGoal ORDER BY month DESC") fun goals():Flow<List<MonthlyGoal>>
    @Upsert suspend fun save(goal:MonthlyGoal)
    @Query("SELECT * FROM ProductRate ORDER BY start") fun rates():Flow<List<ProductRate>>
    @Query("SELECT * FROM ProductRate WHERE product=:id ORDER BY start") suspend fun prices(id:String):List<ProductRate>
    @Upsert suspend fun save(rate:ProductRate)
    @Query("SELECT EXISTS(SELECT 1 FROM Product WHERE name=:name AND spec=:spec AND unit=:unit AND id!=:id)")
    suspend fun duplicate(name:String,spec:String,unit:String,id:String):Boolean
    @Query("SELECT COALESCE(MAX(sortOrder),0)+1 FROM Product") suspend fun nextProduct():Long
    @Query("UPDATE Product SET sortOrder=:rank WHERE id=:id") suspend fun rankProduct(id:String,rank:Long)
    @Query("SELECT * FROM Product ORDER BY sortOrder,name,spec,id") fun products():Flow<List<Product>>
    @Query("SELECT * FROM Product WHERE id=:id") suspend fun product(id:String):Product?
    @Query("SELECT * FROM SalesOption ORDER BY name") fun options():Flow<List<SalesOption>>
    @Query("SELECT * FROM SalesConfig WHERE id=1") fun config():Flow<SalesConfig?>
    @Query("SELECT * FROM SalesConfig WHERE id=1") suspend fun settings():SalesConfig?
    @Query("SELECT * FROM SalesOption") suspend fun optionRows():List<SalesOption>
    @Query("SELECT * FROM Affiliation WHERE customerId=:customer ORDER BY since") suspend fun affiliations(customer:String):List<Affiliation>
    @Query("SELECT * FROM Sale WHERE bucket=:key AND voided=0") suspend fun bucket(key:String):List<Sale>
    @Query("SELECT EXISTS(SELECT 1 FROM Sale WHERE batch=:batch)") suspend fun submitted(batch:String):Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM Sale WHERE product=:id UNION ALL SELECT 1 FROM Purchase WHERE product=:id UNION ALL SELECT 1 FROM StockCount WHERE product=:id)") suspend fun used(id:String):Boolean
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

// Scope snapshots carry forward. Targets apply only in their exact month.
// An empty terminal is the snapshot marker, including explicitly empty scopes.
@Entity(primaryKeys=["product","month","scope","terminal"],foreignKeys=[
    ForeignKey(entity=Product::class,parentColumns=["id"],childColumns=["product"],onDelete=ForeignKey.CASCADE)])
data class TerminalPlan(val product:String,val month:String,val scope:Boolean,val terminal:String,val quantity:Long=0)
