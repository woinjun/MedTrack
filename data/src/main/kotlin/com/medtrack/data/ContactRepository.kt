package com.medtrack.data

import kotlinx.coroutines.flow.first

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.withTransaction
import com.medtrack.database.*
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

internal object Secrets {
    private const val alias = "medtrack.customer.v1"
    private fun key(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build())
        }.generateKey()
    }
    fun encrypt(text:String,aad:String):String {
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE,key(true))
        c.updateAAD(aad.toByteArray())
        return "v1."+Base64.encodeToString(c.iv+c.doFinal(text.toByteArray()),Base64.NO_WRAP)
    }
    fun decrypt(row:FieldValue):String {
        return decrypt(row.value,row.customerId+":"+row.fieldId)
    }
    fun decrypt(value:String,aad:String):String {
        check(value.startsWith("v1."))
        val bytes=Base64.decode(value.drop(3),Base64.NO_WRAP)
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,bytes,0,12))
        c.updateAAD(aad.toByteArray())
        return c.doFinal(bytes,12,bytes.size-12).decodeToString()
    }
}

class DuplicateContact:Exception()

@Singleton
class ContactRepository @Inject constructor(private val db:MedTrackDatabase) {
    private val dao=db.contacts()
    val people=dao.customers()
    val directory=dao.directory()
    val definitions=dao.definitions()
    fun history(id:String)=dao.history(id)
    fun values(id:String)=dao.values(id)
    suspend fun reveal(row:FieldValue)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Secrets.decrypt(row) }

    // Preview and commit use the same snapshot rules. An intervening change requires a new preview.
    suspend fun batch(raw:String,approved:ContactBatch?=null):ContactBatch=db.withTransaction {
        val lines=raw.lineSequence().withIndex().filter {it.value.isNotBlank()}.take(5002).toList()
        require(lines.size in 1..5001) {"请输入 1 至 5000 行客户资料"}
        val dir=directory.first().associateBy {it.id}
        val existing=people.first()
        val names=existing.mapTo(hashSetOf()){it.name}
        val keys=existing.mapTo(hashSetOf()){Triple(it.name,dir[it.hospital]?.name,dir[it.department]?.name.orEmpty())}
        val phones=existing.map {it.phone}.filter {it.isNotBlank()}.toHashSet()
        val rows=mutableListOf<List<String>>()
        val skipped=mutableListOf<String>()
        var sameNames=0
        val parser=ContactParsing(dir.values,contactCells(lines.first().value))
        val drafts=mutableListOf<ContactDraft>()
        for((i,line) in lines){
            if(i==lines.first().index && parser.header)continue
            val row=parser.parse(contactCells(line))
            val (name,hospital,department)=row
            val number=row[4]
            val key=Triple(name,hospital,department)
            val why=when {
                name.isBlank() || hospital.isBlank()->"缺姓名或医院，请用逗号、空格或制表符分列"
                number.isNotEmpty() && !phone(number)->"手机号格式有误"
                number in phones->"手机号已存在"
                key in keys->"同医院、同科室已有同名客户"
                else->null
            }
            drafts.add(ContactDraft(row,why))
            if(why!=null){skipped.add("第 ${i+1} 行  $name · $why");continue}
            if(!names.add(name))sameNames++
            keys.add(key)
            if(number.isNotBlank())phones.add(number)
            rows.add(row)
        }
        require(lines.size-(if(parser.header)1 else 0) in 1..5000) {"请在表头下填写 1 至 5000 位客户"}
        val result=ContactBatch(rows,skipped,sameNames,drafts)
        if(approved!=null){
            require(result==approved) {"名单或档案已变化，请重新预览"}
            val dictionary=dir.values.associateBy {Triple(it.kind,it.parent,it.name)}.toMutableMap()
            suspend fun resolve(kind:Kind,name:String,parent:String=""):String? {
                if(name.isBlank())return null
                val k=Triple(kind,parent,name)
                val item=dictionary[k]?:DirectoryItem(kind=kind,parent=parent,name=name).also {saveItem(it);dictionary[k]=it}
                require(item.active) {"「$name」已停用"}
                return item.id
            }
            for(row in rows){
                val h=requireNotNull(resolve(Kind.HOSPITAL,row[1]))
                save(Customer(name=row[0],hospital=h,department=resolve(Kind.DEPARTMENT,row[2],h),
                    title=resolve(Kind.TITLE,row[3]),phone=row[4],note=row[5]),emptyMap(),true)
            }
        }
        result
    }

    suspend fun saveItem(item:DirectoryItem,inventoryChanges:Map<String,Boolean> = emptyMap())=db.withTransaction {
        require(item.kind!=Kind.PHARMACY || !isPharmacyHeader(item.name)) {"请填写实际药店名称，不能使用表头"}
        require(item.name.isNotBlank()) { "请填写名称" }
        if(item.kind==Kind.DEPARTMENT) require(dao.item(item.parent)?.kind==Kind.HOSPITAL) { "请选择所属医院" }
        if(item.kind==Kind.HOSPITAL || item.kind==Kind.PHARMACY){
            if(item.kind==Kind.HOSPITAL)require(item.parent.isEmpty()) {"医院不能隶属其他终端"}
            else if(item.active || item.parent.isNotEmpty()){
                val oldLinks=dao.item(item.id)?.hospitalIds.orEmpty()
                require(item.parent.isNotBlank() && item.hospitalIds.all {id->
                    val hospital=dao.item(id)
                    hospital?.kind==Kind.HOSPITAL && (hospital.active || id in oldLinks)
                }) {"请选择关联医院"}
            }
            val conflict=dao.byName(item.kind,item.name.trim())
            require(conflict==null || conflict.id==item.id) {if(conflict?.active==false)"同名终端已停用，请恢复使用" else "已有同名终端"}
        }
        val old=dao.item(item.id)
        require(old==null || old.kind==item.kind && (item.kind==Kind.PHARMACY || old.parent==item.parent)) { "不能更换字典归属" }
        val rank=if(old==null && item.kind in setOf(Kind.HOSPITAL,Kind.PHARMACY))dao.nextTerminal(item.kind) else old?.sortOrder
        dao.save(item.copy(name=item.name.trim(),sortOrder=rank))
        inventoryChanges.forEach {(product,selected)->
            require(item.kind==Kind.HOSPITAL || item.kind==Kind.PHARMACY)
            if(selected)db.stock().link(listOf(StockLink(product,item.id))) else db.stock().remove(item.id,product)
        }
    }
    suspend fun field(f:FieldDefinition)=db.withTransaction {
        require(f.name.isNotBlank()) { "请填写字段名称" }
        require(f.visible || !f.required) { "隐藏字段不能设为必填" }
        val old=dao.fields().find { it.id==f.id }
        val options=if(f.type in listOf(FieldType.SINGLE,FieldType.MULTIPLE)) {
            f.options.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().also {
                require(it.isNotEmpty()) { "至少填写一个选项" }
            }.joinToString("\n")
        } else ""
        if(old!=null && dao.uses(f.id)>0) require(old.type==f.type && old.options==options) { "已有客户使用，不能改变类型或选项" }
        dao.save(f.copy(name=f.name.trim(),options=options))
    }
    suspend fun deleteField(f:FieldDefinition)=db.withTransaction {
        require(dao.uses(f.id)==0) { "已有客户使用，请改为隐藏" }
        dao.remove(f)
    }
    suspend fun removeProfile(c:Customer)=db.withTransaction {
        val current=requireNotNull(dao.customer(c.id))
        require(!current.archived) {"这位客户已删除"}
        if(db.finance().used(c.id) || db.sales().hasSales(c.id) || db.sales().inBook(c.id)){
            dao.save(current.copy(archived=true,modified=System.currentTimeMillis()))
        }else dao.remove(current)
    }

    suspend fun archive(c:Customer)=db.withTransaction {
        val current=requireNotNull(dao.customer(c.id))
        dao.save(current.copy(archived=!current.archived,modified=System.currentTimeMillis()))
    }
    suspend fun delete(c:Customer)=db.withTransaction {
        require(!db.finance().used(c.id)) { "已有费用或付款记录，请保留档案" }
        require(!db.sales().hasSales(c.id) && !db.sales().inBook(c.id)) { "客户已有销量记录，请保留归档" }
        require(dao.customer(c.id)?.archived==true) { "请先归档" }
        dao.remove(c)
    }

    suspend fun saveNamed(person:Customer,hospital:String,department:String,title:String,values:Map<String,String>,confirm:Boolean)=db.withTransaction {
        val items=directory.first().toMutableList()
        suspend fun resolve(kind:Kind,text:String,parent:String=""):String? {
            val name=text.trim().ifBlank {return null}
            val old=items.find {it.kind==kind && it.name==name && it.parent==parent}
            if(old!=null){require(old.active) {"该名称已停用"};return old.id}
            val item=DirectoryItem(kind=kind,name=name,parent=parent)
            saveItem(item)
            return item.id
        }
        val h=requireNotNull(resolve(Kind.HOSPITAL,hospital)) {"请填写医院"}
        save(person.copy(hospital=h,department=resolve(Kind.DEPARTMENT,department,h),title=resolve(Kind.TITLE,title)),values,confirm)
    }
    suspend fun save(input:Customer,changes:Map<String,String>,confirmed:Boolean)=db.withTransaction {
        val old=dao.customer(input.id)
        val now=System.currentTimeMillis()
        val c=input.copy(name=input.name.trim(),phone=input.phone.replace(Regex("[ -]"),""),modified=now,created=old?.created?:now)
        require(c.name.isNotEmpty()) { "请填写姓名" }
        require(c.phone.isEmpty() || phone(c.phone)) { "请检查手机号" }
        val h=c.hospital?.let { dao.item(it) }
        val d=c.department?.let { dao.item(it) }
        val t=c.title?.let { dao.item(it) }
        require(h?.kind==Kind.HOSPITAL && (h.active || old?.hospital==h.id)) { "请选择启用的医院" }
        require(c.department==null || d?.kind==Kind.DEPARTMENT && d.parent==h.id && (d.active || old?.department==d.id)) { "科室与医院不匹配" }
        require(c.title==null || t?.kind==Kind.TITLE && (t.active || old?.title==t.id)) { "请选择有效职称" }
        if(!confirmed && (old?.name!=c.name || old.phone!=c.phone) && dao.duplicates(c.id,c.name,c.phone)>0) throw DuplicateContact()
        dao.save(c.copy(sortOrder=if(old?.hospital!=h.id)dao.nextCustomer(h.id) else old.sortOrder))
        if(old?.hospital!=c.hospital || old?.department!=c.department) {
            dao.closeHistory(c.id,now)
            dao.insert(Affiliation(customerId=c.id,hospital=h.id,department=d?.id,since=now,snapshot=listOfNotNull(h.name,d?.name).joinToString(" · ")))
        }
        val existing=dao.storedValues(c.id).associateBy { it.fieldId }
        for(f in dao.fields().filter { it.visible }) {
            val v=changes[f.id]?.trim()
            if(v==null && existing.containsKey(f.id)) continue
            if(v.isNullOrEmpty()) {
                require(!f.required) { "请填写「${f.name}」" }
                dao.clear(c.id,f.id)
                continue
            }
            val valid=when(f.type) {
                FieldType.INTEGER -> v.toLongOrNull()!=null
                FieldType.DECIMAL -> v.toBigDecimalOrNull()!=null
                FieldType.DATE -> runCatching { LocalDate.parse(v) }.isSuccess
                FieldType.PHONE -> phone(v)
                FieldType.SINGLE -> v in f.options.lines()
                FieldType.MULTIPLE -> v.lines().all { it in f.options.lines() }
                FieldType.LINE -> !v.contains('\n')
                else -> true
            }
            require(valid) { "请检查「${f.name}」格式" }
            val stored=if(f.type==FieldType.SECRET) Secrets.encrypt(v,c.id+":"+f.id) else v
            dao.save(FieldValue(c.id,f.id,stored))
        }
    }
    private fun phone(value:String)=Regex("[+]?\\d{6,15}").matches(value)
}
