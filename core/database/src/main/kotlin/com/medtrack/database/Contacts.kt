package com.medtrack.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

fun newId() = UUID.randomUUID().toString()
enum class Kind { HOSPITAL, DEPARTMENT, TITLE, PHARMACY }
@Entity(indices = [Index(value=["kind","parent","name"], unique=true)])
data class DirectoryItem(@PrimaryKey val id:String = newId(), val kind:Kind, val parent:String = "",
    val name:String, val active:Boolean = true,val additionalHospitals:String?=null,val sortOrder:Long?=null)

val DirectoryItem.hospitalIds:List<String> get()=(listOf(parent)+additionalHospitals.orEmpty().lines()).filter {it.isNotBlank()}.distinct()

@Entity(indices=[Index("name"),Index("phone"),Index("hospital"),Index("department"),Index("title")],
    foreignKeys=[
        ForeignKey(entity=DirectoryItem::class,parentColumns=["id"],childColumns=["hospital"]),
        ForeignKey(entity=DirectoryItem::class,parentColumns=["id"],childColumns=["department"]),
        ForeignKey(entity=DirectoryItem::class,parentColumns=["id"],childColumns=["title"])])
data class Customer(@PrimaryKey val id:String=newId(), val name:String="", val phone:String="",
    val hospital:String?=null, val department:String?=null, val title:String?=null,
    val note:String="", val archived:Boolean=false, val created:Long=System.currentTimeMillis(),
    val modified:Long=created,val sortOrder:Long?=null)

@Entity(indices=[Index("customerId")], foreignKeys=[
    ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customerId"],onDelete=ForeignKey.CASCADE)])
data class Affiliation(@PrimaryKey val id:String=newId(), val customerId:String, val hospital:String,
    val department:String?, val since:Long, val until:Long?=null, val snapshot:String)

enum class FieldType(val label:String) {
    LINE("单行文本"), TEXT("多行文本"), INTEGER("整数"), DECIMAL("小数"), DATE("日期"),
    PHONE("手机号"), SINGLE("单选"), MULTIPLE("多选"), SECRET("敏感信息")
}

@Entity(indices=[Index(value=["name"],unique=true)])
data class FieldDefinition(@PrimaryKey val id:String=newId(), val name:String="", val type:FieldType=FieldType.LINE,
    val options:String="", val required:Boolean=false, val visible:Boolean=true, val position:Int=0)

@Entity(primaryKeys=["customerId","fieldId"],indices=[Index("fieldId")],foreignKeys=[
    ForeignKey(entity=Customer::class,parentColumns=["id"],childColumns=["customerId"],onDelete=ForeignKey.CASCADE),
    ForeignKey(entity=FieldDefinition::class,parentColumns=["id"],childColumns=["fieldId"])])
data class FieldValue(val customerId:String,val fieldId:String,val value:String)

@Dao
interface ContactDao {
    @Query("SELECT COALESCE(MAX(sortOrder),0)+1 FROM Customer WHERE hospital=:hospital")
    suspend fun nextCustomer(hospital:String):Long
    @Query("SELECT COALESCE(MAX(sortOrder),0)+1 FROM DirectoryItem WHERE kind=:kind")
    suspend fun nextTerminal(kind:Kind):Long
    @Query("UPDATE Customer SET sortOrder=:rank WHERE id=:id")
    suspend fun rankCustomer(id:String,rank:Long)
    @Query("UPDATE DirectoryItem SET sortOrder=:rank WHERE id=:id")
    suspend fun rankTerminal(id:String,rank:Long)
    @Query("SELECT c.* FROM Customer c LEFT JOIN DirectoryItem h ON h.id=c.hospital ORDER BY h.active DESC,h.sortOrder,h.name,h.id,c.sortOrder,c.name,c.id") fun customers():Flow<List<Customer>>
    @Query("SELECT * FROM Customer WHERE id=:id") suspend fun customer(id:String):Customer?
    @Query("SELECT * FROM DirectoryItem ORDER BY sortOrder,name,id") fun directory():Flow<List<DirectoryItem>>
    @Query("SELECT * FROM FieldDefinition ORDER BY position,name") fun definitions():Flow<List<FieldDefinition>>
    @Query("SELECT * FROM FieldValue WHERE customerId=:id") fun values(id:String):Flow<List<FieldValue>>
    @Query("SELECT * FROM FieldValue WHERE customerId=:id") suspend fun storedValues(id:String):List<FieldValue>
    @Query("SELECT * FROM Affiliation WHERE customerId=:id ORDER BY since DESC") fun history(id:String):Flow<List<Affiliation>>
    @Query("SELECT * FROM DirectoryItem WHERE id=:id") suspend fun item(id:String):DirectoryItem?
    @Query("SELECT * FROM DirectoryItem WHERE kind=:kind AND name=:name LIMIT 1") suspend fun byName(kind:Kind,name:String):DirectoryItem?
    @Query("SELECT * FROM FieldDefinition ORDER BY position,name") suspend fun fields():List<FieldDefinition>
    @Query("SELECT COUNT(*) FROM FieldValue WHERE fieldId=:id") suspend fun uses(id:String):Int
    @Query("SELECT COUNT(*) FROM Customer WHERE archived=0 AND id!=:id AND (name=:name OR (:phone!='' AND phone=:phone))")
    suspend fun duplicates(id:String,name:String,phone:String):Int
    @Upsert suspend fun save(item:DirectoryItem)
    @Upsert suspend fun save(field:FieldDefinition)
    @Upsert suspend fun save(person:Customer)
    @Upsert suspend fun save(value:FieldValue)
    @Insert suspend fun insert(row:Affiliation)
    @Query("UPDATE Affiliation SET until=:at WHERE customerId=:id AND until IS NULL")
    suspend fun closeHistory(id:String,at:Long)
    @Query("DELETE FROM FieldValue WHERE customerId=:id AND fieldId=:field")
    suspend fun clear(id:String,field:String)
    @Delete suspend fun remove(person:Customer)
    @Delete suspend fun remove(field:FieldDefinition)
}
