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
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("销量统计与明细").isDisplayed() }
        compose.onNodeWithText("销量统计与明细").performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("计入销量").isDisplayed() }
        compose.onAllNodesWithText("30 盒").onFirst().assertIsDisplayed()
    }

    @Test fun paymentWithoutExpense() {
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
