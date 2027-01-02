package com.medtrack.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Real path operations are needed for pointer hit tests inside continuous G2 outlines.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "w360dp-h780dp", application = MedTrackApplication::class)
class LaunchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun waitForMainPage(){
        compose.waitUntil(10000){compose.onNodeWithTag("settings").isDisplayed()}
    }
    // Close observers before Robolectric resets the native SQLite connections between cases.
    @org.junit.After fun closeTestLedger(){
        val db=compose.runOnIdle {
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.medtrack.feature.main.MainViewModel::class.java].exchange.db
        }
        compose.activityRule.scenario.close()
        db.close()
    }

    private fun click(text:String) {
        compose.waitUntil(10000){compose.onNodeWithText(text).isDisplayed()}
        compose.onNodeWithText(text).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
    }
    private fun back() {
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
    }
    private fun settings() {
        compose.waitForIdle()
        compose.onNodeWithTag("settings").performClick()
        compose.waitForIdle()
    }
    private fun addCustomer() {
        settings();click("客户管理");click("新增客户")
        compose.waitUntil(10000) { compose.onNodeWithTag("姓名 *").isDisplayed() }
        compose.onNodeWithTag("姓名 *").performTextReplacement("林示例")
        compose.onNodeWithTag("医院名称").performTextReplacement("星河医院")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存客户"))
        compose.onNodeWithText("保存客户").assertIsDisplayed().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        back();back()
    }

    @Test fun addCustomerFromSettings() {
        addCustomer()
        settings();click("客户管理")
        compose.waitUntil(10000) { compose.onNodeWithText("林示例",substring=true).isDisplayed() }
        compose.onNodeWithText("林示例",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("客户详情").isDisplayed() }
        compose.onNodeWithText("个人账本").assertIsDisplayed()
        compose.onNodeWithText("删除").assertIsDisplayed()
        compose.onNodeWithText("兑现录入").assertDoesNotExist()
        compose.onNodeWithText("纯销录入").assertDoesNotExist()
        click("编辑")
        compose.waitUntil(10000){compose.onNodeWithTag("姓名 *").isDisplayed()}
        compose.onNodeWithTag("姓名 *").performTextReplacement("林修改")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("客户自定义字段"))
        click("客户自定义字段")
        compose.onNodeWithText("添加字段").assertIsDisplayed()
        back()
        compose.onNodeWithTag("姓名 *").assertTextContains("林修改")
    }

    @Test fun createProduct() {
        settings();click("产品管理");click("新增产品")
        compose.waitUntil(10000) { compose.onNodeWithTag("产品名称").isDisplayed() }
        compose.onNodeWithTag("产品名称").performTextReplacement("示例产品")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("＋ 添加兑现价"))
        click("＋ 添加兑现价")
        compose.onNodeWithTag("兑现价（元 / 支）").performTextReplacement("80")
        click("确定")
        compose.onNodeWithText("保存产品").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithText("示例产品 · 支").isDisplayed()}
        back();back()
    }

    @Test fun saleAfterTransferCanBeAllocated(){
        addCustomer()
        createProduct()
        settings()
        click("客户管理")
        click("林示例")
        click("编辑")
        compose.waitUntil(10000){compose.onNodeWithTag("医院名称").isDisplayed()}
        compose.onNodeWithTag("医院名称").performTextReplacement("新医院")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存客户"))
        click("保存客户")
        compose.waitUntil(10000){compose.onNodeWithText("客户详情").isDisplayed()}
        back();back();back()
        compose.onNodeWithTag("add").performClick()
        click("纯销录入");click("客户");click("林示例")
        compose.onNodeWithText("林示例").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("销量 支"))
        compose.onNodeWithTag("销量 支").performTextReplacement("10")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
        click("保存销量")
        compose.waitUntil(10000){compose.onNodeWithText("分配销量").isDisplayed()}
        compose.onNodeWithText("确认分配").assertIsNotEnabled()
        compose.onAllNodesWithText("全部计入")[0].performClick()
        click("确认分配")
        compose.waitUntil(10000){compose.onNodeWithTag("tab_1").isDisplayed()}
        val log=compose.activity.getSharedPreferences("diagnostics",0).getString("recent","").orEmpty()
        org.junit.Assert.assertTrue(log.contains("allocation_required choices=2") && log.contains("sales.range saved"))
        org.junit.Assert.assertFalse(log.contains("新医院") || log.contains("林示例"))
    }

    @Test fun pharmacyAsTerminalAndOptionalSalesLocation(){
        addCustomer()
        createProduct()
        settings();click("终端管理")
        compose.onNodeWithText("星河医院").assertIsDisplayed()
        click("药店");click("新增药店")
        compose.waitUntil(10000){compose.onNodeWithTag("药店名称").isDisplayed()}
        compose.onNodeWithTag("药店名称").performTextReplacement("示例药店")
        click("关联医院");click("星河医院");click("确定关联");click("保存药店")
        compose.waitUntil(10000){compose.onNodeWithText("示例药店").isDisplayed()}
        back();back()
        compose.onNodeWithTag("add").performClick()
        click("进货录入");click("归属终端");click("示例药店")
        compose.onNodeWithTag("进货量 支").performTextReplacement("50")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存进货"))
        click("保存进货")
        compose.waitUntil(10000){compose.onNodeWithTag("tab_2").isDisplayed()}
        compose.onNodeWithTag("tab_2").performClick()
        compose.waitUntil(10000){compose.onNodeWithText("示例药店").isDisplayed()}
        compose.onNodeWithTag("add").performClick()
        click("纯销录入");click("客户");click("林示例")
        compose.onNodeWithText("院外").assertDoesNotExist()
        compose.onNodeWithText("默认医院").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("药店（选填）"))
        click("药店（选填）");click("示例药店")
        click("药店（选填）");click("不选药店")
        compose.onNodeWithText("默认医院").assertIsDisplayed()
        click("药店（选填）");click("示例药店")
        compose.waitUntil(10000){compose.onNodeWithText("示例药店").isDisplayed()}
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("销量 支"))
        compose.onNodeWithTag("销量 支").performTextReplacement("10")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
        click("保存销量")
        compose.waitUntil(10000){compose.onNodeWithTag("tab_1").isDisplayed()}
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitUntil(10000){compose.onNodeWithText("星河医院").isDisplayed()}
        compose.onNodeWithText("示例药店").assertDoesNotExist()
        compose.onNode(hasText("药店纯销") and hasAnyAncestor(hasTestTag("volumeList")) and hasClickAction()).performClick()
        compose.waitUntil(10000){compose.onNodeWithText("各药店纯销").isDisplayed()}
        compose.onNodeWithText("示例药店").assertIsDisplayed()
        compose.onNodeWithText("按科室").assertDoesNotExist()
        back()
        click("星河医院")
        compose.onNodeWithTag("volumeList").performScrollToNode(hasText("林示例"))
        compose.onNodeWithText("林示例").assertIsDisplayed()
    }

    @Test fun purchaseFeedsPerformanceOnly(){
        addCustomer();createProduct()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_purchase").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        click("进货日期");click("本月")
        compose.onNodeWithText("院外").assertDoesNotExist()
        click("归属终端")
        click("星河医院")
        compose.onNodeWithTag("进货量 支").performTextReplacement("200")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存进货"))
        click("保存进货")
        compose.waitUntil(10000){compose.onNodeWithTag("settings").isDisplayed()}
        settings();click("业绩管理")
        compose.onNodeWithTag("医院进货").performClick()
        compose.onNodeWithTag("医院进货").assertIsSelected()
        compose.onNodeWithTag("药店纯销").assertIsSelected()
        compose.onNodeWithText("保存设置").assertDoesNotExist();back()
        compose.waitUntil(10000){compose.onNodeWithText("产品管理").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onAllNodesWithText("200 支",useUnmergedTree=true).fetchSemanticsNodes().size>=2}
        compose.onNodeWithTag("tab_2").performClick()
        compose.onNodeWithText("期间进货").assertIsDisplayed()
        compose.onNodeWithTag("tab_3").performClick()
        compose.onNodeWithText("暂无记录").assertIsDisplayed()
    }

    @Test fun monthReviewSeparatesAppendAndReplace(){
        addCustomer()
        createProduct()
        fun enter(value:String,whole:Boolean){
            compose.waitUntil(10000){compose.onNodeWithTag("add").isDisplayed()}
            compose.onNodeWithTag("add").performClick()
            click("纯销录入");click("客户");click("林示例")
            if(whole){click("销售日期");click("本月")}
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("销量 支"))
            compose.onNodeWithTag("销量 支").performTextReplacement(value)
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
            click("保存销量")
        }
        fun checkTotal(total:String){
            compose.waitUntil(10000){compose.onAllNodesWithText(total+" 支").fetchSemanticsNodes().isNotEmpty()}
        }
        enter("30",false);checkTotal("30")
        enter("5",true);click("补录一笔");checkTotal("35")
        enter("40",true);click("按整月总量核对");checkTotal("40")
    }

    @Test fun recordSalesFromDashboard() {
        addCustomer()
        createProduct()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_sales").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithText("销售日期").isDisplayed() }
        fun pick(field:String,choice:String) {
            compose.onNodeWithText(field).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.waitUntil(6000) { compose.onNodeWithText(choice).isDisplayed() }
            compose.onNodeWithText(choice).performClick()
            compose.waitForIdle()
        }
        pick("客户","林示例")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("销量 支"))
        compose.onNodeWithTag("销量 支").performTextReplacement("30")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
        compose.onNodeWithText("保存销量").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onAllNodesWithText("30 支").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("performanceCard").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        click("星河医院")
        compose.onNodeWithTag("volumeList").performScrollToNode(hasText("林示例"))
        compose.onNodeWithText("林示例").assertIsDisplayed()
        back();back()
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitUntil(10000){compose.onNodeWithText("星河医院").isDisplayed()}
        compose.onNode(hasText("医院纯销") and hasAnyAncestor(hasTestTag("volumeList")) and hasClickAction()).performClick()
        compose.waitUntil(10000){compose.onNodeWithText("各医院纯销").isDisplayed()}
        compose.onNodeWithText("按客户").assertDoesNotExist()
        back()
        click("星河医院")
        compose.onNodeWithContentDescription("筛选").performClick()
        compose.onNodeWithText("确认选择").assertDoesNotExist()
        click("全选")
        compose.onNodeWithText("已选 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitForIdle()
        click("按客户 ▾")
        compose.onNodeWithText("按药店").assertDoesNotExist()
        click("按科室")
        compose.onNodeWithTag("volumeList").performScrollToNode(hasText("未设科室"))
        click("未设科室")
        compose.onNodeWithTag("volumeList").performScrollToNode(hasText("林示例"))
        compose.onNodeWithText("林示例").assertIsDisplayed()
    }

    private fun openAccount(){
        compose.onNodeWithText("兑现明细").assertDoesNotExist()
        click("星河医院")
        click("林示例")
    }

    private fun recordAdvance() {
        addCustomer();createProduct()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_payment").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithTag("兑现金额（元）").isDisplayed()}
        compose.onNodeWithText("客户").performClick()
        compose.waitUntil(6000) {compose.onNodeWithText("林示例").isDisplayed()}
        compose.onNodeWithText("林示例").performClick()
        compose.onNodeWithTag("兑现金额（元）").performTextReplacement("2000")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("兑现方式"))
        click("兑现方式")
        compose.waitUntil(6000) {compose.onNodeWithText("现金").isDisplayed()}
        click("现金")
        compose.waitUntil(6000){compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size==1}
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存兑现"))
        compose.onNodeWithText("保存兑现").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithTag("tab_3").isDisplayed()}
        compose.onNodeWithTag("tab_3").performClick()
        openAccount()
        compose.waitUntil(10000) {compose.onNodeWithText("超兑 ¥2,000").isDisplayed()}
    }

    @Test fun paymentWithoutExpense() {recordAdvance()}

    @Test fun streamlinedSettings(){
        settings()
        listOf("产品管理","业绩管理","终端管理","客户管理","业务管理","数据管理","版本与关于").forEach {compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(it));compose.onNodeWithText(it).assertIsDisplayed()}
        listOf("费用管理","业务设置","统计设置").forEach {compose.onNodeWithText(it).assertDoesNotExist()}
    }

    @Test fun compactEntries(){
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_purchase").assertIsDisplayed()
        compose.onNodeWithTag("entry_sales").assertIsDisplayed()
        compose.onNodeWithTag("entry_payment").assertIsDisplayed()
        compose.onNodeWithTag("entry_customer").assertDoesNotExist()
        compose.onNodeWithTag("entry_product").assertDoesNotExist()
        compose.onNodeWithTag("entry_expense").assertDoesNotExist()
    }
    @Test fun monthOnlyAndInstantTrends(){
        createProduct();addCustomer()
        val month=java.time.YearMonth.now()
        click(month.monthValue.toString()+"月")
        listOf("自定义区间","今天","昨天","本月","上月").forEach {compose.onNodeWithText(it).assertDoesNotExist()}
        click("取消")
        compose.onNodeWithText("趋势分析",substring=true).performClick()
        compose.waitUntil(10000){compose.onNodeWithText("恢复全部").isDisplayed()}
        compose.onNodeWithText("业绩").assertIsSelected()
        click("全部考核终端 ▾")
        compose.onNodeWithText("确认选择").assertDoesNotExist()
        click("星河医院")
        compose.onNodeWithText("已选 1 / 10").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("   至   ",substring=true).performClick()
        compose.onNodeWithText("确定").assertDoesNotExist()
        click("近3月")
        compose.waitUntil(10000){compose.onNodeWithText("近3月").isDisplayed().not()}
    }

    @Test fun changeGoal(){
        createProduct()
        for(value in listOf("123","456")){
            settings();click("业绩管理")
            compose.onNodeWithContentDescription("编辑总目标").performClick()
            compose.onNodeWithTag("目标（支）").performTextReplacement(value)
            click("确定");compose.onNodeWithText("保存设置").assertDoesNotExist();back()
            compose.waitUntil(10000){compose.onNodeWithText("产品管理").isDisplayed()}
            back()
            compose.waitUntil(10000){compose.onNodeWithText(value+" 支").isDisplayed()}
        }
    }
    @Test fun discardContactOnce(){
        settings();click("客户管理");click("新增客户")
        compose.waitUntil(10000){compose.onNodeWithTag("姓名 *").isDisplayed()}
        back()
        click("新增客户")
        compose.waitUntil(10000){compose.onNodeWithTag("姓名 *").isDisplayed()}
        compose.onNodeWithTag("姓名 *").performTextReplacement("未保存")
        back();click("确认")
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        compose.onNodeWithText("放弃本次修改？").assertDoesNotExist()
        click("新增客户");click("粘贴名单，智能识别");back()
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
    }

    @Test fun editParsedContactBeforeConfirm(){
        settings();click("客户管理");click("新增客户");click("粘贴名单，智能识别")
        compose.onNode(hasSetTextAction()).performTextReplacement("主任医师 心内科 赵五 蓝天医院\n王七 星河医院 骨科")
        click("检查并预览")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("修改"))
        compose.onAllNodesWithText("修改")[0].performClick()
        compose.onNodeWithTag("姓名").performTextReplacement("赵六")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("确定并重新校验"))
        click("确定并重新校验")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("确认新增 2 人"))
        click("确认新增 2 人")
        compose.waitUntil(10000){compose.onNodeWithText("已新增 2 位客户").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onNodeWithText("赵六").isDisplayed()}
        compose.onNodeWithText("赵五").assertDoesNotExist()
    }

    @Test fun batchImport(){
        settings();click("客户管理");click("新增客户");click("粘贴名单，智能识别")
        compose.onNode(hasSetTextAction()).performTextReplacement("林一，星河医院，内科\n林一，星河医院，内科\n王二，蓝天医院，外科")
        compose.onNodeWithText("Excel / CSV 导入").assertDoesNotExist()
        click("检查并预览");click("确认新增 2 人")
        compose.waitUntil(10000){compose.onNodeWithText("已新增 2 位客户").isDisplayed()}
        compose.onNode(hasSetTextAction()).performTextReplacement("林一，星河医院，内科\n林一，南山医院，内科\n错误行")
        click("检查并预览");click("确认新增 1 人")
        compose.waitUntil(10000){compose.onNodeWithText("已新增 1 位客户").isDisplayed()}
        back();click("新增客户");click("粘贴名单，智能识别")
        compose.onNode(hasSetTextAction()).performTextReplacement("张三 星河医院 骨科")
        click("检查并预览")
        compose.onNodeWithTag("姓名 *").assertTextContains("张三")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存客户"))
        click("保存客户")
        compose.waitUntil(10000){compose.onNodeWithText("张三").isDisplayed()}
    }

    @Test fun purchaseTerminalSelection(){
        createProduct();addCustomer()
        settings();click("业务管理");click("进货终端");click("星河医院")
        compose.onNodeWithContentDescription("关闭").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(5000){compose.onAllNodesWithText("进货终端").fetchSemanticsNodes().size==1}
        compose.onNodeWithText("已选 0 家").assertIsDisplayed();click("进货终端")
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("保存设置").assertDoesNotExist()
        back()
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        back()
        compose.onNodeWithTag("add").performClick()
        click("进货录入");click("归属终端")
        compose.onNodeWithText("星河医院").assertDoesNotExist()
        compose.onNodeWithText("没有匹配的进货终端",substring=true).assertIsDisplayed()
    }

    @Test fun stockWithoutPurchase(){
        fun awaitBoard(){
            try {compose.waitUntil(10000){compose.onNodeWithTag("add").isDisplayed()}}
            catch(e:ComposeTimeoutException){throw AssertionError(compose.onAllNodes(isRoot())[1].printToString(),e)}
        }
        createProduct();addCustomer()
        settings();click("业务管理");click("进货管理");click("库存管理");click("库存终端")
        click("星河医院");compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("保存设置").assertDoesNotExist()
        back()
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        back()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_purchase").assertDoesNotExist()
        compose.onNodeWithTag("entry_stocktake").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000){compose.onNodeWithTag("实盘星河医院").isDisplayed()}
        compose.onNodeWithTag("实盘星河医院").performTextReplacement("36")
        click("确认保存 · 1 家")
        awaitBoard()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_stocktake").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000){compose.onNodeWithTag("实盘星河医院").isDisplayed()}
        compose.onNodeWithTag("实盘星河医院").performTextReplacement("0")
        click("确认保存 · 1 家");click("确认更新")
        awaitBoard()
    }

    @Test fun globalProductAndPlanSelection(){
        createProduct()
        settings();click("产品管理");click("新增产品")
        compose.onNodeWithTag("产品名称").performTextReplacement("产品乙")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("＋ 添加兑现价"))
        click("＋ 添加兑现价")
        compose.onNodeWithTag("兑现价（元 / 支）").performTextReplacement("40")
        click("确定")
        click("保存产品")
        compose.waitUntil(10000){compose.onNodeWithText("产品乙 · 支").isDisplayed()}
        back();back()
        click("示例产品")
        compose.waitUntil(10000){compose.onAllNodesWithText("医院 0 · 药店 0").fetchSemanticsNodes().size==2}
        compose.onNodeWithTag("picker_month").assertIsDisplayed()
        click("产品乙")
        compose.waitUntil(10000){compose.onNodeWithText("产品乙").isDisplayed()}
        settings();click("业绩管理");click("产品乙");click("示例产品")
        compose.waitUntil(10000){compose.onNodeWithText("示例产品").isDisplayed()}
        back();click("业务管理")
        compose.onNodeWithText("示例产品").assertIsDisplayed()
    }

    @Test fun manualCreditFlow(){
        createProduct()
        settings();click("业务管理")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("结算管理"))
        click("结算管理");back()
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onNodeWithTag("tab_3").isDisplayed()}
        compose.onNodeWithTag("tab_3").performClick()
        click("结算")
        compose.onNodeWithText("设置结算账户").assertDoesNotExist()
        settings();click("产品管理")
        compose.onNodeWithContentDescription("编辑示例产品").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("手动到账"))
        compose.onNodeWithTag("结算价（元 / 支）").assertTextContains("80")
        click("手动到账")
        click("保存产品")
        compose.waitUntil(10000){compose.onNodeWithText("示例产品 · 支").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onNodeWithText("业务管理").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onNodeWithTag("tab_3").isDisplayed()}
        compose.onNodeWithTag("tab_3").performClick()
        compose.waitUntil(10000){compose.onNodeWithText("结算").isDisplayed()}
        click("结算")
        click("登记到账")
        compose.onNodeWithTag("到账金额（元）").performTextReplacement("250")
        click("确认到账")
        compose.waitUntil(10000){compose.onAllNodesWithText("¥250").fetchSemanticsNodes().size>=2}
    }

    @Test fun closingCompanyReturnsToPayoutThenDashboard(){
        createProduct()
        fun toggle(label:String){
            settings();click("业务管理")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
            click(label);back()
            compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
            back();compose.waitForIdle()
        }
        toggle("结算管理")
        compose.onNodeWithTag("tab_3").performClick()
        click("结算")
        toggle("结算管理")
        compose.onNodeWithTag("tab_3").assertIsSelected()
        compose.onNodeWithTag("summary-Balance").assertIsDisplayed()
        toggle("兑现管理")
        compose.onNodeWithTag("tab_3").assertDoesNotExist()
        compose.onNodeWithTag("tab_0").assertIsSelected()
        compose.onNodeWithTag("primary-performance").assertIsDisplayed()
    }

    @Test fun switchingOffFlowWhileViewingFeesPreservesDestination(){
        createProduct()
        compose.onNodeWithTag("tab_3").performClick()
        settings();click("业务管理");click("进货管理")
        back()
        compose.waitUntil(10000){compose.onNodeWithText("客户管理").isDisplayed()}
        back()
        compose.waitUntil(10000){compose.onNodeWithTag("summary-Balance").isDisplayed()}
        compose.onNodeWithTag("tab_2").assertIsSelected()
        compose.onNodeWithTag("tab_3").assertDoesNotExist()
    }

    @Test fun rapidFeeChangesPersistLastChoice(){
        createProduct()
        settings();click("业务管理")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("兑现管理"))
        val change=compose.onNodeWithText("兑现管理").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle { repeat(6){change()} }
        compose.waitForIdle()
        back();back()
        compose.waitUntil(10000){compose.onNodeWithTag("tab_3").isDisplayed()}
        compose.onNodeWithTag("tab_3").performClick()
        compose.onNodeWithTag("summary-Balance").assertIsDisplayed()
    }

    @Test fun dynamicFees(){
        createProduct()
        settings();click("业务管理")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("兑现管理"))
        click("兑现管理")
        compose.onNodeWithTag("preview_tab_3").assertDoesNotExist()
        back();back()
        compose.waitUntil(10000){compose.onNodeWithTag("tab_2").isDisplayed()}
        compose.onNodeWithTag("tab_3").assertDoesNotExist()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_payment").assertDoesNotExist()
        compose.onNodeWithTag("entry_credit").assertDoesNotExist()
    }

    @Test fun compactBusiness(){
        createProduct()
        settings();click("业务管理");click("药店销售");click("进货管理")
        compose.onNodeWithText("保存设置").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000){compose.onNodeWithText("终端管理").isDisplayed()}
        click("终端管理")
        compose.onNodeWithText("药店").assertDoesNotExist()
        compose.onNodeWithText("新增医院").assertIsDisplayed()
        back();click("数据管理")
        compose.onNodeWithText("旧版账本").assertDoesNotExist()
        compose.onNodeWithText("有效销量").assertIsDisplayed()
        back();back()
        compose.onNodeWithContentDescription("考核设置").assertDoesNotExist()
        compose.onNodeWithTag("tab_1").performClick()
        compose.onNodeWithTag("tab_3").assertDoesNotExist()
        compose.onNodeWithText("期间纯销").assertIsDisplayed()
        compose.onNodeWithTag("tab_1").assertIsSelected()
        compose.onNodeWithText("进货").assertDoesNotExist()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_purchase").assertDoesNotExist()
        click("纯销录入")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("销量 支"))
        compose.onNodeWithText("院内").assertDoesNotExist()
        compose.onNodeWithText("院外").assertDoesNotExist()
    }

    @Test fun repeatedSettingsTapOpensOnlyOnce(){
        val action=compose.onNodeWithTag("settings").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        compose.runOnIdle {action();action()}
        compose.waitForIdle()
        compose.onNodeWithText("客户管理").assertIsDisplayed()
        back()
        compose.onNodeWithTag("settings").assertIsDisplayed()
    }

    @Test fun versionAndReleaseNotes() {
        compose.onNodeWithTag("settings").performClick()
        fun visit(name:String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
            compose.onNodeWithText(name).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        visit("版本与关于")
        val version=BuildConfig.VERSION_NAME.substringBefore("-")
        compose.waitUntil(10000){compose.onNodeWithText("检查更新").isDisplayed()}
        compose.onNodeWithText("Medtrack  "+version).assertIsDisplayed()
        compose.onNodeWithText("GitHub 仓库").assertIsDisplayed()
        compose.onNodeWithTag("GitHub 仓库地址").assertDoesNotExist()
        compose.onNodeWithText("核对已下载的 APK").assertDoesNotExist()
        compose.onNodeWithText("更新日志").assertIsDisplayed()
        compose.onNodeWithText(version).assertIsDisplayed()
        compose.onNodeWithText("1.8.9").assertDoesNotExist()
        repeat(2){compose.onNodeWithText("Medtrack  "+version).performClick()}
        compose.onNodeWithText("导出诊断日志？").assertDoesNotExist()
        compose.onNodeWithText("Medtrack  "+version).performClick()
        compose.onNodeWithText("导出诊断日志？").assertIsDisplayed()
        click("取消")
    }

    @Test fun saveAndReopen() {
        compose.onNodeWithTag("settings").performClick()
        compose.onNodeWithText("业务空间").assertDoesNotExist()
        compose.waitUntil(10000){compose.onNode(hasText("深色") and isEnabled()).isDisplayed()}
        click("深色")
        compose.waitUntil(10000){compose.onNode(hasText("深色") and isSelected()).isDisplayed()}
        back()
        compose.activityRule.scenario.recreate()
        settings()
        compose.waitUntil(10000){compose.onNode(hasText("深色") and isSelected()).isDisplayed()}
    }
}
