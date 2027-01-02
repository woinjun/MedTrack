package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.flow.first

// Check the displayed snapshot inside the write transaction. A stale form cannot overwrite a newer change.
private suspend fun SalesRepository.describe(value:Any):String {
    val contacts=db.contacts()
    suspend fun name(id:String)=contacts.customer(id)?.name?:"历史客户"
    return when(value){
        is Sale->listOfNotNull(value.day?:value.month,value.through,name(value.customer),value.hospitalName,value.departmentName,
            value.outlet,amount(value.quantity)+value.unit,value.lockedPrice?.let {"单价 ¥"+amount(it,2)},value.note)
        is Purchase->listOfNotNull(if(value.monthly)value.month else value.date,value.through,contacts.item(value.hospital)?.name,
            amount(value.quantity)+db.sales().product(value.product)?.unit.orEmpty(),value.note)
        is BookEntry->listOfNotNull(value.date,name(value.customer),value.recipient?.let {"转给 "+name(it)},value.method,
            "¥"+amount(value.cents,2),value.note)
        else->error("不支持的记录")
    }.filter {it.isNotBlank()}.joinToString(" · ")
}

private suspend fun SalesRepository.logChange(id:String,product:String,created:Long,label:String,old:Any,next:Any?){
    db.sales().revise(Revision(record=id,product=product,created=created,label=label,before=describe(old),
        after=next?.let {describe(it)},original=old.toString()))
}

private const val stale="记录已更新，请返回重新打开"
suspend fun SalesRepository.changeEntry(old:BookEntry,next:BookEntry?)=db.withTransaction {
    val dao=db.sales()
    require(!old.adjustment)
    require(dao.entry(old.id)==old){stale}
    val edited=next?.copy(id=old.id,created=old.created)
    dao.removeEntry(old)
    if(edited!=null){
        require(edited.product==old.product && (edited.recipient==null)==(old.recipient==null))
        post(edited)
    }
    logChange(old.id,old.product,old.created,if(old.recipient==null)"兑现" else "转账",old,edited)
}

suspend fun SalesRepository.changeOrder(old:Purchase,next:Purchase?,decision:Pair<String,Boolean>?=null)=db.withTransaction {
    val dao=db.sales()
    require(dao.purchase(old.id)==old){stale}
    dao.removeOrder(old)
    if(next!=null){
        require(next.product==old.product)
        val edited=next.copy(id=old.id,created=old.created)
        if(!old.counted || (old.date==edited.date && old.hospital==edited.hospital && old.monthly==edited.monthly && old.through==edited.through)){
            require(edited.quantity in 1000L..1000000000000L && edited.quantity%1000L==0L)
            require(old.counted || (old.date==edited.date && old.hospital==edited.hospital && old.monthly==edited.monthly && old.through==edited.through)) {"留档记录仅可修改数量与备注"}
            dao.save(old.copy(quantity=edited.quantity,note=edited.note))
        }else buy(edited,decision?.first,decision?.second?:true)
    }
    logChange(old.id,old.product,old.created,"进货",old,dao.purchase(old.id))
}

suspend fun SalesRepository.changeSale(old:Sale,input:SaleInput?,accepted:Set<String> = emptySet())=db.withTransaction {
    val dao=db.sales()
    require(dao.sale(old.id)==old && dao.choice(old.bucket)?.monthly==(old.day==null)){stale}
    var edited:Sale?=null
    if(input==null)dao.removeSale(old)
    else {
        require(input.product==old.product && input.quantity>0)
        val sameDate=input.date==(old.day?:old.month) && input.monthly==(old.day==null) && input.through==old.through
        val sameChannel=old.pharmacyId==input.pharmacyId && (old.pharmacyId!=null || old.shop==input.outlet)
        if(sameDate && sameChannel && old.customer==input.customer){
            edited=old.copy(quantity=input.quantity,note=input.note)
            require((edited.earned(dao.prices(old.product))?:0)<=100000000000000L) {"兑现金额过大"}
            dao.updateSale(edited)
        }else{
            require(input.split.values.count {it>0}<=1) {"修改单条记录时请选择一个归属，其他归属请分笔录入"}
            require(input.batch!=old.batch && !dao.submitted(input.batch)){stale}
            dao.removeSale(old)
            val retain=sameDate && old.lockedPrice!=null
            recordRange(listOf(input.copy(requirePrice=!retain)),accepted)
            val inserted=dao.lines().first().single {it.sale.batch==input.batch}.sale
            edited=inserted.copy(id=old.id,created=old.created,lockedPrice=if(retain)old.lockedPrice else inserted.lockedPrice)
            require((edited.earned(dao.prices(old.product))?:0)<=100000000000000L) {"兑现金额过大"}
            dao.removeSale(inserted)
            dao.add(edited)
        }
    }
    logChange(old.id,old.product,old.created,"纯销",old,edited)
}
