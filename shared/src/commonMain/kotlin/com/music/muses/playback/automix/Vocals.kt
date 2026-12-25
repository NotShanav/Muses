/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A vocal-mask frame above this is sung. */
const val VOCAL_ACTIVE: Double = 0.25

data class MaskStats(val share: Double, val longestRunSec: Double)

/** How much of [from, to) is sung; null when the windows cover under 80% of it. */
fun maskStats(windows: List<VocalWindow>, from: Double, to: Double): MaskStats? {
    var sung = 0
    var n = 0
    var covered = 0.0
    var run = 0
    var longest = 0
    var fps = 1.0
    for (w in windows) {
        val a: Int = max(0, ceil((from - w.startSec) * w.fps).toInt())
        val b: Int = min(w.curve.size, floor((to - w.startSec) * w.fps).toInt())
        for (i in a until b) {
            n++
            if (w.curve[i] > VOCAL_ACTIVE) {
                sung++
                run++
                longest = max(longest, run)
            } else {
                run = 0
            }
        }
        if (b > a) {
            covered += (b - a) / w.fps
            fps = w.fps
        }
    }
    return if (n > 0 && covered >= (to - from) * 0.8) MaskStats(sung.toDouble() / n, longest / fps) else null
}

fun sungShare(windows: List<VocalWindow>, from: Double, to: Double): Double? =
    if (windows.isEmpty() || !(to > from)) null else maskStats(windows, from, to)?.share
