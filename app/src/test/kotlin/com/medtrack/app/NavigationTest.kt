package com.medtrack.app

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.medtrack.designsystem.MedTrackTheme
import com.medtrack.feature.main.MainState
import com.medtrack.feature.main.MedTrackApp
import com.medtrack.model.ThemeMode
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Real path operations are needed for pointer hit tests inside continuous G2 outlines.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "w412dp-h892dp", application = Application::class)
class NavigationTest {
    @get:Rule val compose = createComposeRule()
    @Test @Config(qualifiers = "w320dp-h600dp")
    fun largeFontOnCompactWidth() {
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 1.5f)) {
                MedTrackTheme(ThemeMode.DARK) { MedTrackApp(MainState(loaded=true), {}) }
            }
        }
        compose.waitUntil(10000){compose.onNodeWithTag("tab_3").isDisplayed()}
        for (i in 0..3) compose.onNodeWithTag("tab_$i").assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithTag("settings").performClick()
        compose.onNodeWithText("深色").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("版本与关于"))
        compose.onNodeWithText("版本与关于").assertIsDisplayed()
    }
    @Test fun swipeKeepsAddAboveNavigationAndSettingsAtTopRight() {
        compose.setContent { MedTrackTheme(ThemeMode.DARK) { MedTrackApp(MainState(loaded = true), {}) } }
        compose.waitUntil(10000){compose.onNodeWithTag("tab_1").isDisplayed()}
        for (tab in listOf(0, 1, 2, 3, 2)) {
            val selected = compose.onNode(isSelected() and hasTestTag("tab_3")).isDisplayed()
            if (tab != 0) compose.onNodeWithTag("main_pager").performTouchInput {
                if (selected) swipeRight() else swipeLeft()
            }
            compose.onNodeWithTag("tab_$tab").assertIsSelected()
            val plus = compose.onNodeWithTag("add").fetchSemanticsNode().boundsInRoot
            val gear = compose.onNodeWithTag("settings").fetchSemanticsNode().boundsInRoot
            val bottom = compose.onNodeWithTag("tab_3").fetchSemanticsNode().boundsInRoot
            val pager = compose.onNodeWithTag("main_pager").fetchSemanticsNode().boundsInRoot
            assertTrue(plus.bottom <= bottom.top && plus.center.y > pager.center.y)
            assertTrue(gear.bottom <= pager.top && gear.center.x > pager.center.x && plus.center.x > pager.center.x)
        }
    }
    @Test fun fourTabsHaveFloatingAddAndSettingsHasNoEntryGroup() {
        compose.setContent { MedTrackTheme(ThemeMode.LIGHT) { MedTrackApp(MainState(loaded = true), {}) } }
        compose.waitUntil(10000){compose.onNodeWithTag("tab_1").isDisplayed()}
        for (tab in 0..3) {
            compose.onNodeWithTag("tab_$tab").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("add").assertIsDisplayed()
            compose.onNodeWithTag("settings").assertIsDisplayed()
        }
        compose.onNodeWithTag("settings").performClick()
        compose.onNodeWithTag("add").assertDoesNotExist()
        compose.onNodeWithText("新增录入").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("tab_3").assertIsSelected()
    }
    @Test fun paymentEntryNeedsProductAndReturnsToSales() {
        val db=androidx.room.Room.inMemoryDatabaseBuilder(androidx.test.core.app.ApplicationProvider.getApplicationContext(),com.medtrack.database.MedTrackDatabase::class.java).build()
        val contacts=com.medtrack.data.ContactRepository(db)
        val visible=androidx.compose.runtime.mutableStateOf(true)
        try {
        compose.setContent { if(visible.value) MedTrackTheme(ThemeMode.LIGHT) { MedTrackApp(MainState(loaded = true), {},contacts,sales=com.medtrack.data.SalesRepository(db)) } }
        compose.waitUntil(10000){compose.onNodeWithTag("tab_1").isDisplayed()}
        compose.onNodeWithTag("tab_1").performClick()
        compose.onNodeWithTag("add").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("entry_payment").assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.waitUntil(10000) {compose.onNodeWithText("新增产品").isDisplayed()}
        compose.onNodeWithText("还没有产品", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("tab_1").assertIsSelected()
        } finally {
            compose.runOnIdle {visible.value=false}
            compose.waitForIdle()
            db.close()
        }
    }
}
