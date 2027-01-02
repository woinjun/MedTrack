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

    @Test fun compareIntegerAndDecimalPricing(){
        val quantities=listOf(0L,1,499,500,501,999,1000,1250,1000000000000)
        for(q in quantities)for(price in listOf(0L,1,2,33,8000,100000000)){
            val sale=s.copy(quantity=q,lockedPrice=price)
            val expected=sale.productCents(emptyList())!!.setScale(0,java.math.RoundingMode.HALF_UP).longValueExact()
            assertEquals(expected,sale.earned(emptyList()))
            val rows=activityRows("p",listOf(sale),emptyList(),emptySet())
            val a=Accounts(rules=listOf(FundingRule("p",month,false,1,1,price)))
            assertEquals(expected,a.book("p",rows,emptyList(),details=false).balance)
        }
    }

    @Test fun automaticManualAndTransfers(){
        val pharmacy=s.copy(outlet="店",pharmacyId="shop",quantity=40000)
        val order=Purchase(product="p",hospital="h",date="2027-01-01",monthly=true,quantity=150000)
        val rows=activityRows("p",listOf(s,pharmacy),listOf(order),setOf("shop"))
        val rule=FundingRule("p",month,false,0,1,8000,1000)
        val payment=BookEntry(product="p",customer="c",date="2027-01-15",cents=2000)
        val bills=listOf(payment,payment.copy(recipient="r"),payment.copy(date="2026-12-31"),payment.copy(product="other"))
        val a=Accounts(rules=listOf(rule),credits=listOf(CompanyCredit("1","p","2027-01-15",300)))
        val book=a.book("p",rows,bills)
        assertEquals(1520000L,book.income)
        assertEquals(1519000L,book.balance)
        assertEquals(320000L,a.copy(rules=listOf(rule.copy(terminals="shop"))).book("p",rows,bills).income)
        val manual=a.copy(rules=listOf(rule.copy(manual=true))).book("p",rows,bills)
        assertEquals(1520000L,manual.due)
        assertEquals(-700L,manual.balance)
        assertEquals(0L,a.book("other",emptyList(),bills).balance)
    }

    @Test fun estimatesRespectTerminalAndCountBoundary(){
        val order=Purchase(product="p",hospital="h",date="2027-01-01",monthly=true,quantity=150000)
        val rows=activityRows("p",listOf(s,s.copy(outlet="店",pharmacyId="shop")),listOf(order),setOf("shop"))
        val count=StockCount("p","h","2026-12-31",40000)
        val hospital=rows.filter {it.stockTerminal()=="h"}
        assertEquals(70000L,hospital.estimate(count,true).quantity)
        assertNull(hospital.estimate(count.copy(day="2027-01-15"),true).quantity)
        assertEquals(40000L,hospital.estimate(count.copy(day="2027-01-31"),true).quantity)
        assertEquals(40000L,hospital.estimate(count,false).quantity)
        assertNull(hospital.estimate(null,true).quantity)
    }
}
