// Ported from BitChord PC 1.12 (dsp.test.ts, masks.test.ts, karaoke-vectors.json), GPL-3.0.
package com.music.muses.desktop

import com.music.muses.playback.karaoke.KARAOKE_BINS
import com.music.muses.playback.karaoke.KARAOKE_HOP
import com.music.muses.playback.karaoke.KARAOKE_LATENCY
import com.music.muses.playback.karaoke.KaraokeStream
import com.music.muses.playback.karaoke.MaskAt
import com.music.muses.playback.karaoke.MaskStore
import com.music.muses.playback.karaoke.MaskWindow
import com.music.muses.playback.karaoke.VocalCut
import com.music.muses.playback.karaoke.maskOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DesktopKaraokeDspTest {

    private fun signal(frames: Int): FloatArray = FloatArray(frames * 2) { i ->
        val t = i / 2
        (0.5 * sin(2 * PI * 220 * t / RATE) + 0.3 * sin(2 * PI * 3000 * t / RATE + (i % 2))).toFloat()
    }

    private fun run(cut: VocalCut, input: FloatArray, maskAt: MaskAt, chunk: Int = 4410): FloatArray {
        val out = FloatArray(input.size)
        var at = 0
        while (at < input.size / 2) {
            val n = minOf(chunk, input.size / 2 - at)
            val block = FloatArray(n * 2)
            cut.process(input.copyOfRange(at * 2, (at + n) * 2), n, block, maskAt)
            block.copyInto(out, at * 2)
            at += chunk
        }
        return out
    }

    private fun delayedError(input: FloatArray, out: FloatArray): Float {
        var worst = 0f
        for (i in KARAOKE_LATENCY * 2 until out.size) worst = maxOf(worst, abs(out[i] - input[i - KARAOKE_LATENCY * 2]))
        return worst
    }

    private fun rms(v: FloatArray, from: Int): Double {
        var s = 0.0
        for (i in from until v.size) s += v[i].toDouble() * v[i]
        return sqrt(s / (v.size - from))
    }

    private fun fill(value: Float) = MaskAt { _, _, into -> into.fill(value); true }

    private fun lowBand(low: Float, high: Float) = MaskAt { _, _, into ->
        for (k in into.indices) into[k] = if (k < 70) low else high
        true
    }

    private fun cutAt(level: Float) = VocalCut().also { it.level = level }

    @Test
    fun passesInputThroughExactlyWithNoMask() {
        val input = signal(KARAOKE_LATENCY * 4)
        assertEquals(0f, delayedError(input, run(cutAt(0f), input, { _, _, _ -> false })))
    }

    @Test
    fun exactAtFullLevelWithAMask() {
        val input = signal(KARAOKE_LATENCY * 4)
        assertEquals(0f, delayedError(input, run(VocalCut(), input, fill(1f))))
    }

    @Test
    fun resynthesisesAnEmptyMaskWhateverTheChunking() {
        val input = signal(KARAOKE_LATENCY * 4)
        assertTrue(delayedError(input, run(cutAt(0f), input, fill(0f), 37)) < 1e-4f)
    }

    @Test
    fun silentForAFullMaskAtLevelZero() {
        val input = signal(KARAOKE_LATENCY * 6)
        assertTrue(rms(run(cutAt(0f), input, fill(1f)), KARAOKE_LATENCY * 6) < 1e-5)
    }

    @Test
    fun glidesTheLevel() {
        val input = signal(KARAOKE_LATENCY * 6)
        val cut = VocalCut()
        val block = FloatArray(KARAOKE_HOP * 2)
        val levels = ArrayList<Float>()
        for (hop in 0 until input.size / 2 / KARAOKE_HOP) {
            if (hop == 8) cut.level = 0f
            cut.process(input.copyOfRange(hop * KARAOKE_HOP * 2, (hop + 1) * KARAOKE_HOP * 2), KARAOKE_HOP, block, fill(1f))
            levels += cut.applied
        }
        assertTrue(levels.zipWithNext().maxOf { (a, b) -> abs(b - a) } < 0.6f)
        assertEquals(0f, levels[16])
    }

    @Test
    fun takesALowBandOutAndLeavesTheHighTone() {
        val input = signal(KARAOKE_LATENCY * 6)
        val out = run(cutAt(0f), input, lowBand(1f, 0f))
        val from = KARAOKE_LATENCY * 6
        val high = FloatArray(out.size) { i ->
            (0.3 * sin(2 * PI * 3000 * (i / 2 - KARAOKE_LATENCY) / RATE + (i % 2))).toFloat()
        }
        val residual = FloatArray(out.size) { out[it] - high[it] }
        assertTrue(rms(residual, from) < 0.01 * rms(high, from))
    }

    @Test
    fun asksForEachFrameByItsCentre() {
        val centres = ArrayList<Long>()
        val cut = cutAt(0f)
        cut.reset(44_100L)
        run(cut, signal(KARAOKE_HOP * 3), { centre, channel, _ -> if (channel == 0) centres += centre; false })
        assertEquals((1..3).map { 44_100L + it * KARAOKE_HOP - 2048 }, centres)
    }

    @Test
    fun clampsTheMask() {
        assertEquals(listOf(0.5f, 1f, 0f), listOf(maskOf(1f, 2f), maskOf(3f, 2f), maskOf(1f, 0f)))
    }

    @Test
    fun matchesTheSharedVectors() {
        val indices = intArrayOf(8192, 8503, 8814, 9125, 9436, 9747, 10058, 10369, 10680, 10991, 11302, 11613, 11924, 12235, 12546, 12857, 13168, 13479, 13790, 14101, 14412, 14723, 15034, 15345)
        val values = floatArrayOf(-0.027617017f, -0.5411148f, 0.15102139f, 0.01320114f, 0.4122992f, -0.14525077f, -0.14713877f, 0.3529151f, 0.026700117f, 0.21560667f, -0.5017799f, -0.018014247f, 0.103157274f, -0.108524874f, -0.011002062f, -0.42702955f, 0.3917379f, 0.11839323f, 0.10333585f, -0.030794976f, -0.12931204f, 0.47932088f, -0.18948264f, -0.04823249f)
        val out = run(cutAt(0.25f), signal(12288), lowBand(0.8f, 0.1f))
        indices.forEachIndexed { n, i -> assertEquals(values[n], out[i], 5e-5f) }
    }

    @Test
    fun offHandsBackTheSameArray() {
        val input = signal(512)
        val stream = KaraokeStream(2)
        assertSame(input, stream.process(input, input.size, 0L, false, 1f, fill(1f)))
        assertEquals(input.size, stream.outputCount)
    }

    @Test
    fun startingStoppingAndEndingLoseAndRepeatNothing() {
        val input = signal(20_000)
        for (stopAt in listOf(3, 12, Int.MAX_VALUE)) {
            val stream = KaraokeStream(2)
            val out = ArrayList<Float>()
            fun keep(samples: FloatArray) {
                for (i in 0 until stream.outputCount) out += samples[i]
            }
            var at = 0
            var block = 0
            while (at < input.size) {
                val n = minOf(1_000, input.size - at)
                val on = block in 1 until stopAt
                // No mask, so the cut must give back exactly what went in.
                keep(stream.process(input.copyOfRange(at, at + n), n, at / 2L, on, 0f, { _, _, _ -> false }))
                at += n
                block++
            }
            stream.drain { _, _, _ -> false }?.let(::keep)
            assertEquals(input.size, out.size)
            assertTrue(out.indices.all { out[it] == input[it] })
        }
    }

    private fun window(index: Int): MaskWindow =
        MaskWindow((index * MaskStore.STEP_SEC).toDouble(), ByteArray(2 * KARAOKE_BINS * 960) { (index + 1).toByte() }, 960)

    private fun answer(store: MaskStore, sec: Double): Int? {
        val into = FloatArray(KARAOKE_BINS)
        return if (store.maskAt((sec * RATE).toLong(), RATE, 0, into)) (into[0] * 255).roundToInt() else null
    }

    @Test
    fun handsOverASecondIntoTheOverlap() {
        assertEquals(1 to 2, MaskStore.neededWindows(25.0))
        assertEquals(0 to 1, MaskStore.neededWindows(20.5))
        val store = MaskStore()
        store.add(0, window(0))
        store.add(1, window(1))
        assertEquals(1, answer(store, 20.9))
        assertEquals(2, answer(store, 21.1))
        assertNull(answer(store, 50.0))
        store.dropBefore(45.0)
        assertTrue(!store.has(0) && !store.has(1))
    }

    private companion object {
        const val RATE = 44_100
    }
}
