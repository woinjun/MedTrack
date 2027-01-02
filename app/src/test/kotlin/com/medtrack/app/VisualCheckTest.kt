package com.medtrack.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import com.medtrack.database.*
import com.medtrack.data.*
import com.medtrack.feature.main.*
import com.medtrack.designsystem.MedTrackTheme
import com.medtrack.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File

@Config(sdk=[35],qualifiers="zh-rCN-w390dp-h900dp-xhdpi",application=android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class VisualCheckTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    @Test fun preview(){
        val db=Room.inMemoryDatabaseBuilder(ui.activity,MedTrackDatabase::class.java).build()
        val theme=androidx.compose.runtime.mutableStateOf(ThemeMode.LIGHT)
        val visible=androidx.compose.runtime.mutableStateOf(true)
        val contacts=ContactRepository(db)
        val sales=SalesRepository(db)
        val m=YearMonth.now()
        val longName="明湖市康宁大药房连锁有限公司人民医院东门便民服务分店"
        try {
            runBlocking {
                val p=Product(name="产品 A")
                sales.product(p)
                db.sales().revise(Revision(record="example",product=p.id,created=System.currentTimeMillis()-7200000,
                    label="纯销",before="林悦 · 明湖医院 · 心内科 · 200 盒",after="林悦 · 明湖医院 · 心内科 · 250 盒",original="sample"))
                db.sales().revise(Revision(record="example2",product=p.id,created=System.currentTimeMillis()-3600000,
                    label="进货",before="明湖医院 · 120 盒 · 重复录入",after=null,original="sample"))
                sales.saveRule(PerformanceRule(p.id,m.toString(),0,1))
                sales.target(m,"product:"+p.id,1600000)
                sales.price(ProductRate(product=p.id,start=m.minusMonths(12).atDay(1).toString(),end="9999-12-31",cents=8000))
                val mainHospital=DirectoryItem(kind=Kind.HOSPITAL,name="明湖医院")
                contacts.saveItem(mainHospital)
                contacts.saveItem(DirectoryItem(kind=Kind.PHARMACY,name=longName,parent=mainHospital.id))
                listOf("明湖医院","南山医院","青禾医院","江湾医院","明湖医院","明湖医院").forEachIndexed {i,name->
                    val h=if(name==mainHospital.name) mainHospital else DirectoryItem(kind=Kind.HOSPITAL,name=name)
                    if(h!=mainHospital)contacts.saveItem(h)
                    val dept=DirectoryItem(kind=Kind.DEPARTMENT,parent=h.id,name=listOf("心内科","内科","外科","内科","呼吸科","门诊部")[i])
                    contacts.saveItem(dept)
                    val title=if(i==0)DirectoryItem(kind=Kind.TITLE,name="主任医师").also {contacts.saveItem(it)}.id else null
                    val c=Customer(title=title,note=if(i==0)"每月月底核对纯销与兑现记录" else "",name=listOf("林悦","王晓","李晴","孙晓","周宁","吴辰")[i],hospital=h.id,department=dept.id)
                    contacts.save(c,emptyMap(),false)
                    val q=listOf(250L,400L,260L,120L,150L,100L)[i]*1000
                    sales.record(SaleInput(c.id,p.id,"_",m.toString(),true,q,outlet=if(i>=4)"康宁药房" else null))
                    if(i<3)sales.buy(Purchase(product=p.id,hospital=h.id,date=m.atDay(1).toString(),monthly=true,quantity=if(i==1)q+120000 else q))
                    sales.post(BookEntry(product=p.id,customer=c.id,date=m.atEndOfMonth().toString(),method="现金",cents=300000))
                    if(i==0)for(j in 1..11)sales.record(SaleInput(c.id,p.id,"_",m.minusMonths(j.toLong()).toString(),true,(450L+j*379%670)*1000))
                }
                val terminals=db.contacts().directory().first().filter {it.kind==Kind.HOSPITAL || it.kind==Kind.PHARMACY && it.name=="康宁药房"}
                sales.businessSettings(p.id,true,true,true,terminals.map {it.id}.toSet())
                sales.businessSettings(p.id,fees=FeeSwitch(p.id,company=true))
                sales.configure(FundingRule(p.id,m.toString(),false,0,1,8000,200000))
                sales.takeStock(p.id,m.minusMonths(2).atEndOfMonth().toString(),mapOf(mainHospital.id to 1050000L))
                sales.buy(Purchase(product=p.id,hospital=mainHospital.id,date=m.minusMonths(1).atDay(1).toString(),monthly=true,quantity=500000))
                sales.takeStock(p.id,m.minusMonths(1).atEndOfMonth().toString(),terminals.filter {it.name!="青禾医院"}.associate {it.id to when(it.name){"明湖医院"->675000L;"南山医院"->240000L;"江湾医院"->95000L;else->63000L}})
            }
            ui.setContent {if(visible.value)MedTrackTheme(theme.value){MedTrackApp(MainState(loaded=true),{},contacts,sales,Exchange(db))}}
            fun shot(name:String){
                ui.waitForIdle()
                ui.runOnIdle {
                    val view=ui.activity.window.decorView
                    val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
                    val canvas=Canvas(image)
                    view.draw(canvas)
                    if(name=="product-picker" || name=="remove-doctor" || name=="sales-calendar" || name=="purchase-terminals" || name=="new-entry"){
                        val dialog=requireNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog().window).decorView
                        check(dialog.width>0 && dialog.height>0)
                        canvas.drawColor(0x50000000)
                        canvas.translate((view.width-dialog.width)/2f,(view.height-dialog.height)/2f)
                        dialog.draw(canvas)
                    }
                    File("build/preview/$name.png").apply {parentFile?.mkdirs()}.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
                    image.recycle()
                }
            }
            ui.waitUntil(12000){ui.onNodeWithText("80%").isDisplayed()}
            shot("home")
            fun dimensions(tag:String)=ui.onNodeWithTag(tag).fetchSemanticsNode().size
            val standard=dimensions("summary-Trend")
            fun checkCard(kind:String){
                org.junit.Assert.assertEquals(kind,standard,dimensions("summary-"+kind))
            }
            checkCard("BoardBalance")
            org.junit.Assert.assertTrue(dimensions("primary-performance").height>standard.height)
            ui.onNodeWithTag("performanceCard").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.waitUntil(10000){ui.onNodeWithText("明湖医院").isDisplayed()}
            shot("performance")
            ui.onNodeWithText("明湖医院").performClick()
            shot("breakdown")
            repeat(2){ui.onNodeWithContentDescription("返回").performClick();ui.waitForIdle()}
            ui.onNodeWithText("趋势分析",substring=true).performClick()
            ui.waitUntil(10000){ui.onNodeWithText("恢复全部").isDisplayed()}
            shot("trends")
            for((metric,total) in listOf("纯销" to "1,280 盒","进货" to "1,030 盒")){
                ui.onNodeWithText(metric).performClick()
                ui.waitUntil(10000){ui.onNodeWithText("全部终端 ▾").isDisplayed() && ui.onAllNodesWithText(total).fetchSemanticsNodes().isNotEmpty()}
                shot(if(metric=="纯销")"trend-sales" else "trend-orders")
                ui.onNodeWithText("全部终端 ▾").performClick()
                ui.waitUntil(10000){ui.onAllNodesWithText("明湖医院").fetchSemanticsNodes().isNotEmpty()}
                ui.onNode(hasText("明湖医院") and hasClickAction()).performClick()
                ui.onNodeWithText("已选 1 / 10").assertIsDisplayed()
                ui.onNodeWithText("清空").performClick()
                ui.onNodeWithContentDescription("关闭").performClick()
                ui.waitUntil(10000){ui.onNodeWithText("全部终端 ▾").isDisplayed()}
            }
            ui.onNodeWithContentDescription("返回").performClick()
            ui.waitForIdle()
            ui.onNodeWithTag("settings").performClick()
            ui.waitForIdle()
            ui.onNodeWithText("业绩管理").performClick()
            ui.waitForIdle()
            shot("rules")
            repeat(2){ui.onNodeWithContentDescription("返回").performClick();ui.waitForIdle()}
            ui.onNodeWithTag("tab_1").performClick()
            shot("sales");checkCard("Sales")
            ui.onNodeWithTag("tab_2").performClick()
            ui.onNodeWithText("进货记录").assertDoesNotExist()
            shot("orders");checkCard("Purchase")
            ui.onNodeWithText("院外").assertDoesNotExist()
            ui.onNodeWithText("明湖医院").performClick()
            ui.waitUntil(10000){ui.onNodeWithText("返回  /  明湖医院").isDisplayed()}
            ui.onNodeWithText("院外").assertDoesNotExist()
            ui.onNodeWithText("院内").assertDoesNotExist()
            ui.onNodeWithText("返回  /  明湖医院").performClick()
            fun tap(t:String){
                ui.waitUntil(10000){ui.onNodeWithText(t).isDisplayed()}
                ui.onNodeWithText(t).performClick()
                ui.waitForIdle()
            }
            fun back(){ui.onNodeWithContentDescription("返回").performClick();ui.waitForIdle()}
            tap("库存");shot("inventory");checkCard("Inventory")
            ui.onNodeWithText("搜索终端").assertDoesNotExist()
            tap("明湖医院");shot("stock-detail");back()
            ui.onNodeWithText("库存盘点").assertDoesNotExist()
            ui.onNodeWithTag("add").performClick()
            ui.onNodeWithTag("entry_stocktake").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.onNodeWithTag("实盘南山医院").performTextReplacement("220")
            ui.onNodeWithTag("实盘明湖医院").performTextReplacement("0")
            shot("stocktake")
            tap("确认保存 · 2 家")
            ui.waitUntil(10000){ui.onNodeWithText("220 盒",substring=true).isDisplayed()}
            ui.onNodeWithTag("tab_3").performClick()
            ui.waitUntil(10000){ui.onNodeWithText("明湖医院").isDisplayed()}
            shot("balance");checkCard("Balance")
            tap("结算");shot("company");tap("兑现")
            tap("明湖医院")
            ui.waitUntil(10000){ui.onNodeWithText("林悦").isDisplayed()}
            shot("hospital")
            tap("林悦");ui.onNodeWithText("医生档案").assertDoesNotExist();shot("personal");ui.onNodeWithContentDescription("分享对账单").performClick();ui.waitUntil(10000){ui.onNodeWithContentDescription("对账单第1页").isDisplayed()};shot("statement");ui.onNodeWithText("开始 "+m.withMonth(1)).assertIsDisplayed();ui.onNodeWithText("结束 "+m).assertIsDisplayed();back();ui.onNode(hasText("记兑现") and hasClickAction()).performClick();shot("payment");tap("兑现方式");ui.onNodeWithText("现金").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick);ui.waitForIdle();back();back()
            back()
            ui.onNodeWithTag("add").performClick()
            ui.waitUntil(10000){ui.onNodeWithTag("entry_purchase").isDisplayed()}
            shot("new-entry")
            ui.onNodeWithTag("entry_purchase").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.onNodeWithText("院外").assertDoesNotExist()
            tap("归属终端");ui.onNodeWithTag("搜索医院或药店").performTextReplacement("康宁大药房连锁");tap(longName);shot("purchase")
            back()
            ui.onNodeWithTag("add").performClick()
            ui.onNodeWithTag("entry_sales").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.waitUntil(10000){ui.onNodeWithText("销售日期").isDisplayed()}
            shot("entry")
            tap("销售日期")
            check(ui.onNodeWithText("今天").fetchSemanticsNode().boundsInRoot.top>ui.onNodeWithText("自定义区间").fetchSemanticsNode().boundsInRoot.bottom)
            shot("sales-calendar");tap("本月")
            tap("客户")
            ui.onNodeWithText("常用客户").assertIsDisplayed()
            shot("picker")
            tap("林悦")
            tap("药店（选填）");tap(longName)
            shot("monthly")
            back()
            ui.onNodeWithTag("settings").performClick()
            shot("settings")
            fun darkShot(name:String){
                ui.runOnIdle {theme.value=ThemeMode.DARK}
                shot(name+"-dark")
                ui.runOnIdle {theme.value=ThemeMode.LIGHT}
                ui.waitForIdle()
            }
            tap("版本与关于");shot("about");darkShot("about")
            tap("隐私说明");shot("privacy");back()
            tap("开源许可");shot("licenses");back();back()
            tap("数据管理");ui.waitUntil(10000){ui.onNodeWithText("占用约",substring=true).isDisplayed()};shot("data");darkShot("data")
            tap("导入与导出");shot("export");tap("导入");shot("import");back()
            tap("修改记录");shot("changes");back()
            tap("WebDAV 云备份");shot("webdav");back();back()
            tap("业务管理");shot("business");tap("进货终端");tap("南山医院");shot("purchase-terminals");ui.onNodeWithContentDescription("关闭").performClick();ui.waitForIdle();back()
            tap("终端管理");shot("terminals")
            tap("明湖医院")
            ui.onNodeWithText("医院名称").assertIsDisplayed()
            ui.onNodeWithText("库存管理").assertDoesNotExist()
            ui.onNodeWithText("停用医院").assertDoesNotExist()
            shot("edit-hospital")
            tap("保存医院")
            ui.waitUntil(10000){ui.onAllNodesWithText("保存医院").fetchSemanticsNodes().isEmpty()}
            ui.waitForIdle()
            tap("药店");shot("pharmacies")
            tap(longName)
            ui.onNodeWithText("关联医院").assertIsDisplayed()
            ui.onNodeWithText("库存管理").assertDoesNotExist()
            shot("edit-pharmacy")
            tap("保存药店")
            ui.waitUntil(10000){ui.onAllNodesWithText("保存药店").fetchSemanticsNodes().isEmpty()}
            ui.waitForIdle()
            back()
            tap("客户管理")
            shot("manage")
            val first=ui.onNodeWithText("林悦")
            val second=ui.onNodeWithText("周宁")
            val dy=second.fetchSemanticsNode().boundsInRoot.center.y-first.fetchSemanticsNode().boundsInRoot.center.y
            first.performTouchInput {
                down(center)
                repeat(14){moveBy(androidx.compose.ui.geometry.Offset.Zero,60)}
                repeat(12){moveBy(androidx.compose.ui.geometry.Offset(0f,dy/12),24)}
                up()
            }
            ui.waitForIdle()
            ui.waitUntil(10000){runBlocking {db.contacts().customers().first().first().name=="周宁"}}
            tap("新增客户")
            ui.waitUntil(10000){ui.onNodeWithTag("医院名称",useUnmergedTree=true).isDisplayed()}
            ui.onNodeWithText("明湖医院").assertDoesNotExist()
            ui.onNodeWithTag("医院名称",useUnmergedTree=true).performClick()
            ui.waitUntil(10000){ui.onNodeWithText("明湖医院").isDisplayed()}
            tap("粘贴名单，智能识别");shot("batch-contacts");back()
            ui.waitUntil(10000){ui.onNodeWithText("吴辰").isDisplayed()}
            shot("customers")
            tap("全部医院");tap("明湖医院")
            ui.onNodeWithText("共 3 位客户").assertIsDisplayed()
            tap("全部科室");tap("心内科")
            ui.onNodeWithText("共 1 位客户").assertIsDisplayed()
            fun confirm(label:String){
                ui.onNodeWithText(label).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                ui.waitForIdle()
            }
            tap("林悦")
            ui.waitUntil(10000){ui.onNodeWithText("删除").isDisplayed()}
            shot("contact-detail")
            confirm("删除")
            ui.waitUntil(10000){ui.onNodeWithText("确认删除").isDisplayed()}
            shot("remove-doctor")
            confirm("确认删除")
            try {
                ui.waitUntil(10000){ui.onNodeWithText("新增客户").isDisplayed() && ui.onAllNodesWithText("林悦").fetchSemanticsNodes().isEmpty()}
            }catch(e:ComposeTimeoutException){throw AssertionError(ui.onAllNodes(isRoot()).fetchSemanticsNodes().indices.joinToString {ui.onAllNodes(isRoot())[it].printToString()},e)}
            ui.onNodeWithText("已删除").assertDoesNotExist()
            back();tap("产品管理")
            shot("products")
            ui.onNodeWithContentDescription("编辑产品 A").performClick()
            ui.waitForIdle()
            ui.waitUntil(10000){ui.onNodeWithText("编辑产品").isDisplayed()}
            ui.waitUntil(10000){ui.onNodeWithText("公司结算").isDisplayed()}
            ui.onNodeWithText("到账方式").assertIsDisplayed()
            ui.onNodeWithText("结算来源").assertIsDisplayed()
            shot("edit-product")
            tap("产品资料 · 盒")
            ui.onNodeWithText("针剂").assertDoesNotExist()
            ui.onNodeWithContentDescription("针剂").assertIsDisplayed()
            shot("product-info")
            ui.onNode(hasScrollToIndexAction(),useUnmergedTree=true).performScrollToNode(hasText("删除产品"))
            tap("删除产品");shot("remove-product");confirm("确认删除")
            ui.waitUntil(10000){ui.onNodeWithText("产品管理").isDisplayed()}
            tap("已删除")
            ui.waitUntil(10000){ui.onNodeWithText("产品 A（已删除）",substring=true).isDisplayed()}
            shot("deleted-products")
            ui.onNodeWithContentDescription("编辑产品 A").performClick()
            tap("恢复产品");confirm("确认恢复")
            ui.waitUntil(10000){ui.onNodeWithText("没有匹配的已删除产品").isDisplayed()}
            ui.waitForIdle()
            ui.onNodeWithText("在用").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.waitForIdle()
            ui.waitUntil(10000){ui.onNodeWithText("产品 A ·",substring=true).isDisplayed()}
            back()
            ui.waitUntil(10000){ui.onNodeWithText("客户管理").isDisplayed()}
            back()
            ui.waitUntil(10000){ui.onNodeWithTag("tab_0").isDisplayed()}
            ui.onNodeWithTag("tab_0").performClick()
            ui.waitUntil(10000){ui.onNodeWithTag("primary-performance").isDisplayed()}
            runBlocking {sales.product(Product(name="产品 B",spec="10 mg",unit="支"))}
            val picker=ui.onNode(hasText("产品 A") and hasClickAction() and !hasText("账户余额"))
            ui.waitUntil(10000){picker.isDisplayed()}
            picker.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ui.waitUntil(10000){ui.onNodeWithTag("picker_month").isDisplayed()}
            ui.waitUntil(10000){ui.onNodeWithText("0 支").isDisplayed()}
            ui.onNodeWithText("医院 1,030 · 药店 250").assertIsDisplayed()
            ui.onNodeWithText("0 支").assertIsDisplayed()
            shot("product-picker")
            ui.onNodeWithContentDescription("关闭").performClick()
            ui.waitForIdle()
        } finally {
            ui.runOnIdle {visible.value=false}
            ui.waitForIdle()
            db.close()
        }
    }
}
