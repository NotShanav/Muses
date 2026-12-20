package com.music.muses.desktop

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W1: features, gate, DTW and the detector, on synthetic audio only. */
class DesktopWakeDetectorTest {

    private val sampleRate: Int = 16_000

    /** Each segment is (from, to, startHz, endHz) as fractions of the duration. */
    private val word: List<DoubleArray> = listOf(
        doubleArrayOf(0.0, 0.3, 300.0, 900.0),
        doubleArrayOf(0.3, 0.6, 1200.0, 500.0),
        doubleArrayOf(0.6, 1.0, 700.0, 1800.0),
    )
    private val otherWord: List<DoubleArray> = listOf(
        doubleArrayOf(0.0, 0.3, 1800.0, 400.0),
        doubleArrayOf(0.3, 0.6, 400.0, 1600.0),
        doubleArrayOf(0.6, 1.0, 1500.0, 300.0),
    )

    /** Sum of sine sweeps (fundamental plus a half-size second harmonic) with a soft attack and decay. */
    private fun sweep(seconds: Double, segments: List<DoubleArray>, amp: Double = 8000.0): ShortArray {
        val n: Int = (seconds * sampleRate).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t: Double = i.toDouble() / n.toDouble()
            var f = 0.0
            for (s in segments) {
                if (t >= s[0] && t < s[1]) f = s[2] + (s[3] - s[2]) * (t - s[0]) / (s[1] - s[0])
            }
            phase += 2.0 * PI * f / sampleRate.toDouble()
            val env: Double = min(1.0, min(i, n - 1 - i).toDouble() / (0.05 * sampleRate))
            out[i] = (amp * env * (sin(phase) + 0.5 * sin(2.0 * phase)) / 1.5).toInt().toShort()
        }
        return out
    }

    private fun silence(seconds: Double): ShortArray = ShortArray((seconds * sampleRate).toInt())

    private fun noise(samples: Int): ShortArray {
        var state = 12345
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            state = state * 1664525 + 1013904223
            val v: Int = (state ushr 16) and 0x7fff
            out[i] = ((v - 16384) / 4).toShort()
        }
        return out
    }

    private fun join(vararg parts: ShortArray): ShortArray {
        var total = 0
        for (p in parts) total += p.size
        val out = ShortArray(total)
        var at = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, at, p.size)
            at += p.size
        }
        return out
    }

    private fun modelOf(vararg takes: ShortArray, threshold: Float = THRESHOLD): WakeModel =
        WakeModel(takes.map { t -> WakeTemplate(WakeFeatures.mfcc(t)) }, threshold)

    private fun feedAll(detector: WakeDetector, pcm: ShortArray, chunk: Int): List<WakeHit> {
        val hits = ArrayList<WakeHit>()
        var at = 0
        while (at < pcm.size) {
            val end: Int = min(pcm.size, at + chunk)
            val hit: WakeHit? = detector.feed(pcm.copyOfRange(at, end))
            if (hit != null) hits.add(hit)
            at = end
        }
        return hits
    }

    private fun detectorFor(model: WakeModel, threshold: Float = THRESHOLD): WakeDetector =
        WakeDetector(model) { threshold }

    // ---------------------------------------------------------------- features

    @Test
    fun mfccHasOneRowOfTwelveCoefficientsPerFrame() {
        val frames: Array<FloatArray> = WakeFeatures.mfcc(sweep(1.0, word))
        assertEquals((16_000 - 400) / 160 + 1, frames.size)
        for (row in frames) assertEquals(WakeFeatures.COEFFS, row.size)
    }

    @Test
    fun mfccOfLessThanOneFrameIsEmpty() {
        assertEquals(0, WakeFeatures.mfcc(ShortArray(399)).size)
        assertEquals(0, WakeFeatures.mfcc(ShortArray(0)).size)
        assertEquals(1, WakeFeatures.mfcc(ShortArray(400)).size)
    }

    @Test
    fun mfccIsMeanNormalisedOverTheClip() {
        val frames: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        for (c in 0 until WakeFeatures.COEFFS) {
            var sum = 0.0
            for (row in frames) sum += row[c].toDouble()
            assertTrue(abs(sum / frames.size) < 1e-3, "coefficient $c mean ${sum / frames.size}")
        }
    }

    // ---------------------------------------------------------------- gate

    @Test
    fun gateStaysClosedOnSilence() {
        val gate = WakeGate()
        for (i in 0 until 500) assertFalse(gate.update(0.0))
        for (i in 0 until 500) assertFalse(gate.update(20.0))
    }

    @Test
    fun gateOpensOnLoudSoundAndClosesAfterTheHangover() {
        val gate = WakeGate()
        for (i in 0 until 100) gate.update(10.0)
        assertTrue(gate.update(3000.0))
        for (i in 0 until 10) assertTrue(gate.update(10.0), "still open in the hangover")
        var closed = false
        for (i in 0 until 40) {
            if (!gate.update(10.0)) closed = true
        }
        assertTrue(closed)
        assertFalse(gate.update(10.0))
    }

    @Test
    fun gateAdaptsToASteadyNoiseFloor() {
        val gate = WakeGate()
        var open = true
        for (i in 0 until 3000) open = gate.update(400.0)
        assertFalse(open, "steady noise is not speech once the floor has caught up")
        assertTrue(gate.update(4000.0))
    }

    // ---------------------------------------------------------------- DTW

    @Test
    fun distanceOfIdenticalSequencesIsZeroAndDifferentOnesAreFar() {
        val a: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        val b: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, otherWord))
        assertTrue(WakeDtw.distance(a, a) < 1e-4f)
        assertTrue(WakeDtw.distance(a, b) > 3f * WakeDtw.distance(a, WakeFeatures.mfcc(sweep(0.8 / 1.2, word))))
    }

    @Test
    fun distanceToleratesSpeedChanges() {
        val a: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        val slow: Float = WakeDtw.distance(a, WakeFeatures.mfcc(sweep(0.8 / 0.8, word)))
        val fast: Float = WakeDtw.distance(a, WakeFeatures.mfcc(sweep(0.8 / 1.2, word)))
        val other: Float = WakeDtw.distance(a, WakeFeatures.mfcc(sweep(0.8, otherWord)))
        assertTrue(slow < THRESHOLD, "slow $slow")
        assertTrue(fast < THRESHOLD, "fast $fast")
        assertTrue(other > THRESHOLD, "other $other")
    }

    @Test
    fun distanceOfEmptyInputIsNoMatch() {
        val a: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        assertEquals(WakeDtw.NO_MATCH, WakeDtw.distance(a, emptyArray()))
        assertEquals(WakeDtw.NO_MATCH, WakeDtw.distance(emptyArray(), a))
    }

    @Test
    fun subsequenceFindsTheTemplateInsideALongerWindow() {
        val template: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        val before: Array<FloatArray> = WakeFeatures.mfcc(noise(8000))
        val after: Array<FloatArray> = WakeFeatures.mfcc(noise(6400))
        val window: Array<FloatArray> = arrayOf(*before, *template, *after)
        val match: WakeMatch = WakeDtw.subsequence(template, window)
        assertTrue(match.cost < 1e-3f, "cost ${match.cost}")
        assertEquals(before.size + template.size - 1, match.endIndex)
    }

    @Test
    fun subsequenceOfEmptyInputIsNoMatch() {
        val template: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        val m1: WakeMatch = WakeDtw.subsequence(template, emptyArray())
        assertEquals(-1, m1.endIndex)
        assertEquals(WakeDtw.NO_MATCH, m1.cost)
        assertEquals(-1, WakeDtw.subsequence(emptyArray(), template).endIndex)
    }

    // ---------------------------------------------------------------- detector

    @Test
    fun sameWordAtNormalSlowAndFastSpeedMatches() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        for (speed in doubleArrayOf(1.0, 0.8, 1.2)) {
            val spoken: ShortArray = sweep(0.8 / speed, word)
            val stream: ShortArray = join(silence(0.4), spoken, silence(0.6))
            val hit: WakeHit? = feedAll(detectorFor(model), stream, 3200).firstOrNull()
            assertNotNull(hit, "speed $speed")
            assertTrue(hit.score <= THRESHOLD, "score ${hit.score} at speed $speed")
            val wordStart: Long = (0.4 * sampleRate).toLong()
            val wordEnd: Long = wordStart + spoken.size
            assertTrue(hit.endSampleIndex > wordStart, "hit ${hit.endSampleIndex} before the word at speed $speed")
            assertTrue(hit.endSampleIndex < wordEnd + 4800L, "hit ${hit.endSampleIndex} long after the word at speed $speed")
        }
    }

    @Test
    fun noiseDoesNotMatch() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val stream: ShortArray = join(silence(0.4), noise(12_800), silence(0.6))
        assertEquals(0, feedAll(detectorFor(model), stream, 1600).size)
    }

    @Test
    fun aDifferentSweepDoesNotMatch() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val stream: ShortArray = join(silence(0.4), sweep(0.8, otherWord), silence(0.6))
        assertEquals(0, feedAll(detectorFor(model), stream, 1600).size)
    }

    @Test
    fun silenceNeverMatchesEvenWithAHugeThreshold() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val detector: WakeDetector = detectorFor(model, threshold = 1_000_000f)
        assertEquals(0, feedAll(detector, silence(5.0), 1600).size)
    }

    @Test
    fun oddChunkSizesGiveTheSameResultAsOneBigChunk() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val stream: ShortArray = join(silence(0.4), sweep(0.8, word), silence(0.6))
        val whole: WakeHit? = detectorFor(model).feed(stream)
        assertNotNull(whole)

        val detector: WakeDetector = detectorFor(model)
        val sizes: IntArray = intArrayOf(1, 7, 333, 777, 160, 161, 4000)
        var at = 0
        var k = 0
        val hits = ArrayList<WakeHit>()
        while (at < stream.size) {
            val end: Int = min(stream.size, at + sizes[k % sizes.size])
            val hit: WakeHit? = detector.feed(stream.copyOfRange(at, end))
            if (hit != null) hits.add(hit)
            at = end
            k += 1
        }
        assertEquals(1, hits.size)
        assertEquals(whole.endSampleIndex, hits[0].endSampleIndex)
        assertEquals(whole.score, hits[0].score)
    }

    @Test
    fun cooldownSuppressesAnImmediateSecondHitButNotALaterOne() {
        val short: ShortArray = sweep(0.5, word)
        val model: WakeModel = modelOf(short)
        val stream: ShortArray = join(
            silence(0.3), short, silence(0.1),
            short, silence(0.1),
            short, silence(2.5),
            short, silence(0.5),
        )
        val hits: List<WakeHit> = feedAll(detectorFor(model), stream, 640)
        assertEquals(2, hits.size, "hits $hits")
        assertTrue(hits[0].endSampleIndex < 24_000L, "first hit at ${hits[0].endSampleIndex}")
        assertTrue(hits[1].endSampleIndex > 72_000L, "second hit at ${hits[1].endSampleIndex}")
    }

    @Test
    fun resetForgetsEverythingAndCountsSamplesFromZeroAgain() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val stream: ShortArray = join(silence(0.4), sweep(0.8, word), silence(0.6))
        val detector: WakeDetector = detectorFor(model)
        val first: WakeHit? = detector.feed(stream)
        assertNotNull(first)
        detector.reset()
        val second: WakeHit? = detector.feed(stream)
        assertNotNull(second)
        assertEquals(first.endSampleIndex, second.endSampleIndex)
        assertEquals(first.score, second.score)
    }

    @Test
    fun thresholdIsReadAtEveryCheck() {
        val model: WakeModel = modelOf(sweep(0.8, word))
        val stream: ShortArray = join(silence(0.4), sweep(0.8, word), silence(0.6))
        var threshold = 0.1f
        val detector = WakeDetector(model) { threshold }
        assertEquals(0, feedAll(detector, stream, 1600).size)
        detector.reset()
        threshold = THRESHOLD
        assertEquals(1, feedAll(detector, stream, 1600).size)
    }

    @Test
    fun aModelWithoutTemplatesNeverMatches() {
        val detector = WakeDetector(WakeModel(emptyList(), 5f)) { 1_000_000f }
        assertNull(detector.feed(join(silence(0.2), sweep(0.8, word))))
    }

    private companion object {
        /** Matches cost about 3.5 to 5 here, a different sweep or noise more than 11. */
        const val THRESHOLD: Float = 7f
    }
}
