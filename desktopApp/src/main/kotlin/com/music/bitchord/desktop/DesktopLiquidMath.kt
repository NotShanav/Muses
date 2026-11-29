package com.music.bitchord.desktop

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * LIQUID L1: the one fixed material of the liquid glass (tuned constants, no sliders anywhere).
 * Adapted from the reference shader (MIT, https://github.com/retro7/liquid-glass-windows).
 */
internal object DesktopLiquidMaterial {
    /** Rim push in bezel widths; about 2 mirrors the backdrop at the rim. */
    const val REFRACTION: Float = 2.0f
    /** How fast the push fades toward the inside. */
    const val FALLOFF: Float = 1.35f
    /** Rainbow fringe on the rim. */
    const val DISPERSION: Float = 0.03f
    /** Rim width in dp. */
    const val BEZEL_DP: Float = 11f
    /** 0 sharp .. 1 fully blurred. */
    const val FROST: Float = 0.4f
    /** Blur sigma at density 1 (scaled by density). */
    const val BLUR_SIGMA_PX: Float = 12f
    const val TINT_R: Float = 0.124f
    const val TINT_G: Float = 0.124f
    const val TINT_B: Float = 0.132f
    /** How much glass colour covers the picture (0..0.94). */
    const val TINT_AMOUNT: Float = 0.62f
    const val SATURATION: Float = 1.35f
    /** Rim light strength. */
    const val SPECULAR: Float = 1f
    const val SHADOW: Float = 0.3f
    const val LIGHT_X: Float = 0f
    const val LIGHT_Y: Float = -1f
    /** Distance (dp) beyond a shape where its shadow is still visible; pixels farther away are skipped. */
    const val SHADOW_REACH_DP: Float = 28f
}

/** One glass piece in root pixels. [merge] is the smooth-union width (px); [radius] the corner radius (px). */
internal data class LiquidShapeSpec(
    val id: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radius: Float,
    val merge: Float,
)

/** A rectangle in root pixels. */
internal data class LiquidBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * LIQUID L1: pure maths of the liquid glass: clustering of nearby pieces into blobs, the signed
 * distance field (a mirror of the SkSL, so it can be unit tested) and the uniform packing.
 */
internal object DesktopLiquidMath {

    const val MAX_SHAPES: Int = 4

    /** Uniform order and widths (floats) of the packed array; names match the SkSL exactly. */
    val UNIFORM_NAMES: Array<String> = arrayOf(
        "uBox", "uParam", "uCount", "uDpi", "uBezel", "uOptics", "uMat", "uTint", "uLight", "uOrigin", "uSize", "uRange",
    )
    val UNIFORM_WIDTHS: IntArray = intArrayOf(16, 16, 1, 1, 1, 4, 4, 3, 2, 2, 2, 1)
    val UNIFORM_LENGTH: Int = UNIFORM_WIDTHS.sum()

    private fun finite(v: Float): Boolean = !v.isNaN() && !v.isInfinite()

    /** A density that is not a usable number becomes 1. */
    fun safeDensity(density: Float): Float = if (finite(density) && density > 0f) density else 1f

    /**
     * A usable copy of [s], or null when its rectangle is not finite or has no area. A radius that is
     * not finite becomes the largest that fits; the radius is capped to half the short side; a merge
     * that is not finite or is negative becomes 0.
     */
    fun sanitize(s: LiquidShapeSpec): LiquidShapeSpec? {
        if (!finite(s.left) || !finite(s.top) || !finite(s.right) || !finite(s.bottom)) return null
        if (s.right - s.left < 1f || s.bottom - s.top < 1f) return null
        val maxRadius = min(s.right - s.left, s.bottom - s.top) / 2f
        val radius = if (finite(s.radius)) s.radius.coerceIn(0f, maxRadius) else maxRadius
        val merge = if (finite(s.merge)) max(s.merge, 0f) else 0f
        return s.copy(radius = radius, merge = merge)
    }

    /** Distance between two rectangles (0 when they touch or overlap). */
    fun gap(a: LiquidShapeSpec, b: LiquidShapeSpec): Float {
        val dx = max(0f, max(a.left, b.left) - min(a.right, b.right))
        val dy = max(0f, max(a.top, b.top) - min(a.bottom, b.bottom))
        return hypot(dx, dy)
    }

    /**
     * Groups pieces into blobs (union-find). Two pieces join when the gap between their rectangles
     * is below the larger of their merge widths; a blob never holds more than [MAX_SHAPES] pieces.
     * Unusable pieces are dropped; the pieces returned are sanitized. Order follows the input.
     */
    fun clusters(shapes: List<LiquidShapeSpec>): List<List<LiquidShapeSpec>> {
        val valid = ArrayList<LiquidShapeSpec>(shapes.size)
        for (s in shapes) sanitize(s)?.let { valid.add(it) }
        val n = valid.size
        if (n == 0) return emptyList()
        val parent = IntArray(n) { it }
        val size = IntArray(n) { 1 }
        fun find(x: Int): Int {
            var r = x
            while (parent[r] != r) r = parent[r]
            var c = x
            while (parent[c] != r) {
                val next = parent[c]
                parent[c] = r
                c = next
            }
            return r
        }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val ri = find(i)
                val rj = find(j)
                if (ri == rj || size[ri] + size[rj] > MAX_SHAPES) continue
                if (gap(valid[i], valid[j]) < max(valid[i].merge, valid[j].merge)) {
                    parent[rj] = ri
                    size[ri] += size[rj]
                }
            }
        }
        val groups = LinkedHashMap<Int, MutableList<LiquidShapeSpec>>()
        for (i in 0 until n) groups.getOrPut(find(i)) { ArrayList(MAX_SHAPES) }.add(valid[i])
        return groups.values.toList()
    }

    /** Signed distance to a rounded box (centre [cx],[cy], half size [hw],[hh], corner [r]); negative inside. */
    fun sdRoundBox(px: Float, py: Float, cx: Float, cy: Float, hw: Float, hh: Float, r: Float): Float {
        val qx = abs(px - cx) - hw + r
        val qy = abs(py - cy) - hh + r
        val outside = sqrt(max(qx, 0f) * max(qx, 0f) + max(qy, 0f) * max(qy, 0f))
        return min(max(qx, qy), 0f) + outside - r
    }

    /** Smooth union of two distances with blend width [k]; the same formula as the shader. */
    fun smoothMin(a: Float, b: Float, k: Float): Float {
        val kk = max(k, 1e-3f)
        val h = (0.5f + 0.5f * (a - b) / kk).coerceIn(0f, 1f)
        return a + (b - a) * h - kk * h * (1f - h)
    }

    /** Distance of a point to a whole cluster (smooth union), the CPU mirror of the shader's field(). */
    fun fieldDistance(cluster: List<LiquidShapeSpec>, px: Float, py: Float): Float {
        var d = 1e5f
        var first = true
        for (k in 0 until min(cluster.size, MAX_SHAPES)) {
            val s = sanitize(cluster[k]) ?: continue
            val di = sdRoundBox(
                px, py, (s.left + s.right) / 2f, (s.top + s.bottom) / 2f,
                (s.right - s.left) / 2f, (s.bottom - s.top) / 2f, s.radius,
            )
            if (first) {
                d = di
                first = false
            } else {
                d = smoothMin(d, di, s.merge)
            }
        }
        return d
    }

    /** How far the picture must extend past a cluster: twice the blur sigma plus the shadow reach. */
    fun marginPx(density: Float): Float {
        val d = safeDensity(density)
        return 2f * DesktopLiquidMaterial.BLUR_SIGMA_PX * d + DesktopLiquidMaterial.SHADOW_REACH_DP * d
    }

    /** Union of a cluster's rectangles grown by [marginPx]; null for an empty cluster. */
    fun boundsOf(cluster: List<LiquidShapeSpec>, marginPx: Float): LiquidBounds? {
        var l = Float.POSITIVE_INFINITY
        var t = Float.POSITIVE_INFINITY
        var r = Float.NEGATIVE_INFINITY
        var b = Float.NEGATIVE_INFINITY
        var any = false
        for (raw in cluster) {
            val s = sanitize(raw) ?: continue
            any = true
            l = min(l, s.left)
            t = min(t, s.top)
            r = max(r, s.right)
            b = max(b, s.bottom)
        }
        if (!any) return null
        val m = if (finite(marginPx) && marginPx > 0f) marginPx else 0f
        return LiquidBounds(l - m, t - m, r + m, b + m)
    }

    /**
     * Packs the uniforms of one cluster for a layer whose top-left corner sits at ([originX],[originY])
     * in root pixels and which is [layerWidth] x [layerHeight] px. Every shape rectangle is made local
     * to the layer. Layout: see [UNIFORM_NAMES] and [UNIFORM_WIDTHS]. Not finite inputs fall back to
     * density 1, origin 0 and a 1 px layer; at most [MAX_SHAPES] usable shapes are packed. [out] is
     * reused when it is long enough.
     */
    fun uniformsFor(
        cluster: List<LiquidShapeSpec>,
        originX: Float,
        originY: Float,
        density: Float,
        layerWidth: Float = 1f,
        layerHeight: Float = 1f,
        out: FloatArray = FloatArray(UNIFORM_LENGTH),
    ): FloatArray {
        val u = if (out.size >= UNIFORM_LENGTH) out else FloatArray(UNIFORM_LENGTH)
        java.util.Arrays.fill(u, 0f)
        val d = safeDensity(density)
        val ox = if (finite(originX)) originX else 0f
        val oy = if (finite(originY)) originY else 0f
        val w = if (finite(layerWidth) && layerWidth >= 1f) layerWidth else 1f
        val h = if (finite(layerHeight) && layerHeight >= 1f) layerHeight else 1f
        val boxAt = 0
        val paramAt = 16
        var n = 0
        for (raw in cluster) {
            if (n >= MAX_SHAPES) break
            val s = sanitize(raw) ?: continue
            val l = s.left - ox
            val t = s.top - oy
            val r = s.right - ox
            val b = s.bottom - oy
            u[boxAt + n * 4] = (l + r) / 2f
            u[boxAt + n * 4 + 1] = (t + b) / 2f
            u[boxAt + n * 4 + 2] = (r - l) / 2f
            u[boxAt + n * 4 + 3] = (b - t) / 2f
            u[paramAt + n * 4] = s.radius
            u[paramAt + n * 4 + 1] = s.merge
            n++
        }
        var at = 32
        u[at++] = n.toFloat()                                   // uCount
        u[at++] = d                                             // uDpi
        u[at++] = DesktopLiquidMaterial.BEZEL_DP * d            // uBezel
        u[at++] = DesktopLiquidMaterial.REFRACTION              // uOptics
        u[at++] = DesktopLiquidMaterial.FALLOFF
        u[at++] = DesktopLiquidMaterial.DISPERSION
        u[at++] = DesktopLiquidMaterial.FROST
        u[at++] = DesktopLiquidMaterial.TINT_AMOUNT             // uMat
        u[at++] = DesktopLiquidMaterial.SATURATION
        u[at++] = DesktopLiquidMaterial.SPECULAR
        u[at++] = DesktopLiquidMaterial.SHADOW
        u[at++] = DesktopLiquidMaterial.TINT_R                  // uTint
        u[at++] = DesktopLiquidMaterial.TINT_G
        u[at++] = DesktopLiquidMaterial.TINT_B
        val lx = DesktopLiquidMaterial.LIGHT_X
        val ly = DesktopLiquidMaterial.LIGHT_Y
        val ll = sqrt(lx * lx + ly * ly)
        u[at++] = if (ll > 1e-5f) lx / ll else 0f               // uLight (unit vector)
        u[at++] = if (ll > 1e-5f) ly / ll else -1f
        u[at++] = ox                                            // uOrigin
        u[at++] = oy
        u[at++] = w                                             // uSize
        u[at++] = h
        u[at] = DesktopLiquidMaterial.SHADOW_REACH_DP * d       // uRange
        return u
    }
}
