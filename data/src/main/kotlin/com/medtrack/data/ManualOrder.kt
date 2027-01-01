package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.flow.first

enum class OrderList { PRODUCTS, HOSPITALS, PHARMACIES, CUSTOMERS }

// Only exchange the slots that were visible at drag start, including when filtered by department.
fun reorderedSlots(all:List<String>,before:List<String>,after:List<String>):List<String>{
    val ids=before.toSet()
    require(ids.size==before.size && after.size==before.size && after.toSet()==ids)
    require(all.filter {it in ids}==before) {"列表已变化，请重试"}
    val iterator=after.iterator()
    return all.map {if(it in ids)iterator.next() else it}
}

suspend fun MedTrackDatabase.saveOrder(kind:OrderList,before:List<String>,after:List<String>)=withTransaction {
    val contacts=contacts()
    val sales=sales()
    if(before==after)return@withTransaction
    val ranks=when(kind){
        OrderList.PRODUCTS->sales.products().first().associate {it.id to it.sortOrder}
        OrderList.CUSTOMERS->{
            val people=contacts.customers().first()
            val hospital=people.first {it.id==before.first()}.hospital
            people.filter {it.hospital==hospital}.associate {it.id to it.sortOrder}
        }
        else->{
            val k=if(kind==OrderList.HOSPITALS)Kind.HOSPITAL else Kind.PHARMACY
            contacts.directory().first().filter {it.kind==k}.associate {it.id to it.sortOrder}
        }
    }
    reorderedSlots(ranks.keys.toList(),before,after).forEachIndexed {i,id->
        val rank=i+1L
        if(ranks[id]==rank)return@forEachIndexed
        when(kind){
            OrderList.PRODUCTS->sales.rankProduct(id,rank)
            OrderList.CUSTOMERS->contacts.rankCustomer(id,rank)
            else->contacts.rankTerminal(id,rank)
        }
    }
}
