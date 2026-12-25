/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GridFit(val bpm: Double, val beatIntervalSec: Double, val offsetSec: Double, val residualMs: Double)

/** The period on which the ticks' phases line up best; gaps in the ticks do not break it. */
fun fitGrid(ticks: List<Double>): GridFit? {
    val n: Int = ticks.size
    if (n < 8) return null
    val gaps: List<Double> = (1 until n).map { ticks[it] - ticks[it - 1] }.sorted()
    val median: Double = gaps[gaps.size shr 1]
    if (!(median > 0)) return null

    var bestInterval: Double = median
    var bestCoherence = -1.0
    var bestPhase = 0.0
    fun scan(lo: Double, hi: Double, steps: Int) {
        for (k in 0..steps) {
            val interval: Double = lo + (hi - lo) * k / steps
            var c = 0.0
            var s = 0.0
            for (tick in ticks) {
                val a: Double = 2 * PI * tick / interval
                c += cos(a)
                s += sin(a)
            }
            val coherence: Double = hypot(c, s) / n
            if (coherence > bestCoherence) {
                bestCoherence = coherence
                bestInterval = interval
                bestPhase = atan2(s, c)
            }
        }
    }
    scan(median * 0.96, median * 1.04, 400)
    val step: Double = bestInterval * 0.0002
    scan(bestInterval - step, bestInterval + step, 40)

    val interval: Double = bestInterval
    val offset: Double = (((bestPhase / (2 * PI)) % 1) + 1) % 1 * interval
    val clip: Double = interval / 4
    var sum = 0.0
    for (tick in ticks) {
        val beats: Double = (tick - offset) / interval
        val r: Double = min(clip, abs(beats - floor(beats + 0.5)) * interval)
        sum += r * r
    }
    return GridFit(60 / interval, interval, offset, sqrt(sum / n) * 1000)
}

/** Folds tempo into 70-180 BPM. */
fun normalizeTempo(fit: GridFit): GridFit {
    var bpm: Double = fit.bpm
    var interval: Double = fit.beatIntervalSec
    if (!(bpm > 0) || !bpm.isFinite()) return fit
    while (bpm < 70) {
        bpm *= 2
        interval /= 2
    }
    while (bpm > 180) {
        bpm /= 2
        interval *= 2
    }
    return fit.copy(bpm = bpm, beatIntervalSec = interval)
}

/** A model's beats as a constant grid; null when there are no beats to build one from. */
fun localGrid(side: BeatSide): LocalGrid? {
    val first: Double = side.downbeats.firstOrNull() ?: side.beats.firstOrNull() ?: return null
    val fit: GridFit? = fitGrid(side.beats)
    val interval: Double = if (fit != null) normalizeTempo(fit).beatIntervalSec else 60 / side.bpm
    if (!(interval > 0) || !interval.isFinite()) return null
    // 0.55 (beatmatchable) lands at 0.33 and 0.95 at 1.
    return LocalGrid(60 / interval, interval, first, ((side.confidence - 0.35) / 0.6).coerceIn(0.0, 1.0))
}

data class AudibleBounds(val audibleStartSec: Double, val audibleEndSec: Double)

private const val WINDOW_SEC: Double = 0.05

/** Where the sound starts and ends: -45 dB under the loudest window is silence. */
fun audibleBounds(samples: FloatArray, sampleRate: Double): AudibleBounds {
    val window: Int = (WINDOW_SEC * sampleRate).roundToInt().coerceAtLeast(1)
    val rms: DoubleArray = windowRms(samples, window)
    val duration: Double = samples.size / sampleRate
    val peak: Double = rms.maxOrNull() ?: 0.0
    if (peak <= 0) return AudibleBounds(0.0, duration)
    val floorLevel: Double = peak * 10.0.pow(-45.0 / 20)
    var first = 0
    while (first < rms.size && rms[first] < floorLevel) first++
    var last: Int = rms.size - 1
    while (last > first && rms[last] < floorLevel) last--
    return AudibleBounds(min(duration, first * WINDOW_SEC), min(duration, (last + 1) * WINDOW_SEC))
}

/** RMS per window, normalised to a peak of 1. */
fun energyCurve(samples: FloatArray, sampleRate: Double, windowSec: Double): List<Double> {
    val rms: DoubleArray = windowRms(samples, (windowSec * sampleRate).roundToInt().coerceAtLeast(1))
    val peak: Double = (rms.maxOrNull() ?: 0.0).coerceAtLeast(1e-9)
    return rms.map { it / peak }
}

private fun windowRms(samples: FloatArray, window: Int): DoubleArray =
    DoubleArray((samples.size + window - 1) / window) { w ->
        val start: Int = w * window
        val end: Int = min(samples.size, start + window)
        var sum = 0.0
        for (i in start until end) sum += samples[i].toDouble() * samples[i]
        sqrt(sum / (end - start).coerceAtLeast(1))
    }
