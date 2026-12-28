package com.medtrack.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesTest {
    @Test fun trimsName() = assertEquals("我的团队", AppPreferences(" 我的团队 ").validated().spaceName)
    @Test(expected = IllegalArgumentException::class) fun rejectsBlankName() { AppPreferences("  ").validated() }
    @Test(expected = IllegalArgumentException::class) fun rejectsOversizedName() { AppPreferences("名".repeat(41)).validated() }
}
