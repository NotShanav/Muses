/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import com.music.muses.playback.smart.TrackAnalysis

/** A stored analysis as the planner reads it; a stub without a grid when [TrackAnalysis.mix] is absent. */
fun TrackAnalysis.toAutoMixTrack(): AutoMixTrack {
    val m: MixAnalysis = mix ?: return AutoMixTrack(fileKey = trackId, durationSec = duration)
    return AutoMixTrack(
        fileKey = trackId,
        durationSec = duration,
        bpm = m.headGrid?.bpm,
        beatIntervalSec = m.headGrid?.beatIntervalSec,
        firstDownbeatSec = m.headGrid?.firstDownbeatSec,
        gridConfidence = m.headGrid?.gridConfidence ?: 0.0,
        camelot = m.camelot,
        keyConfidence = m.keyConfidence,
        energyCurve = m.energyCurve,
        introEndSec = m.introEndSec,
        outroStartSec = m.outroStartSec,
        audibleStartSec = m.audibleStartSec,
        audibleEndSec = m.audibleEndSec,
        hasTailGrid = true,
        tailGrid = m.tailGrid,
        headBeats = m.headBeats,
        tailBeats = m.tailBeats,
        vocals = m.vocals,
    )
}
