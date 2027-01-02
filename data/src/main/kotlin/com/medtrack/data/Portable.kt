package com.medtrack.data

import android.database.Cursor
import androidx.room.withTransaction
import com.medtrack.database.*
import java.io.*
import java.security.*
import javax.crypto.*
import javax.crypto.spec.*
import java.time.*
import kotlinx.coroutines.flow.first

// Index-only Room migrations do not change the portable row layout.
private const val BACKUP_VERSION=20
private const val LIMIT=32*1024*1024
private val magic="MEDTRACK-5-01".toByteArray()
private val tables=listOf("app_settings","dashboard_widgets","DirectoryItem","Customer","Affiliation",
    "FieldDefinition","FieldValue","Product","SalesOption","SalesConfig","Sale","SourceChoice",
    "Voucher","Allocation","FinanceOption","Appearance","MonthlyGoal","ProductRate","BookEntry","Purchase","PerformanceRule","BusinessMode","ProductMode","Revision","StockProduct","StockLink","StockCount","PurchaseExclusion","TerminalPlan","FeeSwitch","FundingRule","CompanyCredit")
internal fun randomBytes(n:Int)=ByteArray(n).also {SecureRandom().nextBytes(it)}
internal fun derive(password:String,salt:ByteArray):ByteArray {
    val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
    return try {SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}
    finally {spec.clearPassword()}
}
fun InputStream.limited(max:Int):ByteArray {
    val buf=ByteArray(16384)
    val out=ByteArrayOutputStream()
    while(true) {
        val n=read(buf)
        if(n<0) return out.toByteArray()
        require(n<=max-out.size()) {"文件超过容量上限"}
        out.write(buf,0,n)
    }
}
private class Bounded:ByteArrayOutputStream() {
    override fun write(b:ByteArray,off:Int,len:Int) {
        require(len<=LIMIT-size()) {"备份内容超过 32 MB"}
        super.write(b,off,len)
    }
    override fun write(b:Int) {require(size()<LIMIT);super.write(b)}
    fun wipe() {buf.fill(0)}
}
private fun crypt(mode:Int,password:String,salt:ByteArray,iv:ByteArray):Cipher {
    val key=derive(password,salt)
    try {
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,iv))
            updateAAD(magic)
        }
    } finally {key.fill(0)}
}
private fun DataOutputStream.text(s:String) {
    val b=s.toByteArray()
    writeInt(b.size);write(b)
}
private fun DataInputStream.text():String {
    val n=readInt()
    require(n in 0..available())
    return ByteArray(n).also {readFully(it)}.decodeToString(throwOnInvalidSequence=true)
}
private fun payload(input:InputStream,password:String):ByteArray {
    val src=DataInputStream(input)
    require(ByteArray(magic.size).also {src.readFully(it)}.contentEquals(magic)) {"不是兼容的 MedTrack 备份"}
    val salt=ByteArray(16).also {src.readFully(it)}
    val iv=ByteArray(12).also {src.readFully(it)}
    val encoded=src.limited(LIMIT+16)
    require(encoded.size>=16) {"备份不完整"}
    return try {crypt(Cipher.DECRYPT_MODE,password,salt,iv).doFinal(encoded)}
    catch(_:GeneralSecurityException) {throw IllegalArgumentException("备份密码错误或文件已损坏")}
}

