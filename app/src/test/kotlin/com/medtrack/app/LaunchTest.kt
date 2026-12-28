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

    @Test fun addCustomerFromDashboard() {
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
        compose.onNodeWithText("本月新增 1",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("林示例",substring=true).isDisplayed() }
        compose.onNodeWithText("林示例",substring=true).performClick()
        compose.waitUntil(10000) { compose.onNodeWithText("客户详情").isDisplayed() }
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
