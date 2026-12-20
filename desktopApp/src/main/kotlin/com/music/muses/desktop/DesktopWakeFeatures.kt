package com.music.muses.desktop

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * WAKE W1: MFCC features for the wake word matcher. Pure maths, no I/O.
 * 16 kHz mono 16-bit audio, 25 ms Hamming frames every 10 ms, FFT 512, 26 mel filters, DCT, keep c1..c12.
 * The tables are built once and only read afterwards, so [mfcc] is safe to call from any thread.
 */
internal object WakeFeatures {
    const val HOP_SAMPLES: Int = 160
    const val FRAME_SAMPLES: Int = 400
    const val COEFFS: Int = 12
    const val FRAMES_PER_SECOND: Int = 100

    internal const val FFT_SIZE: Int = 512
    internal const val MEL_FILTERS: Int = 26
    private const val BINS: Int = FFT_SIZE / 2 + 1
    private const val LOW_HZ: Double = 100.0
    private const val HIGH_HZ: Double = 7600.0
    private const val PRE_EMPHASIS: Double = 0.97
    private const val ENERGY_FLOOR: Double = 1.0

    private val hamming: DoubleArray = DoubleArray(FRAME_SAMPLES) { n ->
        0.54 - 0.46 * cos(2.0 * PI * n / (FRAME_SAMPLES - 1).toDouble())
    }
    private val fftCos: DoubleArray = DoubleArray(FFT_SIZE / 2) { k -> cos(2.0 * PI * k / FFT_SIZE.toDouble()) }
    private val fftSin: DoubleArray = DoubleArray(FFT_SIZE / 2) { k -> -sin(2.0 * PI * k / FFT_SIZE.toDouble()) }
    private val bitReverse: IntArray = buildBitReverse()
    private val filterBank: Array<DoubleArray> = buildFilterBank()
    private val dct: Array<DoubleArray> = buildDct()

    /** One FloatArray(COEFFS) per frame, mean-normalised over the clip. Empty when [pcm] is shorter than one frame. */
    fun mfcc(pcm: ShortArray): Array<FloatArray> {
        if (pcm.size < FRAME_SAMPLES) return emptyArray()
        val count: Int = (pcm.size - FRAME_SAMPLES) / HOP_SAMPLES + 1
        val extractor = WakeFrameExtractor()
        val frames: Array<FloatArray> = Array(count) { FloatArray(COEFFS) }
        for (f in 0 until count) {
            extractor.extract(pcm, f * HOP_SAMPLES, frames[f])
        }
        subtractMean(frames, null)
        return frames
    }

    /**
     * Subtracts the per-coefficient mean from every frame, in place. When [use] is not null only frames
     * with `use[i] == true` count towards the mean (all frames when none is flagged).
     */
    internal fun subtractMean(frames: Array<FloatArray>, use: BooleanArray?) {
        if (frames.isEmpty()) return
        val sum = DoubleArray(COEFFS)
        var n = 0
        for (i in frames.indices) {
            if (use != null && !use[i]) continue
            val row: FloatArray = frames[i]
            for (c in 0 until COEFFS) sum[c] += row[c].toDouble()
            n++
        }
        if (n == 0) {
            for (i in frames.indices) {
                val row: FloatArray = frames[i]
                for (c in 0 until COEFFS) sum[c] += row[c].toDouble()
            }
            n = frames.size
        }
        val mean = FloatArray(COEFFS) { c -> (sum[c] / n.toDouble()).toFloat() }
        for (row in frames) {
            for (c in 0 until COEFFS) row[c] = row[c] - mean[c]
        }
    }

