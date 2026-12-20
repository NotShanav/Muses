package com.music.muses.desktop

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** WAKE W1: dynamic time warping on MFCC frames. Pure maths; the inner loops allocate nothing beyond reusable rows. */
internal object WakeDtw {

    /** Returned when there is nothing to compare. */
    const val NO_MATCH: Float = Float.MAX_VALUE

    /** The matched part of the window may be this much shorter or longer than the template. */
    private const val MIN_SPAN: Float = 0.65f
    private const val MAX_SPAN: Float = 1.7f
    private const val BAND: Double = 0.30

    /**
     * Whole-sequence DTW with a Sakoe-Chiba band (30 percent of the longer length, never narrower than the length
     * difference). Steps are down, right and diagonal; the cost is the sum of Euclidean frame distances along the
     * cheapest path divided by that path's length. Used take-vs-take.
     */
    fun distance(a: Array<FloatArray>, b: Array<FloatArray>): Float {
        val n: Int = a.size
        val m: Int = b.size
        if (n == 0 || m == 0) return NO_MATCH
        val band: Int = max(ceil(BAND * max(n, m)).toInt(), abs(n - m)) + 1
        var prevCost = FloatArray(m)
        var curCost = FloatArray(m)
        var prevLen = IntArray(m)
        var curLen = IntArray(m)
        java.util.Arrays.fill(prevCost, Float.POSITIVE_INFINITY)
        for (i in 0 until n) {
            java.util.Arrays.fill(curCost, Float.POSITIVE_INFINITY)
            val centre: Double = if (n == 1) 0.0 else i.toDouble() * (m - 1).toDouble() / (n - 1).toDouble()
            val lo: Int = max(0, Math.round(centre - band).toInt())
            val hi: Int = min(m - 1, Math.round(centre + band).toInt())
            val rowA: FloatArray = a[i]
            for (j in lo..hi) {
                val c: Float = frameCost(rowA, b[j])
                if (i == 0 && j == 0) {
                    curCost[j] = c
                    curLen[j] = 1
                    continue
                }
                var best: Float = Float.POSITIVE_INFINITY
                var bestLen = 0
                if (i > 0 && prevCost[j] < best) { best = prevCost[j]; bestLen = prevLen[j] }
                if (j > 0 && curCost[j - 1] < best) { best = curCost[j - 1]; bestLen = curLen[j - 1] }
                if (i > 0 && j > 0 && prevCost[j - 1] < best) { best = prevCost[j - 1]; bestLen = prevLen[j - 1] }
                if (best == Float.POSITIVE_INFINITY) continue
                curCost[j] = best + c
                curLen[j] = bestLen + 1
            }
            val tc: FloatArray = prevCost; prevCost = curCost; curCost = tc
            val tl: IntArray = prevLen; prevLen = curLen; curLen = tl
        }
        val total: Float = prevCost[m - 1]
        if (total == Float.POSITIVE_INFINITY) return NO_MATCH
        return total / prevLen[m - 1].toFloat()
    }

    /**
     * The template must be matched completely; where it starts and ends inside [window] is free. The cost is the
     * cheapest path's summed Euclidean distance divided by its length. A path whose stretch of window is shorter
     * than half or longer than twice the template is not accepted. Used live.
     */
    fun subsequence(template: Array<FloatArray>, window: Array<FloatArray>): WakeMatch {
        val n: Int = template.size
        val m: Int = window.size
        if (n == 0 || m == 0) return WakeMatch(NO_MATCH, -1)
        var prevCost = FloatArray(m)
        var curCost = FloatArray(m)
        var prevLen = IntArray(m)
        var curLen = IntArray(m)
        var prevStart = IntArray(m)
        var curStart = IntArray(m)
        for (i in 0 until n) {
            val rowT: FloatArray = template[i]
            for (j in 0 until m) {
                val c: Float = frameCost(rowT, window[j])
                if (i == 0) {
                    curCost[j] = c
                    curLen[j] = 1
                    curStart[j] = j
                    continue
                }
                var best: Float = prevCost[j]
                var bestLen: Int = prevLen[j]
                var bestStart: Int = prevStart[j]
                if (j > 0) {
                    if (curCost[j - 1] < best) { best = curCost[j - 1]; bestLen = curLen[j - 1]; bestStart = curStart[j - 1] }
                    if (prevCost[j - 1] < best) { best = prevCost[j - 1]; bestLen = prevLen[j - 1]; bestStart = prevStart[j - 1] }
                }
                if (best == Float.POSITIVE_INFINITY) {
                    curCost[j] = Float.POSITIVE_INFINITY
                    curLen[j] = 0
                    curStart[j] = j
                } else {
                    curCost[j] = best + c
                    curLen[j] = bestLen + 1
                    curStart[j] = bestStart
                }
            }
            val tc: FloatArray = prevCost; prevCost = curCost; curCost = tc
            val tl: IntArray = prevLen; prevLen = curLen; curLen = tl
            val ts: IntArray = prevStart; prevStart = curStart; curStart = ts
        }
        // prev* now holds the last template row.
        val minSpan: Float = MIN_SPAN * n
        val maxSpan: Float = MAX_SPAN * n
        var bestNorm: Float = NO_MATCH
        var bestEnd = -1
        for (j in 0 until m) {
            val total: Float = prevCost[j]
            if (total == Float.POSITIVE_INFINITY || prevLen[j] <= 0) continue
            val span: Int = j - prevStart[j] + 1
            if (span < minSpan || span > maxSpan) continue
            val norm: Float = total / prevLen[j].toFloat()
            if (norm < bestNorm) {
                bestNorm = norm
                bestEnd = j
            }
        }
        return WakeMatch(bestNorm, bestEnd)
    }

    private fun frameCost(a: FloatArray, b: FloatArray): Float {
        var s = 0.0f
        val k: Int = min(a.size, b.size)
        for (i in 0 until k) {
            val d: Float = a[i] - b[i]
            s += d * d
        }
        return sqrt(s)
    }
}
