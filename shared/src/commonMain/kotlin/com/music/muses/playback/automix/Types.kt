/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

data class CamelotKey(val num: Int, val letter: Char)

/** Beat This!'s beats and downbeats over one window, on the track's timeline. */
data class BeatSide(
    val beats: List<Double>,
    val downbeats: List<Double>,
    val bpm: Double,
    /** 0.35-0.95, beatmatchable from 0.55. */
    val confidence: Double,
)

/** The vocal curve over one window: curve[i] is at startSec + i / fps. */
data class VocalWindow(val startSec: Double, val fps: Double, val curve: List<Double>)

/** A beat grid fitted to one stretch of the track. */
data class LocalGrid(
    val bpm: Double,
    val beatIntervalSec: Double,
    val firstDownbeatSec: Double,
    val gridConfidence: Double,
)

/** What AutoMix measures on top of Muses' own analysis. */
data class MixAnalysis(
    val headGrid: LocalGrid? = null,
    val tailGrid: LocalGrid? = null,
    val headBeats: BeatSide? = null,
    val tailBeats: BeatSide? = null,
    val vocals: List<VocalWindow> = emptyList(),
    val audibleStartSec: Double = 0.0,
    val audibleEndSec: Double = 0.0,
    /** 0-1 of peak, one value per 16 beats (4 s without a grid). */
    val energyCurve: List<Double> = emptyList(),
    val camelot: CamelotKey? = null,
    val keyConfidence: Double = 0.0,
    val introEndSec: Double? = null,
    val outroStartSec: Double? = null,
)

/** One song as the planner reads it. */
data class AutoMixTrack(
    val fileKey: String,
    val durationSec: Double,
    val bpm: Double? = null,
    val beatIntervalSec: Double? = null,
    val firstDownbeatSec: Double? = null,
    val gridConfidence: Double = 0.0,
    val camelot: CamelotKey? = null,
    val keyConfidence: Double = 0.0,
    val energyCurve: List<Double> = emptyList(),
    val introEndSec: Double? = null,
    val outroStartSec: Double? = null,
    val audibleStartSec: Double? = null,
    val audibleEndSec: Double? = null,
    /** True when the end of the track was measured separately, even if [tailGrid] is null. */
    val hasTailGrid: Boolean = false,
    val tailGrid: LocalGrid? = null,
    val headBeats: BeatSide? = null,
    val tailBeats: BeatSide? = null,
    val vocals: List<VocalWindow> = emptyList(),
)
