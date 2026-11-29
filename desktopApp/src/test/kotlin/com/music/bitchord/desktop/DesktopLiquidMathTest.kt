package com.music.bitchord.desktop

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** LIQUID L1: clustering, distance field, uniform packing and input validation. */
class DesktopLiquidMathTest {

    private fun shape(id: String, left: Float, top: Float = 0f, width: Float = 100f, height: Float = 40f, merge: Float = 40f) =
        LiquidShapeSpec(id, left, top, left + width, top + height, radius = 20f, merge = merge)

    private fun near(expected: Float, actual: Float, tol: Float = 1e-3f) =
        assertTrue(abs(expected - actual) <= tol, "expected $expected but was $actual")

    @Test
    fun closeShapesJoinOneCluster() {
        val c = DesktopLiquidMath.clusters(listOf(shape("a", 0f), shape("b", 110f))) // gap 10 < 40
        assertEquals(1, c.size)
        assertEquals(listOf("a", "b"), c[0].map { it.id })
    }

    @Test
    fun farShapesStaySeparate() {
        val c = DesktopLiquidMath.clusters(listOf(shape("a", 0f), shape("b", 200f))) // gap 100
        assertEquals(2, c.size)
    }

    @Test
    fun chainJoinsThroughAMiddleShape() {
        val c = DesktopLiquidMath.clusters(listOf(shape("a", 0f), shape("c", 260f), shape("b", 130f)))
        assertEquals(1, c.size)
        assertEquals(3, c[0].size)
    }

    @Test
    fun aClusterNeverHoldsMoreThanFour() {
        val five = (0 until 5).map { shape("s$it", it * 110f) }
        val c = DesktopLiquidMath.clusters(five)
        assertTrue(c.all { it.size <= 4 })
        assertEquals(5, c.sumOf { it.size })
        assertEquals(2, c.size)
    }

    @Test
    fun largerMergeOfEitherShapeCounts() {
        val c = DesktopLiquidMath.clusters(listOf(shape("a", 0f, merge = 0f), shape("b", 150f, merge = 60f))) // gap 50 < 60
        assertEquals(1, c.size)
    }

    @Test
    fun touchingWithZeroMergeDoesNotJoin() {
        val c = DesktopLiquidMath.clusters(listOf(shape("a", 0f, merge = 0f), shape("b", 100f, merge = 0f)))
        assertEquals(2, c.size)
    }

    @Test
    fun unusableShapesAreDropped() {
        val bad = LiquidShapeSpec("bad", Float.NaN, 0f, 10f, 10f, 2f, 5f)
        val empty = LiquidShapeSpec("empty", 5f, 5f, 5f, 5f, 0f, 0f)
        val c = DesktopLiquidMath.clusters(listOf(bad, shape("ok", 0f), empty))
        assertEquals(1, c.size)
        assertEquals("ok", c[0][0].id)
        assertTrue(DesktopLiquidMath.clusters(emptyList()).isEmpty())
    }

    @Test
    fun sdRoundBoxKnownValues() {
        // box centred at 0,0, half size 50 x 25, corner 10
        near(-25f, DesktopLiquidMath.sdRoundBox(0f, 0f, 0f, 0f, 50f, 25f, 10f))
        near(10f, DesktopLiquidMath.sdRoundBox(60f, 0f, 0f, 0f, 50f, 25f, 10f))
        near(0f, DesktopLiquidMath.sdRoundBox(50f, 0f, 0f, 0f, 50f, 25f, 10f))
        near(0f, DesktopLiquidMath.sdRoundBox(0f, -25f, 0f, 0f, 50f, 25f, 10f))
        // past the round corner: distance from the corner circle centre (40,15) minus the radius
        near(kotlin.math.sqrt(20f * 20f + 20f * 20f) - 10f, DesktopLiquidMath.sdRoundBox(60f, 35f, 0f, 0f, 50f, 25f, 10f))
    }

    @Test
    fun smoothMinKnownValues() {
        near(3f, DesktopLiquidMath.smoothMin(3f, 50f, 10f))   // far apart: plain min
        near(-4f, DesktopLiquidMath.smoothMin(80f, -4f, 10f))
        near(-2.5f, DesktopLiquidMath.smoothMin(0f, 0f, 10f)) // equal: dips by k / 4
        assertTrue(DesktopLiquidMath.smoothMin(1f, 2f, 10f) < 1f)
    }

    @Test
    fun fieldOfTwoShapesIsAtLeastAsDeepAsEach() {
        val a = shape("a", 0f)
        val b = shape("b", 110f)
        val d = DesktopLiquidMath.fieldDistance(listOf(a, b), 105f, 20f) // in the bridge
        assertTrue(d < 10f, "the bridge between the pieces is close to the blob: $d")
    }

