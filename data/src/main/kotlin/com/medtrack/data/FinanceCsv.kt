package com.medtrack.data

import com.medtrack.database.Voucher

private fun csvCell(raw:String):String {
    val safe=if(raw.trimStart().firstOrNull() in listOf('=','+','-','@')) "'"+raw else raw
    return "\""+safe.replace("\"","\"\"")+"\""
}

fun Ledger.csv(rows:List<Voucher>,names:Map<String,String>,labels:Map<String,String>):String=buildString {
    append("\uFEFF类别,单号,客户,医院,科室,归属月,日期,类型或方式,金额元,已抵扣元,余额元,状态,付款单号,费用单号,原因\r\n")
    fun line(vararg cols:String) {append(cols.joinToString(",") {csvCell(it)}+"\r\n")}
    for(v in rows) line(if(v.payment) "付款" else "费用",v.id,names[v.customer].orEmpty(),labels[v.hospital].orEmpty(),
        labels[v.department].orEmpty(),v.month,v.date,v.category,amount(v.cents,2),amount(used(v),2),
        if(v.valid) amount(left(v),2) else "",status(v),"","",v.reason)
    val ids=rows.map {it.id}.toSet()
    for(a in links.filter {it.expense in ids || it.payment in ids}) {
        line("抵扣（非付款）",a.id,names[byId[a.expense]?.customer].orEmpty(),"","","",a.date,"",amount(a.cents,2),"","",
            if(a.cancelled==null) "有效" else "已撤销",a.payment,a.expense,a.reason)
    }
}
