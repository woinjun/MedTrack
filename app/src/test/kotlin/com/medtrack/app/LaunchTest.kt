package com.medtrack.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "w360dp-h780dp", application = MedTrackApplication::class)
class LaunchTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun addCustomer() {
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_customer").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithTag("姓名 *").isDisplayed() }
        compose.onNodeWithTag("姓名 *").performTextReplacement("林示例")
        compose.onNodeWithText("新建医院").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithTag("医院名称").performTextReplacement("星河医院")
        compose.onNodeWithText("保存").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithTag("姓名 *").isDisplayed() && compose.onNodeWithText("星河医院", substring = true).isDisplayed() }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存客户"))
        compose.onNodeWithText("保存客户").assertIsDisplayed().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        try { compose.waitUntil(4000) { compose.onNodeWithText("本月新增 1",substring=true).isDisplayed() } }
        catch (failure: Throwable) { println(compose.onAllNodes(hasText("",substring=true)).printToString()); throw failure }
    }

    @Test fun addCustomerFromDashboard() {
        addCustomer()
        compose.onNodeWithText("本月新增 1",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("林示例",substring=true).isDisplayed() }
        compose.onNodeWithText("林示例",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("客户详情").isDisplayed() }
    }

    @Test fun createProduct() {
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_product").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithTag("产品名称").isDisplayed() }
        compose.onNodeWithTag("产品名称").performTextReplacement("示例产品")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存产品"))
        compose.onNodeWithText("保存产品").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithText("启用产品 1",substring=true).isDisplayed() }
    }

    @Test fun recordSalesFromDashboard() {
        addCustomer()
        createProduct()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_sales").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithText("每日销量").isDisplayed() }
        fun pick(field:String,choice:String) {
            compose.onNodeWithText(field).performClick()
            compose.waitUntil(6000) { compose.onNodeWithText(choice).isDisplayed() }
            compose.onNodeWithText(choice).performClick()
            compose.waitForIdle()
        }
        pick("客户","林示例 · 星河医院")
        pick("产品","示例产品 · 盒")
        pick("销售渠道","院内渠道")
        compose.onNodeWithTag("销量 盒").performTextReplacement("30")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
        compose.onNodeWithText("保存销量").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onAllNodesWithText("30 盒").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tile_SALES").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("本月销量明细").isDisplayed()}
        compose.onNodeWithText("30 盒").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(hasTestTag("main_pager"))).performScrollToNode(hasTestTag("tile_TREND"))
        compose.onNodeWithTag("tile_TREND").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithText("图表单位 · 盒").isDisplayed()}
        compose.onNodeWithText("30 盒").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("销量统计与明细").isDisplayed() }
        compose.onNodeWithText("销量统计与明细").performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("计入销量").isDisplayed() }
        compose.onAllNodesWithText("30 盒").onFirst().assertIsDisplayed()
    }

    private fun recordAdvance() {
        addCustomer()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_payment").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithTag("付款金额（元）").isDisplayed()}
        compose.onNodeWithText("客户").performClick()
        compose.waitUntil(6000) {compose.onNodeWithText("林示例 · 星河医院").isDisplayed()}
        compose.onNodeWithText("林示例 · 星河医院").performClick()
        compose.onNodeWithTag("付款金额（元）").performTextReplacement("2000")
        compose.onNodeWithText("支付方式").performClick()
        compose.waitUntil(6000) {compose.onNodeWithText("现金").isDisplayed()}
        compose.onNodeWithText("现金").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("记录付款"))
        compose.onNodeWithTag("合同、审批或业务依据").performTextReplacement("测试合同")
        compose.onNodeWithText("记录付款").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithTag("tab_2").isDisplayed()}
        compose.onNodeWithTag("tab_2").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("¥2000.00").isDisplayed()}
        compose.onNodeWithText("全部单据与预付款抵扣").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("实际付款 ¥2000.00",substring=true).isDisplayed()}
    }

    @Test fun paymentWithoutExpense() {recordAdvance()}

    @Test fun settleFromAdvance() {
        recordAdvance()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_expense").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithTag("费用金额（元）").isDisplayed()}
        compose.onNodeWithText("客户").performClick()
        compose.waitUntil(6000) {compose.onNodeWithText("林示例 · 星河医院").isDisplayed()}
        compose.onNodeWithText("林示例 · 星河医院").performClick()
        compose.onNodeWithTag("费用金额（元）").performTextReplacement("600")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("费用类型"))
        compose.onNodeWithText("费用类型").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithText("讲课费").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("确认费用"))
        compose.onNodeWithTag("服务或活动说明").performTextReplacement("示例活动")
        compose.onNodeWithTag("合同、审批或业务依据").performTextReplacement("测试合同")
        compose.onNodeWithText("确认费用").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithText("全部单据与预付款抵扣").isDisplayed()}
        compose.onNodeWithText("全部单据与预付款抵扣").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("应结算 ¥600.00",substring=true).isDisplayed()}
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("使用预付款"))
        compose.onNodeWithText("使用预付款").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithText("付款").performClick()
        compose.onNodeWithText("现金 · 余 ¥2000.00",substring=true).performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("确认抵扣"))
        compose.onNodeWithText("确认抵扣").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {!compose.onNodeWithText("确认抵扣").isDisplayed()}
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.waitUntil(10000) {compose.onNodeWithText("预付款 ¥1400.00",substring=true).isDisplayed()}
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("¥1400.00").isDisplayed()}
        compose.onNodeWithText("累计实际付款 ¥2000.00").assertIsDisplayed()
    }

    @Test fun dragWidgetAndChangeFont() {
        compose.onNodeWithTag("settings").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("看板组件与个性化"))
        compose.onNodeWithText("看板组件与个性化").performClick()
        compose.waitUntil(10000) {compose.onNodeWithContentDescription("拖动年度销量").isDisplayed()}
        fun centerY(name:String)=compose.onNodeWithContentDescription("拖动"+name).fetchSemanticsNode().boundsInRoot.center.y
        val distance=centerY("年度销量")-centerY("本月销量")
        compose.onNodeWithContentDescription("拖动本月销量").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(androidx.compose.ui.geometry.Offset(0f,distance))
            up()
        }
        compose.waitUntil(10000) {centerY("年度销量")<centerY("本月销量")}
        compose.onNodeWithText("字体大小").performClick()
        compose.onNodeWithText("特大 130%").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("特大 130%  ▾").isDisplayed()}
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(10000) {compose.onNodeWithTag("tile_YEAR").isDisplayed()}
        compose.onNodeWithTag("tile_SALES").assertIsDisplayed()
    }

    @Test fun customizeDashboard() {
        compose.onNodeWithTag("tile_SALES").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("本月销量明细").isDisplayed()}
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("settings").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("看板组件与个性化"))
        compose.onNodeWithText("看板组件与个性化").performClick()
        compose.waitUntil(10000) {compose.onNodeWithContentDescription("隐藏本月销量").isDisplayed()}
        compose.onNodeWithContentDescription("隐藏本月销量").performClick()
        compose.waitUntil(10000) {compose.onNodeWithContentDescription("显示本月销量").isDisplayed()}
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) {compose.onNodeWithContentDescription("显示本月销量").isDisplayed()}
        compose.onNodeWithText("恢复默认").performClick()
        compose.onNodeWithText("恢复").performClick()
        compose.waitUntil(10000) {compose.onNodeWithContentDescription("隐藏本月销量").isDisplayed()}
        compose.onNodeWithText("默认周期").performClick()
        compose.onNodeWithText("上月").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("上月  ▾").isDisplayed()}
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("上月销量").isDisplayed()}
    }

    @Test fun dataAndSecurityNavigation() {
        compose.onNodeWithTag("settings").performClick()
        fun visit(name:String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
            compose.onNodeWithText(name).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        visit("数据管理")
        compose.onNodeWithText("数据安全检查").performClick()
        compose.waitUntil(10000) {compose.onNodeWithText("检查通过",substring=true).isDisplayed()}
        compose.onNodeWithText("知道了").performClick()
        compose.onNodeWithText("加密备份与恢复").performClick()
        compose.onNodeWithText("创建加密备份").assertIsNotEnabled()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        visit("安全与隐私")
        compose.onNodeWithTag("应用密码（至少 6 位）").performTextReplacement("test-password")
        compose.onNodeWithTag("确认密码").performTextReplacement("test-password")
        visit("启用应用锁")
        compose.waitUntil(20000) {com.medtrack.data.Protection(compose.activity).enabled}
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) {compose.onNodeWithText("应用已锁定").isDisplayed()}
        compose.onNodeWithTag("add").assertDoesNotExist()
        compose.onNodeWithTag("应用密码").performTextReplacement("test-password")
        compose.onNodeWithText("解锁").performClick()
        compose.waitUntil(20000) {!compose.onNodeWithText("应用已锁定").isDisplayed()}
    }

    @Test fun versionAndReleaseNotes() {
        compose.onNodeWithTag("settings").performClick()
        fun visit(name:String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
            compose.onNodeWithText(name).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }
        visit("版本与关于")
        compose.onNodeWithText("MedTrack "+BuildConfig.VERSION_NAME).assertIsDisplayed()
        compose.onNodeWithTag("GitHub 仓库地址").performTextReplacement("https://invalid.example/a/b")
        compose.onNodeWithText("保存地址").assertIsNotEnabled()
        visit("更新日志")
        compose.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
    }

    @Test fun saveAndReopen() {
        compose.onNodeWithTag("settings").performClick()
        val saved = "当前设置已保存到本机"
        compose.waitUntil(10000) { compose.onNodeWithText(saved).isDisplayed() }
        compose.onNode(hasSetTextAction()).performTextReplacement("  星河示例  ")
        compose.onNodeWithText("深色").performClick()
        compose.onNodeWithText("保存设置").assertIsEnabled().performClick()
        compose.waitUntil(10000) { compose.onNodeWithText(saved).isDisplayed() }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("星河示例").assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10000) { compose.onNodeWithText("星河示例").isDisplayed() }
        compose.onNodeWithTag("settings").performClick()
        compose.onNodeWithText("深色").assertIsSelected()
    }
}
