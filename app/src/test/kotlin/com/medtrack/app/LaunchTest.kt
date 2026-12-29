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

    private fun click(text:String) {
        compose.waitUntil(10000){compose.onNodeWithText(text).isDisplayed()}
        compose.onNodeWithText(text).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
    }
    private fun back() {
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
    }
    private fun settings() {compose.onNodeWithTag("settings").performClick()}
    private fun addCustomer() {
        settings();click("客户管理");click("新增客户")
        compose.waitUntil(10000) { compose.onNodeWithTag("姓名 *").isDisplayed() }
        compose.onNodeWithTag("姓名 *").performTextReplacement("林示例")
        compose.onNodeWithText("新建医院").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithTag("医院名称").performTextReplacement("星河医院")
        compose.onNodeWithText("保存").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithTag("姓名 *").isDisplayed() && compose.onNodeWithText("星河医院", substring = true).isDisplayed() }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存客户"))
        compose.onNodeWithText("保存客户").assertIsDisplayed().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000){compose.onNodeWithText("客户档案").isDisplayed()}
        back();back()
    }

    @Test fun addCustomerFromSettings() {
        addCustomer()
        settings();click("客户管理");click("客户档案")
        compose.waitUntil(10000) { compose.onNodeWithText("林示例",substring=true).isDisplayed() }
        compose.onNodeWithText("林示例",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("客户详情").isDisplayed() }
    }

    @Test fun createProduct() {
        settings();click("产品管理");click("新增产品")
        compose.waitUntil(10000) { compose.onNodeWithTag("产品名称").isDisplayed() }
        compose.onNodeWithTag("产品名称").performTextReplacement("示例产品")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存产品"))
        compose.onNodeWithText("保存产品").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) {compose.onNodeWithText("示例产品 · 盒").isDisplayed()}
        back();back()
    }

    @Test fun recordSalesFromDashboard() {
        addCustomer()
        createProduct()
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_sales").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onNodeWithText("每日销量").isDisplayed() }
        fun pick(field:String,choice:String) {
            compose.onNodeWithText(field).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            compose.waitUntil(6000) { compose.onNodeWithText(choice).isDisplayed() }
            compose.onNodeWithText(choice).performClick()
            compose.waitForIdle()
        }
        pick("客户","林示例")
        pick("产品","示例产品 · 盒")
        pick("销售渠道","院内渠道")
        compose.onNodeWithTag("销量 盒").performTextReplacement("30")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("保存销量"))
        compose.onNodeWithText("保存销量").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(10000) { compose.onAllNodesWithText("30 盒").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tab_1").performClick()
        compose.waitUntil(10000){compose.onNodeWithText("1　星河医院").isDisplayed()}
        click("1　星河医院")
        compose.onNodeWithText("1　林示例").assertIsDisplayed()
        compose.onNodeWithContentDescription("上个月").performClick()
        compose.onNodeWithText("暂无销量").assertIsDisplayed()
    }

    private fun openAccount(){
        compose.onNodeWithText("结算明细").assertDoesNotExist()
        click("星河医院")
        click("林示例")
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
        openAccount()
        compose.waitUntil(10000) {compose.onNodeWithText("实际付款 ¥2000.00",substring=true).isDisplayed()}
    }

    @Test fun paymentWithoutExpense() {recordAdvance()}

    @Test fun settleFromAdvance() {
        recordAdvance()
        back();back()
        settings();click("费用管理");click("登记业务费用")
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
        compose.waitUntil(10000){compose.onNodeWithText("登记业务费用").isDisplayed()}
        back();back();openAccount()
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
        back()
        compose.onNodeWithText("应结 ¥600.00　已结 ¥600.00").assertIsDisplayed()
    }

    @Test fun compactEntries(){
        compose.onNodeWithTag("add").performClick()
        compose.onNodeWithTag("entry_sales").assertIsDisplayed()
        compose.onNodeWithTag("entry_payment").assertIsDisplayed()
        compose.onNodeWithTag("entry_customer").assertDoesNotExist()
        compose.onNodeWithTag("entry_product").assertDoesNotExist()
        compose.onNodeWithTag("entry_expense").assertDoesNotExist()
    }
    @Test fun changeGoal(){
        compose.onNodeWithTag("editGoal").performClick()
        compose.onNodeWithTag("目标（盒）").performTextReplacement("123")
        click("保存")
        compose.waitUntil(10000){compose.onNodeWithText("123 盒").isDisplayed()}
        compose.onNodeWithTag("editGoal").performClick()
        compose.onNodeWithTag("目标（盒）").performTextReplacement("456")
        click("保存")
        compose.waitUntil(10000){compose.onNodeWithText("456 盒").isDisplayed()}
    }
    @Test fun batchImport(){
        settings();click("客户管理");click("批量新增客户")
        compose.onNode(hasSetTextAction()).performTextReplacement("林一，星河医院，内科\n林一，星河医院，内科\n王二，蓝天医院，外科")
        compose.onNodeWithText("Excel / CSV 导入").assertDoesNotExist()
        click("检查并预览");click("确认新增 2 人")
        compose.waitUntil(10000){compose.onNodeWithText("已新增 2 位客户").isDisplayed()}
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
