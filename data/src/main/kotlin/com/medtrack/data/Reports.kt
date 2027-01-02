package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

/** Each emission owns a single product. Never pair new selection metadata with the old ledger. */
class ProductRecords(val product:String,val sales:List<Sale> = emptyList(),
    val orders:List<Purchase> = emptyList(),val bills:List<BookEntry> = emptyList())

fun SalesRepository.records(product:String):Flow<ProductRecords> {
    if(product.isEmpty())return flowOf(ProductRecords(product))
    val dao=db.sales()
    return combine(dao.countedSales(product).distinctUntilChanged(),dao.productOrders(product).distinctUntilChanged(),
        dao.productBills(product).distinctUntilChanged()){sales,orders,bills->
        ProductRecords(product,sales,orders,bills)
    }.flowOn(Dispatchers.Default)
}

fun SalesRepository.catalog(month:String)=db.sales().productVolumes(month)
    .map {list->list.associateBy {it.product}}.flowOn(Dispatchers.Default)

suspend fun SalesRepository.statementEvents(customer:String,product:String)=db.withTransaction {
    val dao=db.sales()
    ledger(customer,product,dao.doctorSales(product,customer),dao.prices(product),dao.doctorBills(product,customer))
}

// Only invoked from the all-products sheet. Release each product's rows before reading the next.
suspend fun SalesRepository.companyTotal(id:String,accounts:Accounts,pharmacies:Set<String>):Long {
    val records=records(id).first()
    return accounts.book(id,activityRows(id,records.sales,records.orders,pharmacies),records.bills,details=false).balance
}
