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
