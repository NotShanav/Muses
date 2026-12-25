/*
 * Ported from BitChord PC 1.12 (karaoke/dsp.ts and karaoke/masks.ts), GPL-3.0.
 * Copyright (C) 2026 Kushagra Singh (BitChord). Part of Muses, GPL-3.0-or-later.
 *
 * Turns the lead vocal down in interleaved PCM by the open-unmix mask: each bin keeps
 * `1 - (1 - level) * mask` of itself. Periodic Hann of FFT samples every HOP, frame f centred
 * on sample f * HOP (the model's own front end). Output is the input LATENCY samples later.
 * Wherever the last four frames were left untouched (no mask, level 1) the output is that
 * delayed input itself, so 100% is the original audio exactly.
 */
package com.music.muses.playback.karaoke

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

const val KARAOKE_FFT: Int = 4096
const val KARAOKE_HOP: Int = 1024
const val KARAOKE_BINS: Int = KARAOKE_FFT / 2 + 1
const val KARAOKE_LATENCY: Int = KARAOKE_FFT

private const val OVERLAP = 1.5f // four Hann² a quarter-frame apart
private const val GLIDE = 0.5f
private const val SETTLED = 0.01f

private val WINDOW = FloatArray(KARAOKE_FFT) { (0.5 - 0.5 * cos(2 * PI * it / KARAOKE_FFT)).toFloat() }
private val COS = FloatArray(KARAOKE_FFT / 2) { cos(2 * PI * it / KARAOKE_FFT).toFloat() }
private val SIN = FloatArray(KARAOKE_FFT / 2) { sin(2 * PI * it / KARAOKE_FFT).toFloat() }
private val REVERSED: IntArray = IntArray(KARAOKE_FFT).also { table ->
    var j = 0
    for (i in 1 until KARAOKE_FFT) {
        var bit = KARAOKE_FFT shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        table[i] = j
    }
}

/** Fills one channel's mask values for the frame centred on a track sample; false when there is none yet. */
fun interface MaskAt {
    fun fill(centreSample: Long, channel: Int, into: FloatArray): Boolean
}

/** The model's vocal estimate as a share of the mix in one bin. */
fun maskOf(estimate: Float, mixture: Float): Float =
    if (mixture > 1e-9f) (estimate / mixture).coerceIn(0f, 1f) else 0f

class VocalCut(private val channels: Int = 2) {
    /** The slider: 1 leaves the vocal alone, 0 takes all of it the mask finds. */
    var level: Float = 1f

    /** The level in use, gliding toward [level] a frame at a time. */
    var applied: Float = 1f
        private set

    private var clean = true
    private var position = 0L
    private var filled = 0
    private var cutFrames = 0
    private var uncut = 0
    private val history = Array(channels) { FloatArray(KARAOKE_FFT) }
    private val sum = Array(channels) { FloatArray(KARAOKE_FFT) }
    private val ready = Array(channels) { FloatArray(KARAOKE_HOP) }
    private val re = FloatArray(KARAOKE_FFT)
    private val im = FloatArray(KARAOKE_FFT)
    private val mask = FloatArray(KARAOKE_BINS)

    /** At full level and playing the input back untouched. */
    val isClean: Boolean get() = applied == 1f && clean

    /**
     * Forgets everything; the next sample in is track sample [startSample].
     * The first [uncutFrames] frames leave the vocal alone, so a cut started mid-song glides in.
     */
    fun reset(startSample: Long = 0L, uncutFrames: Int = 0) {
        position = startSample
        filled = 0
        cutFrames = 0
        clean = true
        uncut = uncutFrames
        applied = if (uncutFrames > 0) 1f else level
        for (c in 0 until channels) {
            history[c].fill(0f)
            sum[c].fill(0f)
            ready[c].fill(0f)
        }
    }

    /** [frames] interleaved frames from [input] into [output]. */
    fun process(input: FloatArray, frames: Int, output: FloatArray, maskAt: MaskAt) {
        for (i in 0 until frames) {
            for (c in 0 until channels) {
                history[c][KARAOKE_FFT - KARAOKE_HOP + filled] = input[i * channels + c]
                output[i * channels + c] = ready[c][filled]
            }
            if (++filled == KARAOKE_HOP) {
                filled = 0
                position += KARAOKE_HOP
                frame(maskAt)
            }
        }
    }

