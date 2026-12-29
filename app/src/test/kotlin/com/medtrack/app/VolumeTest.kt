package com.medtrack.app

import com.medtrack.database.*
import com.medtrack.data.*
import org.junit.Test
import org.junit.Assert.*
import kotlin.system.measureTimeMillis

class VolumeTest {
    @Test fun largeLedger() {
        val contacts=List(10000) {"c$it"}
        val base=Voucher(id="base",customer="c",payment=false,cents=100,date="2025-05-01",category="讲课费",basis="示例")
        val docs=List(200000) {i->
            val index=i/2
            base.copy(id="v$i",customer=contacts[index%contacts.size],payment=i%2==1,cents=if(i%2==1) 130 else 100)
        }
        val links=List(200000) {i->Allocation("a$i",docs[i or 1].id,docs[i and -2].id,50,"2025-05-02")}
        val duration=measureTimeMillis {
            val book=Ledger(docs,links)
            val totals=book.overview()
            assertEquals(10000000L,totals.settled)
            assertEquals(3000000L,totals.advance)
            assertEquals(0L,totals.pending)
            assertEquals(10000,docs.groupBy {it.customer}.count {book.overview(it.value).advance==300L})
        }
        println("LEDGER_AGGREGATION_MS=$duration")
    }

    @Test fun millionSales() {
        val sample=Sale("id","batch","bucket","customer","product","_", "2025-05",null,"h",null,"医院","",1250,"盒","示例","")
        val rows=List(1000000) {i->sample.copy(id=i.toString(),unit=if(i%2==0) "盒" else "瓶")}
        val duration=measureTimeMillis {assertEquals("625000 盒\n625000 瓶",rows.totals())}
        println("SALES_AGGREGATION_MS=$duration")
        assertEquals("18446744073709551.614 盒",listOf(sample.copy(quantity=Long.MAX_VALUE),sample.copy(quantity=Long.MAX_VALUE)).totals())
    }
}
