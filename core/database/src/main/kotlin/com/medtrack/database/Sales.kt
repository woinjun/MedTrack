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
    val created:Long=System.currentTimeMillis(),
    @ColumnInfo(defaultValue="0") val adjustment:Boolean=false)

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

// Keep the active-source predicate identical for reports, transfers and exported detail.
private const val COUNTED = "s.voided=0 AND (s.day IS NULL) = (SELECT monthly FROM SourceChoice WHERE bucket=s.bucket ORDER BY seq DESC LIMIT 1)"
private const val SALES_ORDER = " ORDER BY s.month DESC, s.day DESC, s.created DESC"
data class ProductVolume(val product:String,val hospital:Long,val shop:Long)
data class RecordCounts(val sales:Int=0,val orders:Int=0,val entries:Int=0,val transfers:Int=0)

@Dao
interface SalesDao {
    @Query("SELECT s.* FROM Sale s WHERE s.product=:product AND "+COUNTED+SALES_ORDER)
    fun countedSales(product:String):Flow<List<Sale>>
    @Query("SELECT * FROM Purchase WHERE product=:product ORDER BY date DESC,created DESC")
    fun productOrders(product:String):Flow<List<Purchase>>
    @Query("SELECT * FROM BookEntry WHERE product=:product ORDER BY date DESC,created DESC")
    fun productBills(product:String):Flow<List<BookEntry>>
    @Query("SELECT s.* FROM Sale s WHERE s.product=:product AND s.customer=:customer AND "+COUNTED)
    suspend fun doctorSales(product:String,customer:String):List<Sale>
    @Query("SELECT * FROM BookEntry WHERE product=:product AND (customer=:customer OR recipient=:customer)")
    suspend fun doctorBills(product:String,customer:String):List<BookEntry>
    @Query("SELECT EXISTS(SELECT 1 FROM BookEntry WHERE customer=:customer AND product=:product AND date=:day AND cents=:cents AND adjustment=0 AND recipient IS NULL)")
    suspend fun duplicatePayment(customer:String,product:String,day:String,cents:Long):Boolean
    @Query("SELECT method FROM BookEntry WHERE adjustment=0 AND recipient IS NULL GROUP BY method ORDER BY MAX(date || printf('%020d',created)) DESC")
    suspend fun paymentMethods():List<String>
    @Query("SELECT (SELECT COUNT(*) FROM Sale s WHERE "+COUNTED+") AS sales, "+
        "(SELECT COUNT(*) FROM Purchase WHERE counted=1) AS orders, "+
        "(SELECT COUNT(*) FROM BookEntry) AS entries, "+
        "(SELECT COUNT(*) FROM BookEntry WHERE recipient IS NOT NULL) AS transfers")
    fun recordCounts():Flow<RecordCounts>
    @Query("SELECT s.product, "+
        "SUM(CASE WHEN s.outlet IS NULL AND s.channel!='default-5' THEN s.quantity ELSE 0 END) AS hospital, "+
        "SUM(CASE WHEN s.outlet IS NOT NULL OR s.channel='default-5' THEN s.quantity ELSE 0 END) AS shop "+
        "FROM Sale s WHERE s.month=:month AND "+COUNTED+" GROUP BY s.product")
    fun productVolumes(month:String):Flow<List<ProductVolume>>

    @Query("SELECT * FROM ProductMode ORDER BY start") fun productModes():Flow<List<ProductMode>>
    @Upsert suspend fun save(mode:ProductMode)
    @Insert suspend fun revise(value:Revision)
    @Query("SELECT * FROM Revision WHERE record=:id ORDER BY seq DESC") fun revisions(id:String):Flow<List<Revision>>
    @Query("SELECT * FROM Revision WHERE product=:product ORDER BY seq DESC") fun changes(product:String):Flow<List<Revision>>
    @Query("SELECT * FROM Sale WHERE id=:id AND voided=0") suspend fun sale(id:String):Sale?
    @Query("SELECT * FROM Purchase WHERE id=:id") suspend fun purchase(id:String):Purchase?
    @Query("SELECT s.*, ("+COUNTED+") AS counted FROM Sale s WHERE s.customer IN (:people) OR s.pharmacyId IN (:sites) OR (s.hospital IN (:sites) AND s.outlet IS NULL AND s.channel!='default-5') ORDER BY s.id")
    suspend fun linkedSales(people:List<String>,sites:List<String>):List<SalesLine>
    @Query("SELECT * FROM BookEntry WHERE customer IN (:people) OR recipient IN (:people) ORDER BY id")
    suspend fun linkedBills(people:List<String>):List<BookEntry>
    @Query("SELECT * FROM Purchase WHERE hospital IN (:sites) ORDER BY id")
    suspend fun linkedOrders(sites:List<String>):List<Purchase>
    @Delete suspend fun removeSales(rows:List<Sale>)
    @Delete suspend fun removeBills(rows:List<BookEntry>)
    @Delete suspend fun removeOrders(rows:List<Purchase>)
    @Delete suspend fun removeSale(row:Sale)
    @Delete suspend fun removeEntry(row:BookEntry)
    @Delete suspend fun removeOrder(row:Purchase)

    @Query("SELECT * FROM BusinessMode ORDER BY start") fun modes():Flow<List<BusinessMode>>
    @Upsert suspend fun save(mode:BusinessMode)
    @Query("SELECT * FROM TerminalPlan") fun plans():Flow<List<TerminalPlan>>
    @Query("SELECT * FROM TerminalPlan WHERE product=:product AND month=:month")
    suspend fun monthPlan(product:String,month:String):List<TerminalPlan>
    @Delete suspend fun removePlan(rows:List<TerminalPlan>)
    @Query("SELECT quantity FROM MonthlyGoal WHERE month=:month AND unit=:unit")
    suspend fun goalValue(month:String,unit:String):Long?
    @Query("SELECT * FROM PerformanceRule WHERE product=:product AND start=:month")
    suspend fun exactRule(product:String,month:String):PerformanceRule?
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
    @Query("SELECT s.*, ("+COUNTED+") AS counted FROM Sale s"+SALES_ORDER)
    fun lines():Flow<List<SalesLine>>
    @Query("SELECT s.*, ("+COUNTED+") AS counted FROM Sale s WHERE s.month BETWEEN :from AND :to"+SALES_ORDER)
    suspend fun salesExport(from:String,to:String):List<SalesLine>
    @Query("SELECT * FROM Purchase WHERE date BETWEEN :from AND :to ORDER BY date DESC,created DESC")
    suspend fun purchaseExport(from:String,to:String):List<Purchase>
    @Query("SELECT * FROM BookEntry WHERE date BETWEEN :from AND :to AND adjustment=0 AND (recipient IS NULL)=:payment ORDER BY date DESC,created DESC")
    suspend fun entryExport(from:String,to:String,payment:Boolean):List<BookEntry>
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
