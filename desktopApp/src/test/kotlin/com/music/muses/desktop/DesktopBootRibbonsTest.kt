package com.music.muses.desktop

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** BOOT B1 (part 2): ribbon counts, clock, shapes and wipe geometry. Pure only: no Path, no Skia, no window. */
class DesktopBootRibbonsTest {

    private fun near(a: Float, b: Float, eps: Float = 1e-4f): Boolean = abs(a - b) <= eps

    @Test
    fun speedIsSanitised() {
        assertEquals(0f, bootRibbonSpeed(Float.NaN))
        assertEquals(0f, bootRibbonSpeed(-2f))
        assertEquals(1f, bootRibbonSpeed(9f))
        assertEquals(0.4f, bootRibbonSpeed(0.4f))
    }

    @Test
    fun rateNeverDecreasesWithSpeed() {
        var prev: Float = bootRibbonRate(0f)
        for (i in 1..100) {
            val now: Float = bootRibbonRate(i / 100f)
            assertTrue(now >= prev, "rate went down at step $i")
            prev = now
        }
        assertTrue(bootRibbonRate(1f) > bootRibbonRate(0f) * 3f, "fast end is clearly faster")
    }

    @Test
    fun ribbonCountRisesFromThreeToTwelve() {
        fun visible(speed: Float): Int = (0 until BOOT_RIBBON_MAX).count { bootRibbonVisibility(speed, it) > 0f }
        assertEquals(3, visible(0f))
        assertEquals(12, (0 until BOOT_RIBBON_MAX).count { bootRibbonVisibility(1f, it) == 1f })
        var prev = 0
        for (i in 0..100) {
            val n: Int = visible(i / 100f)
            assertTrue(n >= prev, "visible count went down at step $i")
            prev = n
        }
        for (i in 0 until BOOT_RIBBON_MAX) assertTrue(bootRibbonVisibility(0.37f, i) in 0f..1f)
    }

    @Test
    fun clockIntegratesSpeedSmoothly() {
        val c = BootRibbonClock()
        assertEquals(0f, c.advance(0f, 0f))
        val a: Float = c.advance(1f, 0f)
        assertTrue(near(a, bootRibbonRate(0f) * 0.25f), "a one second jump is capped at 0.25 s")
        val b: Float = c.advance(1.1f, 1f)
        assertTrue(b > a)
        assertTrue(near(b - a, 0.1f * bootRibbonRate(1f)))
    }

    @Test
    fun clockIgnoresBackwardsAndBrokenInput() {
        val c = BootRibbonClock()
        c.advance(5f, 0.5f)
        val t1: Float = c.advance(5.1f, 0.5f)
        assertEquals(t1, c.advance(4.0f, 0.5f), "going back adds nothing")
        assertEquals(t1, c.advance(Float.NaN, 0.5f))
        assertEquals(t1, c.advance(Float.POSITIVE_INFINITY, 0.5f))
        assertEquals(t1, c.advance(4.0f, 0.5f), "same phase twice adds nothing")
        assertTrue(c.advance(4.1f, 0.5f) > t1, "time moving on after a reset still counts")
    }

    @Test
    fun hashIsDeterministicAndInRange() {
        for (i in 0 until 500) {
            val u: Float = bootUnit(i)
            assertTrue(u >= 0f && u < 1f)
            assertEquals(u, bootUnit(i))
        }
        assertTrue((0 until 50).map { bootUnit(it) }.toSet().size > 40, "not constant")
    }

    @Test
    fun specsAreStableAndInRange() {
        for (index in 0 until BOOT_RIBBON_MAX) {
            assertEquals(bootRibbonSpec(index, 3), bootRibbonSpec(index, 3))
            assertTrue(bootRibbonRateFactor(index) in 0.75f..1.25f)
            assertTrue(bootRibbonOffset(index) in 0f..1f)
            for (cycle in 0..5) {
                val s: BootRibbonSpec = bootRibbonSpec(index, cycle)
                assertEquals(if (index % 2 == 0) 1 else -1, s.direction)
                assertTrue(s.lane in 0.08f..0.92f)
                assertTrue(s.thickness in 0.05f..0.16f)
                assertTrue(s.length in 0.45f..0.9f)
                assertTrue(s.amplitude in 0.04f..0.2f)
            }
        }
        assertTrue(bootRibbonSpec(0, 1) != bootRibbonSpec(0, 2), "a new pass looks different")
    }

    @Test
    fun outlineHasTheDocumentedLayoutAndTapers() {
        val n = 20
        for (dir in listOf(0, 1)) {
            val spec: BootRibbonSpec = bootRibbonSpec(dir, 4)
            for (pos in listOf(0f, 0.3f, 0.5f, 0.99f, 1f)) {
                val pts: FloatArray = bootRibbonOutline(spec, pos, 1920f, 1080f, n)
                assertEquals(4 * (n + 1), pts.size)
                assertTrue(pts.all { it.isFinite() })
                // tail and head: upper and lower edge meet
                assertTrue(near(pts[0], pts[2 * (2 * n + 1)]) && near(pts[1], pts[2 * (2 * n + 1) + 1]), "tail closes")
                assertTrue(near(pts[2 * n], pts[2 * (n + 1)]) && near(pts[2 * n + 1], pts[2 * (n + 1) + 1]), "head closes")
                // the upper edge is never below the lower edge
                for (k in 0..n) {
                    val top: Float = pts[2 * k + 1]
                    val bottom: Float = pts[2 * (2 * n + 1 - k) + 1]
                    assertTrue(top <= bottom + 1e-3f, "edges cross at $k")
                }
            }
        }
    }

