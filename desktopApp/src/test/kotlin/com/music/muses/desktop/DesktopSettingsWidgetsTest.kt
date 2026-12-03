package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSettingsWidgetsTest {
    @Test
    fun closedGroupStaysClosedWithoutSearch() {
        assertFalse(settingsGroupExpanded(open = false, query = ""))
        assertFalse(settingsGroupExpanded(open = false, query = "   "))
    }

    @Test
    fun openGroupStaysOpenWithoutSearch() {
        assertTrue(settingsGroupExpanded(open = true, query = ""))
    }

    @Test
    fun searchForcesEveryGroupOpen() {
        assertTrue(settingsGroupExpanded(open = false, query = "blur"))
        assertTrue(settingsGroupExpanded(open = true, query = "blur"))
    }

    @Test
    fun detailOpensOnItsOwnAndWhenSearchHitsIt() {
        assertFalse(settingsDetailShown(open = false, query = "", detail = "Uses the GPU"))
        assertTrue(settingsDetailShown(open = true, query = "", detail = "Uses the GPU"))
        assertTrue(settingsDetailShown(open = false, query = "gpu", detail = "Uses the GPU"))
        assertFalse(settingsDetailShown(open = false, query = "cpu", detail = "Uses the GPU"))
    }

    @Test
    fun matchTextIncludesDetailOnlyWhenPresent() {
        assertEquals("Short", settingsMatchText("Short", null))
        assertEquals("Short", settingsMatchText("Short", ""))
        assertEquals("Short More", settingsMatchText("Short", "More"))
    }
}
