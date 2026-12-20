package com.music.muses.desktop

import kotlinx.coroutines.runBlocking
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W2: enrollment, calibration and the stop rule, on synthetic audio and a fake microphone. */
class DesktopWakeEnrollmentTest {

    private val sampleRate: Int = 16_000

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

    /** Quiet room: a small constant level, well under every speech level. */
    private fun room(seconds: Double): ShortArray = ShortArray((seconds * sampleRate).toInt()) { 10 }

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

    private fun clip(inner: ShortArray): ShortArray = join(room(0.3), inner, room(0.3))

    /** Plays [pcm] in 100 ms chunks, then reports end of line. */
    private class ScriptLine(private val pcm: ShortArray, override val sampleRate: Int = VoiceAudio.SAMPLE_RATE) : VoiceCaptureLine {
        private var pos: Int = 0
        @Volatile var closed: Boolean = false

        override fun read(buffer: ByteArray, length: Int): Int {
            if (pos >= pcm.size) return -1
            val want: Int = length / 2
            val count: Int = min(want, pcm.size - pos)
            for (i in 0 until count) {
                val v: Int = pcm[pos + i].toInt()
                buffer[2 * i] = (v and 0xff).toByte()
                buffer[2 * i + 1] = ((v shr 8) and 0xff).toByte()
            }
            pos += count
            return count * 2
        }

        override fun close() {
            closed = true
        }
    }

    @Test
    fun acceptsGoodTakesAndBuildsAModel() {
        val e = WakeEnrollment { ScriptLine(ShortArray(0)) }
        val seconds = doubleArrayOf(0.72, 0.8, 0.88, 0.8)
        for (s in seconds) {
            assertEquals(WakeTakeResult.Accepted, e.judge(clip(sweep(s, word))))
        }
        assertEquals(4, e.acceptedCount())
        assertEquals(4, e.takePcm().size)
        val model: WakeModel? = e.build()
        assertNotNull(model)
        assertEquals(4, model.templates.size)
        assertTrue(model.baseThreshold >= WakeCalibration.MIN_BASE_THRESHOLD)
        assertTrue(model.aliases.isEmpty())
    }

    @Test
    fun rejectsShortLongAndQuietTakes() {
        val e = WakeEnrollment { ScriptLine(ShortArray(0)) }
        assertEquals(WakeTakeResult.Rejected("too short"), e.judge(clip(sweep(0.2, word))))
        assertEquals(WakeTakeResult.Rejected("too long"), e.judge(clip(sweep(3.0, word))))
        assertEquals(WakeTakeResult.Rejected("too quiet"), e.judge(clip(sweep(0.8, word, amp = 1500.0))))
        assertEquals(0, e.acceptedCount())
    }

    @Test
    fun rejectsATakeThatIsNothingLikeTheOthers() {
        val e = WakeEnrollment { ScriptLine(ShortArray(0)) }
        for (amp in doubleArrayOf(8000.0, 7000.0, 9000.0)) {
            assertEquals(WakeTakeResult.Accepted, e.judge(clip(sweep(0.8, word, amp))))
        }
        assertEquals(WakeTakeResult.Rejected("too different"), e.judge(clip(sweep(0.8, otherWord))))
        assertEquals(3, e.acceptedCount())
    }

    @Test
    fun clearZeroFillsKeptAudio() {
        val e = WakeEnrollment { ScriptLine(ShortArray(0)) }
        e.judge(clip(sweep(0.8, word)))
        val kept: List<ShortArray> = e.takePcm()
        assertEquals(1, kept.size)
        assertTrue(kept[0].any { s -> s.toInt() != 0 })
        e.clear()
        assertEquals(0, e.acceptedCount())
        assertTrue(kept[0].all { s -> s.toInt() == 0 })
        assertNull(e.build())
    }

    @Test
    fun recordTakeStopsAfterSilenceAndClosesTheLine() = runBlocking {
        val lines = ArrayList<ScriptLine>()
        val script: ShortArray = join(room(0.5), sweep(0.8, word), room(2.0))
        val e = WakeEnrollment {
            val l = ScriptLine(script)
            lines.add(l)
            l
        }
        assertEquals(WakeTakeResult.Accepted, e.recordTake())
        assertEquals(1, e.acceptedCount())
        assertEquals(1, lines.size)
        assertTrue(lines[0].closed)
    }

    @Test
    fun recordTakeReportsMicrophoneProblem() = runBlocking {
        val e = WakeEnrollment { throw VoiceException(VoiceErrors.NO_MICROPHONE) }
        assertEquals(WakeTakeResult.Rejected("microphone problem"), e.recordTake())
        assertEquals(0, e.acceptedCount())
    }

    @Test
    fun endpointNeedsSpeechThenQuiet() {
        val noSpeech = WakeEndpoint()
        for (i in 0 until 30) noSpeech.update(10.0, 100)
        assertFalse(noSpeech.silentAfterSpeech(1200))

        val t = WakeEndpoint()
        for (i in 0 until 3) t.update(10.0, 100)
        for (i in 0 until 5) t.update(4000.0, 100)
        assertTrue(t.speechSeen)
        for (i in 0 until 11) t.update(10.0, 100)
        assertFalse(t.silentAfterSpeech(1200))
        t.update(10.0, 100)
        assertTrue(t.silentAfterSpeech(1200))
        // seeded: speech is taken as heard already
        val s = WakeEndpoint(seedSpeech = true)
        for (i in 0 until 9) s.update(10.0, 100)
        assertTrue(s.silentAfterSpeech(900))
    }

    @Test
    fun thresholdFollowsSensitivity() {
        val model = WakeModel(listOf(WakeTemplate(arrayOf(FloatArray(WakeFeatures.COEFFS)))), 6f)
        assertEquals(4.5f, WakeCalibration.thresholdFor(model, 0f), 0.001f)
        assertEquals(6f, WakeCalibration.thresholdFor(model, 0.5f), 0.001f)
        assertEquals(7.8f, WakeCalibration.thresholdFor(model, 1f), 0.001f)
        assertTrue(WakeCalibration.thresholdFor(model, 0.25f) < WakeCalibration.thresholdFor(model, 0.75f))
        assertEquals(6f, WakeCalibration.thresholdFor(model, Float.NaN), 0.001f)
    }

    @Test
    fun buildModelNeedsFourUsableTakes() {
        val take: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        assertNull(WakeCalibration.buildModel(listOf(take, take, take)))
        val tiny: Array<FloatArray> = Array(5) { FloatArray(WakeFeatures.COEFFS) }
        assertNull(WakeCalibration.buildModel(listOf(take, take, take, tiny)))
        val model: WakeModel? = WakeCalibration.buildModel(listOf(take, take, take, take))
        assertNotNull(model)
        // identical takes: the floor applies
        assertEquals(WakeCalibration.MIN_BASE_THRESHOLD, model.baseThreshold, 0.0001f)
    }

    @Test
    fun withAliasesKeepsTheTemplates() {
        val take: Array<FloatArray> = WakeFeatures.mfcc(sweep(0.8, word))
        val model: WakeModel? = WakeCalibration.buildModel(listOf(take, take, take, take))
        assertNotNull(model)
        val updated: WakeModel = WakeCalibration.withAliases(model, listOf("hey muses"))
        assertEquals(model.templates.size, updated.templates.size)
        assertEquals(model.baseThreshold, updated.baseThreshold, 0.0001f)
        assertEquals(listOf("hey muses"), updated.aliases)
    }
}