    private fun frame(maskAt: MaskAt) {
        val target = if (uncut > 0) 1f else level
        if (uncut > 0) uncut--
        val step = target - applied
        applied = if (abs(step) < SETTLED) target else applied + step * GLIDE
        val centre = position - KARAOKE_FFT / 2
        var cut = false
        for (c in 0 until channels) {
            val x = history[c]
            val acc = sum[c]
            if (applied < 1f && maskAt.fill(centre, c, mask)) {
                cut = true
                for (t in 0 until KARAOKE_FFT) {
                    re[t] = x[t] * WINDOW[t]
                    im[t] = 0f
                }
                fft(re, im, false)
                for (k in 0 until KARAOKE_BINS) {
                    val keep = 1f - (1f - applied) * mask[k]
                    re[k] *= keep
                    im[k] *= keep
                }
                for (k in 1 until KARAOKE_FFT / 2) {
                    re[KARAOKE_FFT - k] = re[k]
                    im[KARAOKE_FFT - k] = -im[k]
                }
                fft(re, im, true)
                for (t in 0 until KARAOKE_FFT) acc[t] += re[t] * WINDOW[t] / OVERLAP
            } else {
                for (t in 0 until KARAOKE_FFT) acc[t] += x[t] * WINDOW[t] * WINDOW[t] / OVERLAP
            }
        }
        if (cut) cutFrames = KARAOKE_FFT / KARAOKE_HOP
        clean = cutFrames == 0
        for (c in 0 until channels) {
            // The block leaving now is covered by this frame and the three before it.
            (if (cutFrames > 0) sum[c] else history[c]).copyInto(ready[c], 0, 0, KARAOKE_HOP)
            sum[c].copyInto(sum[c], 0, KARAOKE_HOP, KARAOKE_FFT)
            sum[c].fill(0f, KARAOKE_FFT - KARAOKE_HOP, KARAOKE_FFT)
            history[c].copyInto(history[c], 0, KARAOKE_HOP, KARAOKE_FFT)
        }
        if (cutFrames > 0) cutFrames--
    }
}

/** In-place radix-2 FFT of KARAOKE_FFT points; the inverse is scaled by 1/N. */
private fun fft(re: FloatArray, im: FloatArray, inverse: Boolean) {
    for (i in 0 until KARAOKE_FFT) {
        val j = REVERSED[i]
        if (i < j) {
            val r = re[i]
            re[i] = re[j]
            re[j] = r
            val m = im[i]
            im[i] = im[j]
            im[j] = m
        }
    }
    val sign = if (inverse) 1f else -1f
    var length = 2
    while (length <= KARAOKE_FFT) {
        val half = length / 2
        val stride = KARAOKE_FFT / length
        for (start in 0 until KARAOKE_FFT step length) {
            for (k in 0 until half) {
                val wr = COS[k * stride]
                val wi = sign * SIN[k * stride]
                val a = start + k
                val b = a + half
                val tr = re[b] * wr - im[b] * wi
                val ti = re[b] * wi + im[b] * wr
                re[b] = re[a] - tr
                im[b] = im[a] - ti
                re[a] += tr
                im[a] += ti
            }
        }
        length = length shl 1
    }
    if (inverse) {
        for (i in 0 until KARAOKE_FFT) {
            re[i] /= KARAOKE_FFT
            im[i] /= KARAOKE_FFT
        }
    }
}

/**
 * [VocalCut] inside a player, without the latency showing. When the cut starts, its first
 * KARAOKE_LATENCY silent frames are thrown away, so the n-th frame handed on is still the n-th
 * frame of the track (the caller's clock needs no correction). When it stops, or the track
 * ends, the frames still held are handed on. While off, the caller's own array comes back.
 */
class KaraokeStream(val channels: Int) {
    private val cut = VocalCut(channels)
    private val tail = FloatArray(KARAOKE_LATENCY * channels)
    private var tailFrames = 0
    private var priming = 0
    private var buffer = FloatArray(0)

    var engaged: Boolean = false
        private set

    /** Samples (not frames) of the array last returned. */
    var outputCount: Int = 0
        private set

    /** Drops what is held: a seek, or another track. */
    fun reset() {
        engaged = false
    }

    fun process(
        input: FloatArray,
        count: Int,
        startSample: Long,
        wanted: Boolean,
        level: Float,
        maskAt: MaskAt,
    ): FloatArray {
        if (!engaged) {
            if (!wanted) {
                outputCount = count
                return input
            }
            engaged = true
            cut.level = level
            cut.reset(startSample, uncutFrames = KARAOKE_FFT / KARAOKE_HOP)
            priming = KARAOKE_LATENCY
            tailFrames = 0
        }
        cut.level = if (wanted) level else 1f
        var frames = run(input, count / channels, maskAt)
        // Back at full level and playing the original: hand over what is held and step aside.
        if (!wanted && cut.isClean) {
            tail.copyInto(buffer, frames * channels, (KARAOKE_LATENCY - tailFrames) * channels, tail.size)
            frames += tailFrames
            engaged = false
        }
        outputCount = frames * channels
        return buffer
    }