class Portable(private val db:MedTrackDatabase,private val dir:File) {
    private val sql get()=db.openHelper.writableDatabase
    private fun fields(table:String)=sql.query("SELECT * FROM `$table` LIMIT 0").use {it.columnNames.sorted()}
    private suspend fun snapshot(password:String,fingerprint:((String)->Unit)?=null):ByteArray {
        require(password.length>=8) {"备份密码至少 8 位"}
        val buf=Bounded()
        try {
            val out=DataOutputStream(buf)
            out.writeInt(BACKUP_VERSION);out.writeLong(System.currentTimeMillis());out.text(BuildConfig.BACKUP_APP_VERSION)
            val secrets=db.contacts().fields().filter {it.type==FieldType.SECRET}.map {it.id}.toSet()
            for(table in tables) {
                val names=fields(table)
                out.text(table);out.text(names.joinToString())
                sql.query("SELECT * FROM `$table`").use {c->
                    out.writeInt(c.count)
                    while(c.moveToNext()) {
                        for(name in names) {
                            val i=c.getColumnIndexOrThrow(name)
                            when(c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL->out.writeByte(0)
                                Cursor.FIELD_TYPE_INTEGER->{out.writeByte(1);out.writeLong(c.getLong(i))}
                                Cursor.FIELD_TYPE_STRING->{
                                    var v=c.getString(i)
                                    if(table=="FieldValue" && name=="value") {
                                        val field=c.getString(c.getColumnIndexOrThrow("fieldId"))
                                        if(field in secrets) v=Secrets.decrypt(v,c.getString(c.getColumnIndexOrThrow("customerId"))+":"+field)
                                    }
                                    out.writeByte(2);out.text(v)
                                }
                                else->error("不支持的字段类型")
                            }
                        }
                    }
                }
            }
            val receipts=db.finance().documents().filter {it.receipt.isNotEmpty()}
            out.writeInt(receipts.size)
            for(v in receipts) {
                require(v.receipt.matches(Regex("proof-[a-fA-F0-9-]+")))
                val f=File(dir,v.receipt)
                v.verifyProof(f)
                out.text(v.id);out.writeLong(v.bytes)
                f.inputStream().use {it.copyTo(out)}
            }
            val salt=randomBytes(16)
            val iv=randomBytes(12)
            val plain=buf.toByteArray()
            return try {
                fingerprint?.invoke(java.security.MessageDigest.getInstance("SHA-256").apply {update(plain,12,plain.size-12)}.digest().joinToString(""){"%02x".format(it)})
                magic+salt+iv+crypt(Cipher.ENCRYPT_MODE,password,salt,iv).doFinal(plain)}
            finally {plain.fill(0)}
        } finally {buf.wipe()}
    }
    suspend fun create(password:String,fingerprint:((String)->Unit)?=null)=db.withTransaction {snapshot(password,fingerprint)}
    private fun loadRows(src:DataInputStream,table:String,write:Boolean,version:Int,terminals:MutableMap<String,Int>) :Int {
        val names=fields(table).filterNot {version<20 && table=="BookEntry" && it=="adjustment" || version<17 && it=="sortOrder" || version<16 && table=="StockCount" && it in setOf("zeroSince","manual") || version<14 && table=="DirectoryItem" && it=="additionalHospitals" || version<13 && table=="Purchase" && it=="through" || version<12 && table=="PerformanceRule" && it=="paired" || version<11 && table=="Sale" && it=="pharmacyId" || version<10 && table=="Purchase" && it=="unified" || version<9 && table=="Purchase" && it=="restorable" || version<8 && table=="Sale" && it=="outlet" || version<7 && (table=="Product" && it=="glyph" || table=="Sale" && it in listOf("through","lockedPrice"))}
        require(src.text()==table && src.text()==names.joinToString()) {"备份数据结构不匹配"}
        val count=src.readInt()
        require(count in 0..1000000)
        val insert="INSERT INTO `$table` ("+names.joinToString { "`$it`" }+") VALUES ("+names.joinToString {"?"}+")"
        val secret=if(write && table=="FieldValue") sql.query("SELECT id FROM FieldDefinition WHERE type='SECRET'").use {c->
            buildSet {while(c.moveToNext()) add(c.getString(0))}
        } else emptySet<String>()
        repeat(count) {
            val row=Array<Any?>(names.size) {
                when(src.readUnsignedByte()) {0->null;1->src.readLong();2->src.text();else->error("数据类型无效")}
            }
            if(table=="DirectoryItem"){
                val kind=row[names.indexOf("kind")] as String
                terminals[kind]=(terminals[kind]?:0)+1
            }
            if(write) {
                fun cell(name:String)=row[names.indexOf(name)] as String
                if(table=="FieldValue" && cell("fieldId") in secret)
                    row[names.indexOf("value")]=Secrets.encrypt(cell("value"),cell("customerId")+":"+cell("fieldId"))
                if(table=="Voucher" && cell("receipt")!="") row[names.indexOf("receipt")]="proof-"+newId()
                sql.execSQL(insert,row)
            }
        }
        return count
    }
    private suspend fun unpack(bytes:ByteArray,files:MutableList<File>?):String {
        val src=DataInputStream(bytes.inputStream())
        val version=src.readInt()
        require(version in 5..BACKUP_VERSION) {"不支持的备份版本"}
        val time=Instant.ofEpochMilli(src.readLong()).atZone(ZoneId.systemDefault()).toLocalDateTime().withNano(0)
        val source=if(version>=17)src.text() else "旧版 · 格式 "+version
        val terminals=mutableMapOf<String,Int>()
        if(files!=null) tables.reversed().forEach {sql.execSQL("DELETE FROM `$it`")}
        val counts=tables.dropLast((if(version<19)3 else 0)+(if(version<18)1 else 0)+(if(version<16)1 else 0)+(if(version<15)3 else 0)+(if(version<14)2 else 0)+when(version){5->6;6->4;7->3;8->1;else->0}).associateWith {loadRows(src,it,files!=null,version,terminals)}
        val n=src.readInt()
        require(n in 0..counts.getValue("Voucher"))
        val vouchers=if(files!=null) db.finance().documents().filter {it.receipt!=""}.associateBy {it.id}.toMutableMap() else null
        repeat(n) {
            val key=src.text()
            val length=src.readLong()
            require(length in 1..src.available().toLong() && length<=20L*1024*1024)
            if(files==null) require(src.skipBytes(length.toInt())==length.toInt())
            else {
                val v=requireNotNull(vouchers?.remove(key))
                val f=File(dir,v.receipt)
                require(f.createNewFile())
                files.add(f)
                f.outputStream().use {out->
                    val buf=ByteArray(16384)
                    var left=length
                    while(left>0) {
                        val size=minOf(left,buf.size.toLong()).toInt()
                        src.readFully(buf,0,size);out.write(buf,0,size);left-=size
                    }
                    out.fd.sync()
                }
                v.verifyProof(f)
            }
        }
        require(src.available()==0 && vouchers.isNullOrEmpty()) {"备份附件不完整"}
        if(files!=null && version<11)linkLegacyPharmacies(sql)
        if(files!=null && version<12)activatePairedRules(sql)
        if(files!=null) verify()
        if(files==null)return buildString {
            appendLine("备份 "+source+" · "+time.toString().replace('T',' '))
            appendLine("备份数量  →  当前本机")
            val labels=linkedMapOf("HOSPITAL" to "医院","PHARMACY" to "药店","Customer" to "客户","Product" to "产品","Sale" to "销量行","Purchase" to "进货","BookEntry" to "兑现及转账","CompanyCredit" to "公司到账","StockCount" to "库存盘点","Voucher" to "单据","Allocation" to "抵扣","PerformanceRule" to "考核规则")
            for((key,label) in labels){
                val table=if(key=="HOSPITAL" || key=="PHARMACY")"DirectoryItem WHERE kind='$key'" else key
                val current=sql.query("SELECT COUNT(*) FROM $table").use {it.moveToFirst();it.getInt(0)}
                appendLine(label+" "+(counts[key]?:terminals[key]?:0)+"  →  "+current)
            }
            append("备份凭证 "+n)
        }
        return "$time\n公司到账 ${counts["CompanyCredit"]?:0} 笔 · 库存盘点 ${counts["StockCount"]?:0} 条 · 进货 ${counts["Purchase"]?:0} 笔 · 考核规则 ${counts["PerformanceRule"]?:0} 条\n兑现及转账 ${counts["BookEntry"]?:0} 笔\n客户 ${counts["Customer"]} · 产品 ${counts["Product"]} · 销量行 ${counts["Sale"]}\n单据 ${counts["Voucher"]} · 抵扣 ${counts["Allocation"]} · 凭证 $n"
    }
    private suspend fun verify() {
        for(table in listOf("Customer","Product","DirectoryItem")){
            sql.query("SELECT 1 FROM $table WHERE sortOrder IS NOT NULL AND (typeof(sortOrder)!='integer' OR sortOrder<=0) LIMIT 1").use {
                require(!it.moveToFirst()){"排序数据异常 · "+table}
            }
        }
        for(table in listOf("StockProduct","StockLink","StockCount","PurchaseExclusion")){
            sql.query("SELECT 1 FROM $table s LEFT JOIN Product p ON s.product=p.id WHERE p.id IS NULL LIMIT 1").use {require(!it.moveToFirst()){"库存产品不存在"}}
            if(table!="StockProduct")sql.query("SELECT 1 FROM $table s LEFT JOIN DirectoryItem d ON s.terminal=d.id WHERE d.id IS NULL OR d.kind NOT IN ('HOSPITAL','PHARMACY') LIMIT 1").use {require(!it.moveToFirst()){"库存终端无效"}}
        }
        sql.query("SELECT day,quantity,zeroSince,manual FROM StockCount").use {while(it.moveToNext()){
            require(it.isNull(2) || java.time.LocalDate.parse(it.getString(2))<java.time.LocalDate.parse(it.getString(0))){"无进货确认日期无效"}
            require(it.isNull(3) || it.getLong(3) in 0L..1L){"盘点模式无效"}
            require(java.time.LocalDate.parse(it.getString(0)).toString()==it.getString(0) && it.getLong(1) in 0..999999999999L){"盘点数据无效"}
        }}
        sql.query("SELECT 1 FROM DirectoryItem d LEFT JOIN DirectoryItem h ON h.id=d.parent WHERE d.kind='PHARMACY' AND d.parent!='' AND (h.id IS NULL OR h.kind!='HOSPITAL') LIMIT 1").use {require(!it.moveToFirst()) {"药店关联医院不存在"}}
        sql.query("SELECT 1 FROM Purchase p JOIN DirectoryItem d ON d.id=p.hospital WHERE d.kind NOT IN ('HOSPITAL','PHARMACY') LIMIT 1").use {require(!it.moveToFirst()) {"进货终端类型错误"}}
        sql.query("SELECT 1 FROM Sale s LEFT JOIN DirectoryItem d ON d.id=s.pharmacyId WHERE s.pharmacyId IS NOT NULL AND (d.id IS NULL OR d.kind!='PHARMACY' OR s.outlet IS NULL OR s.outlet='') LIMIT 1").use {require(!it.moveToFirst()) {"纯销药店关联错误"}}
        val hospitals=mutableSetOf<String>()
        sql.query("SELECT id FROM DirectoryItem WHERE kind='HOSPITAL'").use {c->while(c.moveToNext())hospitals.add(c.getString(0))}
        sql.query("SELECT additionalHospitals FROM DirectoryItem WHERE kind='PHARMACY' AND additionalHospitals IS NOT NULL").use {c->
            while(c.moveToNext())require(c.getString(0).lines().all {it in hospitals}) {"药店关联医院不存在"}
        }
        sql.query("SELECT start,channels,purchases FROM BusinessMode UNION ALL SELECT start,channels,purchases FROM ProductMode").use {c->while(c.moveToNext()){
            YearMonth.parse(c.getString(0))
            require(c.getInt(1) in 0..1 && c.getInt(2) in 0..1)
        }}
        sql.query("SELECT start,inside,outside,paired FROM PerformanceRule").use {c->while(c.moveToNext()){
            YearMonth.parse(c.getString(0))
            require(c.getInt(1) in 0..2 && c.getInt(2) in 0..2 && c.getInt(1)+c.getInt(2)<4)
            require(c.getInt(3)==0 || c.getInt(3)==1 && c.getInt(1)<2 && c.getInt(2)<2)
        }}
        sql.query("SELECT date,monthly,quantity,counted,unified,outlet,through FROM Purchase").use {c->while(c.moveToNext()){
            val date=LocalDate.parse(c.getString(0))
            if(!c.isNull(6)){
                val end=LocalDate.parse(c.getString(6))
                require(c.getInt(1)==0 && end>=date && date.toString().take(7)==end.toString().take(7))
            }
            require(c.getInt(1) in 0..1 && (c.getInt(1)==0 || date.dayOfMonth==1) &&
                c.getLong(2)>0 && c.getLong(2)%1000==0L && c.getInt(3) in 0..1 &&
                c.getInt(4) in 0..1 && (c.getInt(4)==0 || c.isNull(5)))
        }}
        sql.query("PRAGMA foreign_key_check").use {require(!it.moveToFirst()) {"数据关联异常"}}
        sql.query("SELECT month,price,inside,outside FROM FundingRule").use {c->while(c.moveToNext()){
            YearMonth.parse(c.getString(0));require(c.getLong(1) in 0..100000000L && c.getInt(2) in 0..1 && c.getInt(3) in 0..1)
        }}
        sql.query("SELECT day,cents FROM CompanyCredit").use {c->while(c.moveToNext()){LocalDate.parse(c.getString(0));require(c.getLong(1) in 1..100000000000000L)}}
        sql.query("SELECT date,cents,customer,recipient,adjustment FROM BookEntry").use {c->while(c.moveToNext()){
            LocalDate.parse(c.getString(0))
            if(c.getInt(4)==1)require(c.isNull(3) && c.getLong(1)!=0L && c.getLong(1)!=Long.MIN_VALUE)
            else require(c.getInt(4)==0 && c.getLong(1)>0 && c.getString(2)!=c.getString(3))
        }}
        sql.query("SELECT day,through,lockedPrice FROM Sale").use {c->while(c.moveToNext()){
            if(!c.isNull(1))require(LocalDate.parse(c.getString(0))<=LocalDate.parse(c.getString(1)) && c.getString(0).take(7)==c.getString(1).take(7))
            require(c.isNull(2)||c.getLong(2)>=0)
        }}
        val book=Ledger(db.finance().documents(),db.finance().links())
        for(v in book.docs) {
            require(v.cents>0 && book.left(v)>=0)
            LocalDate.parse(v.date);YearMonth.parse(v.month)
        }
        for(a in book.links.filter {it.cancelled==null}) {
            val p=book.byId.getValue(a.payment)
            val e=book.byId.getValue(a.expense)
            require(p.payment && !e.payment && p.customer==e.customer && p.valid && e.valid && a.cents>0)
        }
        book.overview()
        sql.query("SELECT month,day,quantity FROM Sale").use {c->while(c.moveToNext()) {
            YearMonth.parse(c.getString(0));if(!c.isNull(1)) LocalDate.parse(c.getString(1));require(c.getLong(2)>=0)
        }}
        sql.query("SELECT id FROM Customer UNION ALL SELECT id FROM Product").use {c->while(c.moveToNext())
            require(c.getString(0).matches(Regex("[A-Za-z0-9_-]{1,100}")))}
        sql.query("SELECT month,scope,terminal,quantity FROM TerminalPlan").use {c->while(c.moveToNext()){
            YearMonth.parse(c.getString(0))
            require(when(c.getLong(1)){
                1L->c.getLong(3)==0L
                0L->c.getString(2).isNotBlank() && c.getLong(3) in 1..1000000000000L
                else->false
            })
        }}
        sql.query("SELECT month,unit,quantity FROM MonthlyGoal").use {c->while(c.moveToNext()){
            YearMonth.parse(c.getString(0));require(c.getString(1).isNotBlank() && c.getLong(2)>0)
        }}
        sql.query("SELECT product,start,end,cents FROM ProductRate ORDER BY product,start").use {c->
            var previous:String?=null
            var last=LocalDate.MIN
            while(c.moveToNext()){
                val start=LocalDate.parse(c.getString(1))
                val end=LocalDate.parse(c.getString(2))
                require(start<=end && c.getLong(3)>=0 && (previous!=c.getString(0) || start>last))
                previous=c.getString(0);last=end
            }
        }
        db.contacts().fields()
        db.settingsDao().appearance()?.let {require(it.font in listOf(90,100,115,130))}
    }
    suspend fun clearBusiness() {
        db.withTransaction {
            tables.asReversed().filterNot {it in setOf("app_settings","Appearance")}.forEach {
                sql.execSQL("DELETE FROM `$it`")
            }
            sql.execSQL("UPDATE app_settings SET spaceName='我的业务空间'")
        }
        dir.listFiles().orEmpty().filter {it.isFile && it.name.matches(Regex("upgrade-(rollback-)?[a-fA-F0-9.-]+[.](mtb|tmp)|proof-[a-fA-F0-9-]+|recover-[a-fA-F0-9-]+[.]mtb"))}
            .forEach {check(it.delete()) {"记录已清空，部分附件未清除"}}
    }
    suspend fun audit()=db.withTransaction {
        verify()
        sql.query("PRAGMA quick_check").use {require(it.moveToFirst() && it.getString(0)=="ok")}
        val dao=db.sales()
        val sales=dao.lines().first().filter {it.counted}.map {it.sale}
        val rates=dao.rates().first()
        val entries=dao.entries().first()
        val missing=sales.count {it.earned(rates)==null}
        val active=dao.purchases().first().filter {it.counted}
        val overlap=active.groupBy {Triple(it.product,it.hospital,it.month)}.values.count {group->
            group.any {o->o.monthly && group.any {other->other.id!=o.id &&
                (o.unified || other.unified || o.outlet==other.outlet || o.outlet=="" && other.outlet!=null || other.outlet=="" && o.outlet!=null)}}
        }
        val saleGroups=sales.groupBy {it.product}
        val bookGroups=entries.groupBy {it.product}
        for(product in saleGroups.keys+bookGroups.keys){
            val rows=saleGroups[product].orEmpty()
            val bills=bookGroups[product].orEmpty()
            val balances=positions(product,rows,rates,bills).values
            val due=rows.sumOf {(it.earned(rates)?:0L).toBigInteger()}
            val paid=bills.filter {it.recipient==null}.sumOf {it.cents.toBigInteger()}
            require(balances.sumOf {it.moved.toBigInteger()}.signum()==0 &&
                balances.sumOf {it.left.toBigInteger()}==due-paid) {"结算或转账余额不一致"}
        }
        val receipts=db.finance().documents().filter {it.receipt!=""}
        receipts.forEach {it.verifyProof(File(dir,it.receipt))}
        sql.query("SELECT customerId,fieldId,value FROM FieldValue JOIN FieldDefinition ON fieldId=id WHERE type='SECRET'").use {c->
            while(c.moveToNext()) Secrets.decrypt(c.getString(2),c.getString(0)+":"+c.getString(1))
            "已核对 ${sales.size} 条有效销量和 ${entries.size} 笔账款。缺少结算价 $missing 条，来源重叠 $overlap 组。\n数据库、外键、金额及日期检查通过。已核验 ${receipts.size} 份凭证和 ${c.count} 个敏感值。"
        }
    }
    suspend fun preview(input:InputStream,password:String):String {
        val bytes=payload(input,password)
        return try {db.withTransaction {
            unpack(bytes,null)
        }} finally {bytes.fill(0)}
    }
    suspend fun restore(input:InputStream,password:String,point:File)=kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
        val bytes=payload(input,password)
        val files=mutableListOf<File>()
        try {
            db.withTransaction {
                require(point.createNewFile()) {"恢复点已存在"}
                try {point.outputStream().use {it.write(snapshot(password));it.fd.sync()}}
                catch(e:Exception) {point.delete();throw e}
                unpack(bytes,files)
            }
        } catch(e:Exception) {
            files.forEach {it.delete()}
            throw e
        } finally {bytes.fill(0)}
    }
}