    @Test
    fun ribbonIsOffscreenAtTheEndsOfItsPass() {
        val spec: BootRibbonSpec = bootRibbonSpec(0, 0)   // left to right
        val start: FloatArray = bootRibbonOutline(spec, 0f, 1000f, 500f, 12)
        for (i in 0 until start.size / 2) assertTrue(start[2 * i] <= 1e-3f, "starts left of the box")
        val end: FloatArray = bootRibbonOutline(spec, 1f, 1000f, 500f, 12)
        for (i in 0 until end.size / 2) assertTrue(end[2 * i] >= 1000f - 1e-3f, "ends right of the box")
        val back: BootRibbonSpec = bootRibbonSpec(1, 0)   // right to left
        val s2: FloatArray = bootRibbonOutline(back, 0f, 1000f, 500f, 12)
        for (i in 0 until s2.size / 2) assertTrue(s2[2 * i] >= 1000f - 1e-3f, "starts right of the box")
    }

    @Test
    fun outlineSurvivesBadInput() {
        val spec: BootRibbonSpec = bootRibbonSpec(2, 2)
        assertTrue(bootRibbonOutline(spec, Float.NaN, 100f, 100f, 1).all { it.isFinite() })
        assertTrue(bootRibbonOutline(spec, 5f, 100f, 100f, 0).all { it.isFinite() })
    }

    @Test
    fun wipeStartsEmptyAndEndsFull() {
        for (variant in listOf(-5, -1, 0, 1, 2, 3, 4, 99)) {
            val axis: Float = bootWipeAxisLength(1600f, 900f, variant)
            val cross: Float = if (((variant % 4) + 4) % 4 < 2) 900f else 1600f
            val empty: List<BootWipeBand> = bootWipeBands(1600f, 900f, 0f, variant)
            assertEquals(BOOT_WIPE_BANDS, empty.size)
            for (b in empty) assertTrue(b.front <= 0f && b.front - b.bulge <= 0f, "nothing reaches in at 0")
            val full: List<BootWipeBand> = bootWipeBands(1600f, 900f, 1f, variant)
            for (b in full) assertTrue(b.front - b.bulge >= axis - 1e-3f, "stripe passes the far edge at 1")
            // stripes overlap and cover the whole cross range
            assertTrue(full.first().c0 <= 0f && full.last().c1 >= cross - 1e-3f, "covers 0..cross")
            for (i in 1 until full.size) assertTrue(full[i].c0 <= full[i - 1].c1, "no gap between stripes")
        }
    }

    @Test
    fun wipeAxisFollowsTheVariant() {
        assertEquals(1600f, bootWipeAxisLength(1600f, 900f, 0))
        assertEquals(1600f, bootWipeAxisLength(1600f, 900f, 1))
        assertEquals(900f, bootWipeAxisLength(1600f, 900f, 2))
        assertEquals(900f, bootWipeAxisLength(1600f, 900f, 3))
        assertEquals(900f, bootWipeAxisLength(1600f, 900f, 6))
        assertEquals(1600f, bootWipeAxisLength(1600f, 900f, -4))
    }

    @Test
    fun wipeNeverGoesBackwardsAndStaggersStripes() {
        var prev: List<Float> = bootWipeBands(800f, 600f, 0f, 0).map { it.front }
        for (i in 1..200) {
            val now: List<Float> = bootWipeBands(800f, 600f, i / 200f, 0).map { it.front }
            for (k in now.indices) assertTrue(now[k] >= prev[k], "stripe $k went backwards at step $i")
            prev = now
        }
        val mid: List<BootWipeBand> = bootWipeBands(800f, 600f, 0.5f, 0)
        assertTrue(mid.first().front > mid.last().front, "first stripe leads the last")
        for (i in 1 until mid.size) assertTrue(mid[i].front <= mid[i - 1].front, "cascade order")
    }

    @Test
    fun wipeHandlesBadInput() {
        assertTrue(bootWipeBands(0f, 100f, 0.5f, 0).isEmpty())
        assertTrue(bootWipeBands(100f, -1f, 0.5f, 0).isEmpty())
        assertTrue(bootWipeBands(Float.NaN, 100f, 0.5f, 0).isEmpty())
        assertEquals(bootWipeBands(100f, 100f, 0f, 0), bootWipeBands(100f, 100f, Float.NaN, 0))
        assertEquals(bootWipeBands(100f, 100f, 1f, 0), bootWipeBands(100f, 100f, 42f, 0))
    }
}
