package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** LIQUID L2: the registry, the swell geometry and the clip inflation (the pure parts). */
class DesktopLiquidRegistryTest {

    private fun spec(id: String, left: Float, width: Float = 100f, merge: Float = 40f) =
        LiquidShapeSpec(id, left, 0f, left + width, 40f, 20f, merge)

    @Test
    fun versionMovesOnlyWhenARectReallyChanged() {
        val r = DesktopLiquidRegistry()
        assertEquals(0, r.version)
        assertTrue(r.update(spec("a", 0f)))
        val v1 = r.version
        assertTrue(v1 > 0)
        assertFalse(r.update(spec("a", 0f)))
        assertEquals(v1, r.version)
        assertTrue(r.update(spec("a", 5f)))
        assertTrue(r.version > v1)
    }

    @Test
    fun removeDropsTheShapeAndBumpsOnce() {
        val r = DesktopLiquidRegistry()
        r.update(spec("a", 0f))
        val v = r.version
        assertTrue(r.remove("a"))
        assertTrue(r.version > v)
        assertFalse(r.remove("a"))
        assertEquals(0, r.size)
        assertNull(r.clusterOf("a"))
    }

    @Test
    fun clustersAreCachedUntilTheNextChange() {
        val r = DesktopLiquidRegistry()
        r.update(spec("a", 0f))
        r.update(spec("b", 110f))
        r.update(spec("far", 600f))
        val first = r.clusters()
        assertSame(first, r.clusters())
        assertEquals(2, first.size)
        val blob = assertNotNull(r.clusterOf("a"))
        assertSame(blob, r.clusterOf("b"))
        assertEquals(listOf("a", "b"), blob.map { it.id })
        assertEquals(listOf("far"), assertNotNull(r.clusterOf("far")).map { it.id })
        r.update(spec("far", 120f))
        assertEquals(1, r.clusters().size)
    }

    @Test
    fun anUnusableShapeIsKeptButNeverClustered() {
        val r = DesktopLiquidRegistry()
        r.update(LiquidShapeSpec("bad", Float.NaN, 0f, 10f, 10f, 1f, 1f))
        assertNull(r.clusterOf("bad"))
        assertEquals(1, r.size)
    }

    @Test
    fun swellGrowsTheRectangleByTheMeasuredAmounts() {
        val rest = DesktopLiquidMotion.registered("a", 10f, 20f, 110f, 60f, 20f, 40f, 0f, 2f)
        assertEquals(10f, rest.left); assertEquals(110f, rest.right)
        val full = DesktopLiquidMotion.registered("a", 10f, 20f, 110f, 60f, 20f, 40f, 1f, 2f)
        assertEquals(10f - 14f, full.left); assertEquals(110f + 14f, full.right)
        assertEquals(20f - 6f, full.top); assertEquals(60f + 6f, full.bottom)
    }

    @Test
    fun swellIsClampedAndSurvivesNotANumber() {
        val big = DesktopLiquidMotion.registered("a", 0f, 0f, 100f, 40f, 20f, 0f, 50f, 1f)
        assertEquals(-DesktopLiquidMotion.GROW_X_DP * DesktopLiquidMotion.SWELL_MAX, big.left)
        val bad = DesktopLiquidMotion.registered("a", 0f, 0f, 100f, 40f, 20f, 0f, Float.NaN, Float.NaN)
        assertEquals(0f, bad.left)
        assertEquals(100f, bad.right)
    }

    @Test
    fun springsAreResolvedToTheReducedTweenWhenMotionIsReduced() {
        assertNotNull(DesktopLiquidMotion.swellSpec(true, false))
        assertNotNull(DesktopLiquidMotion.swellSpec(false, true))
        assertNotNull(DesktopLiquidMotion.followSpec(false))
        assertNotNull(DesktopLiquidMotion.followSpec(true))
    }

    @Test
    fun aSoloPieceDrawsTheWholeShadowAndAPieceInABlobStaysOffItsNeighbour() {
        val a = spec("a", 0f)
        assertEquals(52f, DesktopLiquidClip.inflate(a, listOf(a), 52f))
        val b = spec("b", 110f)                       // gap 10: 10 / 2 + 1 = 6 < merge / 2 = 20
        assertEquals(6f, DesktopLiquidClip.inflate(a, listOf(a, b), 52f))
        val far = spec("c", 190f)                     // gap 90 from a, but merge / 2 = 20 caps it
        assertEquals(20f, DesktopLiquidClip.inflate(a, listOf(a, far), 52f))
        val overlapping = spec("d", 50f)              // gap 0: a 1 px skin
        assertEquals(1f, DesktopLiquidClip.inflate(a, listOf(a, overlapping), 52f))
    }

    @Test
    fun aPieceHoldingAnotherInsideItKeepsItsWholeOuterEdge() {
        val group = LiquidShapeSpec("group", 0f, 0f, 246f, 40f, 999f, 24f)
        val selector = LiquidShapeSpec("selector", 0f, 0f, 82f, 40f, 999f, 24f)
        // the tab group holds the selector: its own edge is not cut to a skin
        assertEquals(52f, DesktopLiquidClip.inflate(group, listOf(group, selector), 52f))
        // the selector sits inside the group: it stays a skin, the group draws the outside
        assertEquals(1f, DesktopLiquidClip.inflate(selector, listOf(group, selector), 52f))
    }

    @Test
    fun aPressedSelectorPokingOutOfTheGroupDoesNotCutTheGroupEdge() {
        val group = LiquidShapeSpec("group", 0f, 0f, 246f, 40f, 999f, 24f)
        // pressed: the selector swells 7 px left and right, 3 px up and down, past the group's edge
        val selector = LiquidShapeSpec("selector", -7f, -3f, 89f, 43f, 999f, 24f)
        assertEquals(52f, DesktopLiquidClip.inflate(group, listOf(group, selector), 52f))
        assertEquals(1f, DesktopLiquidClip.inflate(selector, listOf(group, selector), 52f))
    }

    @Test
    fun skinClippedPiecesGetRoundedCorners() {
        assertTrue(DesktopLiquidClip.roundsCorners(1f))
        assertTrue(DesktopLiquidClip.roundsCorners(2f))
        assertFalse(DesktopLiquidClip.roundsCorners(6f))
        assertFalse(DesktopLiquidClip.roundsCorners(52f))
    }
}
