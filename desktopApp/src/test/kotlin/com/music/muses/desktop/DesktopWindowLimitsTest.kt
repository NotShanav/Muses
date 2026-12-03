package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** P10: the window minimum is small enough for real snaps, and lives in one place. */
class DesktopWindowLimitsTest {

    private class Screen(val widthPx: Int, val heightPx: Int, val scale: Double) {
        val work = DisplayRect(0, 0, widthPx, heightPx)
        override fun toString(): String = "${widthPx}x$heightPx@${(scale * 100).toInt()}%"
    }

    private val laptop1366 = Screen(1366, 728, 1.0)
    private val laptop1366At125 = Screen(1366, 728, 1.25)
    private val fullHd125 = Screen(1920, 1040, 1.25)
    private val fullHd150 = Screen(1920, 1040, 1.5)
    private val qhd150 = Screen(2560, 1400, 1.5)
    private val all = listOf(laptop1366, laptop1366At125, fullHd125, fullHd150, qhd150)

    private fun half(s: Screen) = DesktopWindowLimits.fitsSnap(s.work, s.scale, 2, 1)
    private fun third(s: Screen) = DesktopWindowLimits.fitsSnap(s.work, s.scale, 3, 1)
    private fun quarter(s: Screen) = DesktopWindowLimits.fitsSnap(s.work, s.scale, 2, 2)

    @Test
    fun theLimitsAre420By320Dp() {
        assertEquals(420.0, DesktopWindowLimits.MIN_WIDTH_DP)
        assertEquals(320.0, DesktopWindowLimits.MIN_HEIGHT_DP)
        val floor = DesktopWindowLimits.floorSize(1.5)
        assertEquals(630, floor.width)
        assertEquals(480, floor.height)
    }

    @Test
    fun minimumSizeAndTheEdgePanelFloorShareTheSameNumbers() {
        // A work area wide enough for the floor: minimumSize is exactly the floor at that scale.
        for (s in all) {
            val min = DesktopDisplayGeometry.minimumSize(s.work, s.scale)
            val floor = DesktopWindowLimits.floorSize(s.scale)
            assertEquals(floor, min, "$s")
        }
    }

    @Test
    fun theMinimumNeverExceedsAHalfWidthSnapOnAnyListedScreen() {
        for (s in all) {
            val min = DesktopDisplayGeometry.minimumSize(s.work, s.scale)
            assertTrue(min.width <= s.work.width / 2, "$s: min ${min.width} > half ${s.work.width / 2}")
            assertTrue(half(s), "$s half snap must fit")
        }
    }

    @Test
    fun halfSnapsFitEverywhere() {
        for (s in all) assertTrue(half(s), "$s")
    }

    @Test
    fun thirdSnaps() {
        assertTrue(third(laptop1366), "$laptop1366") // 455 px >= 420 px
        assertFalse(third(laptop1366At125), "$laptop1366At125") // 455 px < 525 px: about 364 dp
        assertTrue(third(fullHd125), "$fullHd125") // 640 px >= 525 px
        assertTrue(third(fullHd150), "$fullHd150") // 640 px >= 630 px, just
        assertTrue(third(qhd150), "$qhd150") // 853 px >= 630 px
    }

    @Test
    fun quarterSnaps() {
        assertTrue(quarter(laptop1366), "$laptop1366") // 683 x 364 px vs 420 x 320
        assertFalse(quarter(laptop1366At125), "$laptop1366At125") // 364 px high < 400 px: about 291 dp
        assertTrue(quarter(fullHd125), "$fullHd125") // 960 x 520 px vs 525 x 400
        assertTrue(quarter(fullHd150), "$fullHd150") // 960 x 520 px vs 630 x 480
        assertTrue(quarter(qhd150), "$qhd150") // 1280 x 700 px vs 630 x 480
    }

    @Test
    fun noSnapIsTrueForAGridThatDoesNotExist() {
        assertFalse(DesktopWindowLimits.fitsSnap(fullHd150.work, 1.5, 0, 1))
        assertFalse(DesktopWindowLimits.fitsSnap(fullHd150.work, 1.5, 1, 0))
        assertTrue(DesktopWindowLimits.fitsSnap(fullHd150.work, 1.5, 1, 1))
    }

    @Test
    fun anOldSavedWindowIsStillClampedIntoTheWorkArea() {
        // A saved 1220 x 800 dp window on a 1366 x 728 screen at 125%: it ends inside the work area,
        // and the lower minimum does not let it be smaller than the new floor.
        val s = laptop1366At125
        val min = DesktopDisplayGeometry.minimumSize(s.work, s.scale)
        val saved = DisplayRect(300, 200, 1525, 1000)
        val fixed = DesktopDisplayGeometry.clampToWorkArea(saved, s.work, min.width, min.height)
        assertTrue(fixed.x >= 0 && fixed.y >= 0 && fixed.right <= s.work.right && fixed.bottom <= s.work.bottom, "$fixed")
        val tiny = DesktopDisplayGeometry.clampToWorkArea(DisplayRect(0, 0, 100, 100), s.work, min.width, min.height)
        assertEquals(min.width, tiny.width)
        assertEquals(min.height, tiny.height)
    }
}