    /** Raw (not mean-normalised) c1..c12 of the frame starting at [start]. Uses the tables above and the caller's scratch. */
    internal fun rawFrame(pcm: ShortArray, start: Int, out: FloatArray, re: DoubleArray, im: DoubleArray, mel: DoubleArray) {
        // Pre-emphasis inside the frame only (so a frame never depends on the one before it), then the window.
        var prev: Double = pcm[start].toDouble()
        for (n in 0 until FRAME_SAMPLES) {
            val x: Double = pcm[start + n].toDouble()
            re[n] = (x - PRE_EMPHASIS * prev) * hamming[n]
            prev = x
        }
        for (n in FRAME_SAMPLES until FFT_SIZE) re[n] = 0.0
        for (n in 0 until FFT_SIZE) im[n] = 0.0
        fft(re, im)
        // Power spectrum, mel energies, log.
        for (m in 0 until MEL_FILTERS) {
            val w: DoubleArray = filterBank[m]
            var e = 0.0
            for (k in 0 until BINS) {
                val wk: Double = w[k]
                if (wk != 0.0) e += wk * (re[k] * re[k] + im[k] * im[k])
            }
            mel[m] = ln(max(e, ENERGY_FLOOR))
        }
        for (c in 0 until COEFFS) {
            val row: DoubleArray = dct[c]
            var s = 0.0
            for (m in 0 until MEL_FILTERS) s += row[m] * mel[m]
            out[c] = s.toFloat()
        }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n: Int = FFT_SIZE
        for (i in 0 until n) {
            val j: Int = bitReverse[i]
            if (j > i) {
                val tr: Double = re[i]; re[i] = re[j]; re[j] = tr
                val ti: Double = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var size = 2
        while (size <= n) {
            val half: Int = size / 2
            val step: Int = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr: Double = fftCos[k]
                    val wi: Double = fftSin[k]
                    val xr: Double = re[j + half] * wr - im[j + half] * wi
                    val xi: Double = re[j + half] * wi + im[j + half] * wr
                    re[j + half] = re[j] - xr
                    im[j + half] = im[j] - xi
                    re[j] = re[j] + xr
                    im[j] = im[j] + xi
                    k += step
                }
                start += size
            }
            size *= 2
        }
    }

    private fun buildBitReverse(): IntArray {
        val bits: Int = Integer.numberOfTrailingZeros(FFT_SIZE)
        return IntArray(FFT_SIZE) { i -> Integer.reverse(i) ushr (32 - bits) }
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * Math.log10(1.0 + hz / 700.0)

    private fun melToHz(mel: Double): Double = 700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0)

    private fun buildFilterBank(): Array<DoubleArray> {
        val lowMel: Double = hzToMel(LOW_HZ)
        val highMel: Double = hzToMel(HIGH_HZ)
        val points = DoubleArray(MEL_FILTERS + 2) { i ->
            melToHz(lowMel + (highMel - lowMel) * i / (MEL_FILTERS + 1).toDouble())
        }
        val binHz: Double = VoiceAudio.SAMPLE_RATE.toDouble() / FFT_SIZE.toDouble()
        return Array(MEL_FILTERS) { m ->
            val left: Double = points[m]
            val centre: Double = points[m + 1]
            val right: Double = points[m + 2]
            DoubleArray(BINS) { k ->
                val f: Double = k * binHz
                when {
                    f <= left || f >= right -> 0.0
                    f <= centre -> (f - left) / (centre - left)
                    else -> (right - f) / (right - centre)
                }
            }
        }
    }

    private fun buildDct(): Array<DoubleArray> {
        val scale: Double = sqrt(2.0 / MEL_FILTERS.toDouble())
        return Array(COEFFS) { c ->
            // c1..c12: row index 0 is coefficient 1 (c0 is dropped).
            DoubleArray(MEL_FILTERS) { m -> scale * cos(PI * (c + 1) * (m + 0.5) / MEL_FILTERS.toDouble()) }
        }
    }
}

/** Reusable scratch for computing one frame at a time. Not thread-safe: one per thread. */
internal class WakeFrameExtractor {
    private val re = DoubleArray(WakeFeatures.FFT_SIZE)
    private val im = DoubleArray(WakeFeatures.FFT_SIZE)
    private val mel = DoubleArray(WakeFeatures.MEL_FILTERS)

    /** Raw c1..c12 of the [WakeFeatures.FRAME_SAMPLES] samples starting at [start] into [out]. */
    fun extract(pcm: ShortArray, start: Int, out: FloatArray) {
        WakeFeatures.rawFrame(pcm, start, out, re, im, mel)
    }
}