    /** The end of the track: the frames still held, or null when the cut is not running. */
    fun drain(maskAt: MaskAt): FloatArray? {
        if (!engaged) return null
        outputCount = run(FloatArray(KARAOKE_LATENCY * channels), KARAOKE_LATENCY, maskAt) * channels
        engaged = false
        return buffer
    }

    /** Runs [frames] through the cut; returns how many frames are now at the start of [buffer]. */
    private fun run(input: FloatArray, frames: Int, maskAt: MaskAt): Int {
        val wanted = (frames + KARAOKE_LATENCY) * channels
        if (buffer.size < wanted) buffer = FloatArray(wanted)
        cut.process(input, frames, buffer, maskAt)
        remember(input, frames)
        val drop = minOf(priming, frames)
        priming -= drop
        if (drop > 0) buffer.copyInto(buffer, 0, drop * channels, frames * channels)
        return frames - drop
    }

    private fun remember(input: FloatArray, frames: Int) {
        if (frames >= KARAOKE_LATENCY) {
            input.copyInto(tail, 0, (frames - KARAOKE_LATENCY) * channels, frames * channels)
        } else {
            tail.copyInto(tail, 0, frames * channels, tail.size)
            input.copyInto(tail, tail.size - frames * channels, 0, frames * channels)
        }
        tailFrames = minOf(KARAOKE_LATENCY, tailFrames + frames)
    }
}

/*
 * One track's vocal masks, a model window at a time. Window k starts at STEP_SEC * k and covers
 * ~22.3 s, so each overlaps the next by ~2.3 s; a frame reads the earlier window until
 * EDGE_SEC into the overlap (a window's padded edges are its least trustworthy part).
 */

/** 8 bits a cell, [channel][bin][frame] over the window's frames; frame 0 at [start] seconds. */
class MaskWindow(val start: Double, val values: ByteArray, val frames: Int)

/** Written by one worker thread, read by the audio thread. */
class MaskStore {
    private val windows = ConcurrentHashMap<Int, MaskWindow>()

    fun add(index: Int, window: MaskWindow) {
        windows[index] = window
    }

    fun has(index: Int): Boolean = windows.containsKey(index)

    /** Lets go of the windows wholly behind [sec]. */
    fun dropBefore(sec: Double) {
        val first = neededWindows(sec).first
        for (index in windows.keys) if (index < first) windows.remove(index)
    }

    private fun covering(index: Int, sec: Double, margin: Double): MaskWindow? =
        windows[index]?.takeIf { sec >= it.start && sec < it.start + it.frames / MODEL_FPS - margin }

    fun windowFor(sec: Double): MaskWindow? {
        val k = floor(sec / STEP_SEC).toInt()
        val own = covering(k, sec, 0.0)
        val earlier = covering(k - 1, sec, EDGE_SEC)
        return if (own != null && (sec - own.start >= EDGE_SEC || earlier == null)) own else earlier ?: own
    }

    /** Fills [into] for one channel of the frame centred on [trackSample] of a [sampleRate] stream. */
    fun maskAt(trackSample: Long, sampleRate: Int, channel: Int, into: FloatArray): Boolean {
        val sec = trackSample.toDouble() / sampleRate
        val window = windowFor(sec) ?: return false
        val frame = ((sec - window.start) * MODEL_FPS).roundToInt()
        if (frame < 0 || frame >= window.frames) return false
        val scale = sampleRate.toDouble() / MODEL_RATE
        val base = channel * KARAOKE_BINS
        for (bin in into.indices) {
            val b = minOf(KARAOKE_BINS - 1, floor(bin * scale + 0.5).toInt())
            into[bin] = (window.values[(base + b) * window.frames + frame].toInt() and 0xFF) / 255f
        }
        return true
    }

    companion object {
        const val STEP_SEC: Int = 20
        const val EDGE_SEC: Double = 1.0
        const val MODEL_RATE: Int = 44_100
        const val MODEL_FPS: Double = MODEL_RATE.toDouble() / KARAOKE_HOP

        /** Samples in one model window at MODEL_RATE: (960 - 1) hops. */
        const val WINDOW_SAMPLES: Int = 959 * KARAOKE_HOP

        /** The window under [sec] and the one after it. */
        fun neededWindows(sec: Double): Pair<Int, Int> {
            var first = floor(sec / STEP_SEC).toInt()
            if (first > 0 && sec - first * STEP_SEC < EDGE_SEC) first--
            return first to first + 1
        }
    }
}