    @Test
    fun uniformArrayHasTheDeclaredLengthAndOrder() {
        assertEquals(DesktopLiquidMath.UNIFORM_NAMES.size, DesktopLiquidMath.UNIFORM_WIDTHS.size)
        val u = DesktopLiquidMath.uniformsFor(listOf(shape("a", 100f, top = 50f)), 40f, 30f, 2f, 300f, 200f)
        assertEquals(DesktopLiquidMath.UNIFORM_LENGTH, u.size)
        assertEquals(53, u.size)
        // uBox[0]: centre and half size, local to the layer origin (40,30)
        near(110f, u[0]); near(40f, u[1]); near(50f, u[2]); near(20f, u[3])
        // uParam[0]: radius, merge
        near(20f, u[16]); near(40f, u[17])
        // unused shape slots stay zero
        near(0f, u[4]); near(0f, u[20])
        near(1f, u[32])                       // uCount
        near(2f, u[33])                       // uDpi
        near(DesktopLiquidMaterial.BEZEL_DP * 2f, u[34])
        near(DesktopLiquidMaterial.REFRACTION, u[35])
        near(DesktopLiquidMaterial.FROST, u[38])
        near(DesktopLiquidMaterial.TINT_AMOUNT, u[39])
        near(DesktopLiquidMaterial.SHADOW, u[42])
        near(DesktopLiquidMaterial.TINT_R, u[43])
        near(DesktopLiquidMaterial.TINT_B, u[45])
        near(0f, u[46]); near(-1f, u[47])     // uLight
        near(40f, u[48]); near(30f, u[49])    // uOrigin
        near(300f, u[50]); near(200f, u[51])  // uSize
        near(DesktopLiquidMaterial.SHADOW_REACH_DP * 2f, u[52])
    }

    @Test
    fun uniformsPackAtMostFourShapesAndReuseTheBuffer() {
        val five = (0 until 5).map { shape("s$it", it * 20f) }
        val buf = FloatArray(DesktopLiquidMath.UNIFORM_LENGTH)
        val u = DesktopLiquidMath.uniformsFor(five, 0f, 0f, 1f, 500f, 100f, buf)
        assertTrue(u === buf)
        near(4f, u[32])
    }

    @Test
    fun notFiniteInputFallsBackToDefaults() {
        val u = DesktopLiquidMath.uniformsFor(
            listOf(LiquidShapeSpec("a", 0f, 0f, 100f, 40f, Float.NaN, Float.POSITIVE_INFINITY)),
            Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, Float.NaN, -5f,
        )
        assertTrue(u.all { !it.isNaN() && !it.isInfinite() })
        near(1f, u[32])
        near(1f, u[33])                       // density 1
        near(20f, u[16])                      // radius: the largest that fits
        near(0f, u[17])                       // merge 0
        near(0f, u[48]); near(0f, u[49])      // origin 0
        near(1f, u[50]); near(1f, u[51])      // 1 px layer
        near(DesktopLiquidMaterial.SHADOW_REACH_DP, u[52])
        assertEquals(1f, DesktopLiquidMath.safeDensity(0f))
        assertEquals(1f, DesktopLiquidMath.safeDensity(Float.NEGATIVE_INFINITY))
        assertEquals(1.5f, DesktopLiquidMath.safeDensity(1.5f))
    }

    @Test
    fun noUsableShapeGivesCountZero() {
        val u = DesktopLiquidMath.uniformsFor(listOf(LiquidShapeSpec("x", Float.NaN, 0f, 1f, 1f, 0f, 0f)), 0f, 0f, 1f)
        near(0f, u[32])
    }

    @Test
    fun boundsGrowByTheMargin() {
        val b = assertNotNull(DesktopLiquidMath.boundsOf(listOf(shape("a", 0f), shape("b", 110f)), 10f))
        near(-10f, b.left); near(-10f, b.top); near(220f, b.right); near(50f, b.bottom)
        assertNull(DesktopLiquidMath.boundsOf(emptyList(), 10f))
        assertTrue(DesktopLiquidMath.marginPx(1f) > DesktopLiquidMaterial.BLUR_SIGMA_PX * 2f)
    }

    @Test
    fun skslUsesEveryUniformName() {
        for (name in DesktopLiquidMath.UNIFORM_NAMES) {
            val uses = Regex("\\b$name\\b").findAll(DesktopLiquidShader.SKSL).count()
            assertTrue(uses >= 2, "$name must be declared and used in the SkSL (found $uses)")
        }
    }
}
