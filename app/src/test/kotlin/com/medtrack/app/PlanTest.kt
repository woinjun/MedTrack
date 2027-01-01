package com.medtrack.app

import com.medtrack.data.*
import com.medtrack.database.*
import org.junit.Assert.*
import org.junit.Test

class PlanTest {
    private val month="2027-01"
    private val s=Sale(batch="b",bucket="k",customer="c",product="p",channel="_",month=month,day=null,
        hospital="h",department=null,hospitalName="H",departmentName="",quantity=120000,unit="盒",description="",note="",lockedPrice=8000)
    @Test fun sourceAndScope(){
        val shop=s.copy(outlet="店",pharmacyId="s",quantity=40000)
        val order=Purchase(product="p",hospital="h",date="2027-01-01",monthly=true,quantity=150000)
        val rows=activityRows("p",listOf(s,shop),listOf(order,order.copy(hospital="s",quantity=60000)),setOf("s"))
        val rule=listOf(PerformanceRule("p",month,0,1))
        assertEquals(190000L,rows.performance("p",rule).sumOf {it.quantity})
        val plan=PlanIndex("p",listOf(TerminalPlan("p",month,true,"h")),emptyList())
        assertEquals(150000L,rows.performance("p",rule,plan=plan).sumOf {it.quantity})
        assertEquals(160000L,rows.filter {it.sale!=null}.sumOf {it.quantity})
        assertEquals(210000L,rows.filter {it.order!=null}.sumOf {it.quantity})
        val unassigned=activityRows("p",listOf(shop.copy(pharmacyId=null)),emptyList(),emptySet()).single()
        assertEquals(UNKNOWN_SHOP,unassigned.terminalKey())
        assertFalse(plan.includes(unassigned))
        assertTrue(plan.includes(unassigned.copy(month="2026-12")))
        assertFalse(plan.includes(unassigned.copy(hospital="new",pharmacy=false)))
    }
    @Test fun ledgerFiltersKeepBalances(){
        val payment=BookEntry(product="p",customer="c",date="2027-01-15",cents=1000)
        val move=payment.copy(id="move",recipient="r",cents=2000,date="2027-02-01")
        val list=ledger("c","p",listOf(s),emptyList(),listOf(payment,move))
        val r=list.statement("2027-01-16","2027-02-01",setOf(0))
        assertEquals(-1000L,r.opening)
        assertEquals(957000L,r.closing)
        assertEquals(8000L,r.events.single().price)
        assertEquals("2027-01-31",r.events.single().date)
        assertEquals(2000L,ledger("r","p",emptyList(),emptyList(),listOf(move)).single().change)
        assertEquals(1,ledger("c","p",listOf(s.copy(lockedPrice=null)),emptyList(),emptyList()).statement("2027-01-01","2027-02-01",setOf(0)).missing)
    }
}
