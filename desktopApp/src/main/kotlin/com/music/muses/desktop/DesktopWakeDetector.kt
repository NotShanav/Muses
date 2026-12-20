package com.music.muses.desktop

import kotlin.math.ceil
import kotlin.math.max

/** WAKE W1: a detected wake word. [endSampleIndex] counts samples since the last [WakeScanner.reset]. */
internal data class WakeHit(val endSampleIndex: Long, val score: Float)

/** WAKE W1: what the listener (W2) needs from a detector, so tests can swap in a fake. */
internal interface WakeScanner {
    /** Feeds 16 kHz mono audio. Returns a hit when the wake word just ended, else null. Chunks should be short (20 to 100 ms). */
    fun feed(pcm16k: ShortArray): WakeHit?
    fun reset()
}

/**
 * WAKE W1: always-on-safe template matcher. Buffers audio into 25 ms / 10 ms frames, keeps a rolling window of
 * MFCC frames (about 1.4 x the longest template), and only while the [WakeGate] says speech, at most every 50 ms,
 * matches EVERY template against it with [WakeDtw.subsequence]. A check is good when the best cost is at or below
 * `threshold()` (read at every check, so sensitivity changes apply live). Two good checks in a row make a hit,
 * then a 1.5 s cooldown. Frame results do not depend on how the audio was chunked. A chunk that holds more than
 * one hit (longer than the cooldown) reports only the first. Not thread-safe: one thread feeds it.
 */
internal class WakeDetector(model: WakeModel, private val threshold: () -> Float) : WakeScanner {

    private val templates: List<Array<FloatArray>> = model.templates.map { t -> t.frames }.filter { f -> f.isNotEmpty() }
    private val minFrames: Int = if (templates.isEmpty()) 0 else templates.minOf { t -> t.size }
    private val capacity: Int = if (templates.isEmpty()) 1 else max(1, ceil(templates.maxOf { t -> t.size } * WINDOW_FACTOR).toInt())

    private val extractor = WakeFrameExtractor()
    private val gate = WakeGate()
    private val frameScratch = FloatArray(WakeFeatures.COEFFS)
    private val ring: Array<FloatArray> = Array(capacity) { FloatArray(WakeFeatures.COEFFS) }
    private val ringVoiced = BooleanArray(capacity)
    private val work: Array<FloatArray> = Array(capacity) { FloatArray(WakeFeatures.COEFFS) }
    private val workVoiced = BooleanArray(capacity)
    private val carry = ShortArray(WakeFeatures.FRAME_SAMPLES)

    private var carryLen: Int = 0
    private var ringHead: Int = 0
    private var ringCount: Int = 0
    private var framesProduced: Long = 0L
    private var framesSinceCheck: Int = 0
    private var goodInARow: Int = 0
    private var cooldownLeft: Int = 0

    override fun feed(pcm16k: ShortArray): WakeHit? {
        if (templates.isEmpty() || pcm16k.isEmpty()) return null
        val total: Int = carryLen + pcm16k.size
        val buf: ShortArray
        if (carryLen == 0) {
            buf = pcm16k
        } else {
            buf = ShortArray(total)
            System.arraycopy(carry, 0, buf, 0, carryLen)
            System.arraycopy(pcm16k, 0, buf, carryLen, pcm16k.size)
        }
        var first: WakeHit? = null
        var pos = 0
        while (pos + WakeFeatures.FRAME_SAMPLES <= total) {
            val hit: WakeHit? = onFrame(buf, pos)
            if (hit != null && first == null) first = hit
            pos += WakeFeatures.HOP_SAMPLES
        }
        carryLen = total - pos
        if (carryLen > 0) System.arraycopy(buf, pos, carry, 0, carryLen)
        return first
    }

    override fun reset() {
        gate.reset()
        carryLen = 0
        ringHead = 0
        ringCount = 0
        framesProduced = 0L
        framesSinceCheck = 0
        goodInARow = 0
        cooldownLeft = 0
        for (row in ring) java.util.Arrays.fill(row, 0f)
        java.util.Arrays.fill(ringVoiced, false)
    }

    private fun onFrame(buf: ShortArray, pos: Int): WakeHit? {
        extractor.extract(buf, pos, frameScratch)
        val rms: Double = VoiceAudio.rms(buf, pos, pos + WakeFeatures.FRAME_SAMPLES)
        val open: Boolean = gate.update(rms)
        System.arraycopy(frameScratch, 0, ring[ringHead], 0, WakeFeatures.COEFFS)
        ringVoiced[ringHead] = open
        ringHead = (ringHead + 1) % capacity
        if (ringCount < capacity) ringCount += 1
        framesProduced += 1L
        framesSinceCheck += 1

        if (cooldownLeft > 0) {
            cooldownLeft -= 1
            goodInARow = 0
            return null
        }
        if (!open) {
            goodInARow = 0
            return null
        }
        if (framesSinceCheck < CHECK_EVERY_FRAMES || ringCount < minFrames) return null
        framesSinceCheck = 0

        // Window = the last ringCount frames, oldest first, mean-normalised over its speech-like frames.
        val oldest: Int = (ringHead - ringCount + capacity) % capacity
        for (k in 0 until ringCount) {
            val src: Int = (oldest + k) % capacity
            System.arraycopy(ring[src], 0, work[k], 0, WakeFeatures.COEFFS)
            workVoiced[k] = ringVoiced[src]
        }
        val window: Array<FloatArray> = Array(ringCount) { k -> work[k] }
        WakeFeatures.subtractMean(window, workVoiced)

        var bestCost: Float = WakeDtw.NO_MATCH
        var bestEnd: Int = -1
        for (t in templates) {
            val match: WakeMatch = WakeDtw.subsequence(t, window)
            if (match.endIndex >= 0 && match.cost < bestCost) {
                bestCost = match.cost
                bestEnd = match.endIndex
            }
        }
        if (bestEnd < 0 || bestCost > threshold()) {
            goodInARow = 0
            return null
        }
        goodInARow += 1
        if (goodInARow < GOOD_CHECKS_NEEDED) return null

        goodInARow = 0
        cooldownLeft = COOLDOWN_FRAMES
        val lastFrame: Long = framesProduced - 1L
        val matchFrame: Long = lastFrame - (ringCount - 1 - bestEnd).toLong()
        val endSample: Long = matchFrame * WakeFeatures.HOP_SAMPLES.toLong() + WakeFeatures.FRAME_SAMPLES.toLong()
        return WakeHit(endSample, bestCost)
    }

    companion object {
        const val WINDOW_FACTOR: Double = 1.4
        const val CHECK_EVERY_FRAMES: Int = 5          // 50 ms
        const val GOOD_CHECKS_NEEDED: Int = 2
        const val COOLDOWN_FRAMES: Int = 150           // 1.5 s
    }
}
