package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** P11: the four width classes, and the pure decisions the compact shell makes from them. */
class DesktopWindowClassTest {

    @Test
    fun boundariesBelongToTheWiderClass() {
        assertEquals(DesktopSizeClass.MINI, sizeClassFor(0f))
        assertEquals(DesktopSizeClass.MINI, sizeClassFor(360f))
        assertEquals(DesktopSizeClass.MINI, sizeClassFor(499.9f))
        assertEquals(DesktopSizeClass.COMPACT, sizeClassFor(500f))
        assertEquals(DesktopSizeClass.COMPACT, sizeClassFor(699.9f))
        assertEquals(DesktopSizeClass.MEDIUM, sizeClassFor(700f))
        assertEquals(DesktopSizeClass.MEDIUM, sizeClassFor(1099.9f))
        assertEquals(DesktopSizeClass.WIDE, sizeClassFor(1100f))
        assertEquals(DesktopSizeClass.WIDE, sizeClassFor(2560f))
    }

    @Test
    fun anUnusableWidthIsMiniNotWide() {
        assertEquals(DesktopSizeClass.MINI, sizeClassFor(Float.NaN))
        assertEquals(DesktopSizeClass.MINI, sizeClassFor(-1f))
    }

    @Test
    fun widePaddingIsExactlyTodays() {
        assertEquals(1f, DesktopSizeClassMath.pageHorizontalFactor(DesktopSizeClass.WIDE))
        val medium = DesktopSizeClassMath.pageHorizontalFactor(DesktopSizeClass.MEDIUM)
        val compact = DesktopSizeClassMath.pageHorizontalFactor(DesktopSizeClass.COMPACT)
        assertTrue(medium < 1f && compact < medium && compact > 0f)
    }

    @Test
    fun tabsShowIconsOnlyBelowMedium() {
        assertEquals(false, DesktopSizeClassMath.tabsIconOnly(DesktopSizeClass.WIDE))
        assertEquals(false, DesktopSizeClassMath.tabsIconOnly(DesktopSizeClass.MEDIUM))
        assertEquals(true, DesktopSizeClassMath.tabsIconOnly(DesktopSizeClass.COMPACT))
        assertEquals(true, DesktopSizeClassMath.tabsIconOnly(DesktopSizeClass.MINI))
    }

    @Test
    fun legacySidebarIsFullThenRailThenDrawer() {
        assertEquals(DesktopSidebarPlacement.FULL, DesktopSizeClassMath.sidebarPlacement(DesktopSizeClass.WIDE, false))
        assertEquals(DesktopSidebarPlacement.RAIL, DesktopSizeClassMath.sidebarPlacement(DesktopSizeClass.MEDIUM, false))
        assertEquals(DesktopSidebarPlacement.DRAWER, DesktopSizeClassMath.sidebarPlacement(DesktopSizeClass.COMPACT, false))
        assertEquals(DesktopSidebarPlacement.DRAWER, DesktopSizeClassMath.sidebarPlacement(DesktopSizeClass.MINI, false))
    }

    @Test
    fun modernInterfaceNeverHasASidebar() {
        for (c in DesktopSizeClass.values()) {
            assertEquals(DesktopSidebarPlacement.NONE, DesktopSizeClassMath.sidebarPlacement(c, true), "$c")
        }
    }
}
