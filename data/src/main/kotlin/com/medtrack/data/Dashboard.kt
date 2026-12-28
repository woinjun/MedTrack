package com.medtrack.data

import androidx.room.withTransaction
import com.medtrack.database.*
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.map

typealias Tile = DashboardWidgetEntity
val periods=linkedMapOf("MONTH" to "本月","LAST" to "上月","QUARTER" to "本季度至今",
    "THREE" to "近三个月","SIX" to "近六个月","YEAR" to "本年度至今","TWELVE" to "近十二个月")
val tileNames=linkedMapOf("SALES" to "本月销量","YEAR" to "年度销量","AVG" to "月均销量",
    "PEOPLE" to "客户总数","NEW" to "新增客户","PRODUCTS" to "启用产品","COVER" to "覆盖医院",
    "DUE" to "应结算","SETTLED" to "已结算","PENDING" to "未结算","TREND" to "销量趋势",
    "HOSPITAL" to "医院销量排行","PRODUCT" to "产品销量排行","CUSTOMER" to "客户销量排行",
    "COST" to "月度费用统计","ADVANCE" to "预付款余额")
val snapshots=setOf("PEOPLE","PRODUCTS","ADVANCE")
val charts=setOf("TREND","HOSPITAL","PRODUCT","CUSTOMER","COST")
fun defaultTile(type:String)=Tile(type,type,tileNames.keys.indexOf(type),true,
    when(type) {"SALES","TREND"->"LARGE";in charts,"PENDING","ADVANCE"->"MEDIUM";else->"SMALL"},
    when(type) {"YEAR","AVG"->"YEAR";"TREND","COST"->"THREE";"DUE","SETTLED","PENDING"->"ALL";else->"DEFAULT"})
data class Board(val look:Appearance=Appearance(),val tiles:List<Tile> = tileNames.keys.map(::defaultTile)) {
    fun move(from:Int,to:Int):Board {
        if(from !in tiles.indices || to !in tiles.indices) return this
        val list=tiles.toMutableList()
        list.add(to,list.removeAt(from))
        return copy(tiles=list)
    }
}
data class Window(val first:YearMonth,val last:YearMonth,val label:String) {
    val count get()=ChronoUnit.MONTHS.between(first,last).toInt()+1
    fun includes(month:String)=label=="累计" || month in first.toString()..last.toString()
}
fun Board.window(tile:Tile,now:YearMonth,start:Int):Window {
    val rule=if(tile.periodRule=="DEFAULT") look.period else tile.periodRule
    val first=when(rule) {
        "LAST"->now.minusMonths(1)
        "QUARTER"->quarterStart(now,start)
        "THREE"->now.minusMonths(2)
        "SIX"->now.minusMonths(5)
        "YEAR"->financialStart(now,start)
        "TWELVE"->now.minusMonths(11)
        else->now
    }
    return Window(first,if(rule=="LAST") first else now,if(rule=="ALL") "累计" else periods[rule]?:"本月")
}
class DashboardRepository @Inject constructor(private val db:MedTrackDatabase) {
    private val dao=db.settingsDao()
    val board=dao.layoutChanges().map {db.withTransaction {
        val look=dao.appearance()?:Appearance()
        val widgets=dao.layout().filter {it.type in tileNames}
        if(!look.configured && widgets.isEmpty()) Board(look) else Board(look,widgets)
    }}
    suspend fun save(value:Board)=db.withTransaction {
        require(value.look.period in periods && value.look.font in setOf(90,100,115,130))
        require(value.tiles.distinctBy {it.type}.size==value.tiles.size)
        dao.saveAppearance(value.look.copy(configured=true))
        dao.clearLayout()
        value.tiles.forEachIndexed {i,t->
            require(t.type in tileNames && t.sizePreset in setOf("SMALL","MEDIUM","LARGE"))
            dao.saveWidget(t.copy(sortOrder=i))
        }
    }
}
