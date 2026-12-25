/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.ceil
import kotlin.math.floor

const val BEATS_PER_BAR: Int = 4
const val BEATS_PER_PHRASE: Int = 32

data class Grid(val beatSec: Double, val barSec: Double, val phraseSec: Double, val downbeatSec: Double, val bpm: Double)

fun gridOf(a: AutoMixTrack): Grid? {
    val bpm: Double = a.bpm?.takeIf { it > 0 } ?: return null
    val beat: Double = a.beatIntervalSec?.takeIf { it > 0 } ?: return null
    val first: Double = a.firstDownbeatSec ?: return null
    return Grid(beat, beat * BEATS_PER_BAR, beat * BEATS_PER_PHRASE, first, bpm)
}

/** The analysis as the outgoing side of a blend sees it: grid fields swapped for the tail grid. */
fun asOutgoing(a: AutoMixTrack): AutoMixTrack {
    if (!a.hasTailGrid) return a
    val t: LocalGrid = a.tailGrid
        ?: return a.copy(beatIntervalSec = null, firstDownbeatSec = null, gridConfidence = 0.0)
    return a.copy(
        bpm = t.bpm,
        beatIntervalSec = t.beatIntervalSec,
        firstDownbeatSec = t.firstDownbeatSec,
        gridConfidence = t.gridConfidence,
    )
}

fun phraseAtOrBefore(g: Grid, t: Double): Double = g.downbeatSec + floor((t - g.downbeatSec) / g.phraseSec) * g.phraseSec

fun phraseAtOrAfter(g: Grid, t: Double): Double = g.downbeatSec + ceil((t - g.downbeatSec) / g.phraseSec) * g.phraseSec

fun downbeatAtOrAfter(g: Grid, t: Double): Double = g.downbeatSec + ceil((t - g.downbeatSec) / g.barSec) * g.barSec
