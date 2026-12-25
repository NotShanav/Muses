/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Blend lengths, in bars, a listener can choose from. */
val AUTOMIX_BARS: List<Int> = listOf(4, 8, 16)

const val MIN_GRID_CONFIDENCE: Double = 0.2
private const val FADE_CAP_SEC: Double = 20.0
private const val FADE_CAP_SHARE: Double = 0.25
private const val END_GUARD_SEC: Double = 0.3
private val BAR_STEPS: List<Int> = listOf(16, 8, 4, 2, 1)
private const val KEY_CONFIDENT: Double = 0.5
private const val SUNG_SHARE: Double = 0.3
private const val SOFT_BEAT_CONFIDENCE: Double = 0.5
private const val STRONG_ENTRY: Double = 0.8
private const val SCORE_SPAN_SEC: Double = 15.0
private const val IN_TAIL_GUARD_SEC: Double = 15.0
private const val MAX_SLOW_DOWN: Double = 0.1
private const val MAX_SPEED_UP: Double = 0.25

data class PlanInput(
    /** The outgoing song as stored; its tail grid is applied here. */
    val outgoing: AutoMixTrack,
    /** The incoming song, or a stub without a grid. */
    val incoming: AutoMixTrack,
    /** Both are real analyses, not stubs. */
    val haveAnalysis: Boolean,
    /** The earliest outgoing position a blend can start at. */
    val earliestOutSec: Double,
    val outRate: Double = 1.0,
    /** The listener's longest blend, in bars. */
    val maxBars: Int = 16,
    val inDeckDurationSec: Double = 0.0,
    /** Set to make this join gapless whatever the analysis says. */
    val seamReason: String? = null,
)

data class MixPlan(
    val style: StyleId,
    val decision: Decision,
    val mixOutTrackTime: Double,
    val mixInTrackTime: Double,
    val inStartDelaySec: Double,
    val durationSec: Double,
    val rate: Double,
    val bars: Int?,
    val beatSec: Double?,
    val bassSwapAt: Double?,
    val facts: PairFacts,
)

/** [rate] is the incoming song's playback rate, outgoing BPM over incoming BPM. */
fun stretchAllowed(rate: Double): Boolean = if (rate >= 1) rate - 1 <= MAX_SPEED_UP else 1 - rate <= MAX_SLOW_DOWN

/** Weaker grids get shorter blends. */
fun effectiveBlendBars(requested: Int, fromConfidence: Double, toConfidence: Double): Int {
    val confidence: Double = min(fromConfidence, toConfidence)
    return when {
        confidence >= 0.6 -> requested
        confidence >= 0.45 -> min(requested, 8)
        else -> min(requested, 4)
    }
}

/** Folds half and double time so the stretch stays near 1. */
private fun foldRate(raw: Double): Double {
    var best: Double = raw
    for (r in listOf(raw / 2, raw * 2)) if (abs(r - 1) < abs(best - 1)) best = r
    return best
}

private fun usableGrid(a: AutoMixTrack): Grid? = if (a.gridConfidence >= MIN_GRID_CONFIDENCE) gridOf(a) else null

private fun energyAt(a: AutoMixTrack, t: Double): Double {
    val curve: List<Double> = a.energyCurve
    if (curve.isEmpty()) return 0.5
    val beat: Double? = a.beatIntervalSec ?: a.tailGrid?.beatIntervalSec
    val windowSec: Double = if (beat != null && beat > 0) beat * 16 else 4.0
    return curve[floor(t / windowSec).toInt().coerceIn(0, curve.size - 1)]
}

/** Never start the incoming track at or past its own mix-out window. */
fun clampMixIn(mixIn: Double, to: AutoMixTrack, blendInputSec: Double, deckDurationSec: Double): Double {
    val safe: Double = max(0.0, mixIn)
    val known: Double = if (deckDurationSec > 0) deckDurationSec else to.durationSec
    if (known <= 0) return safe
    val outro: Double? = to.outroStartSec
    val tail: Double = if (outro != null && outro > 0 && outro <= known) outro else known
    return min(safe, max(0.0, tail - blendInputSec - IN_TAIL_GUARD_SEC))
}

/** The phrase that ends a blend of [blendIn] seconds at the outro, inside the song's sound. */
private fun naturalExit(out: AutoMixTrack, g: Grid, audibleEnd: Double, blendIn: Double): Double {
    val outro: Double = min(out.outroStartSec ?: audibleEnd, audibleEnd)
    return max(0.0, min(phraseAtOrBefore(g, outro - blendIn), phraseAtOrBefore(g, audibleEnd - blendIn - g.barSec)))
}

/** [inSpan] before the phrase where the song reaches full energy, never before its first downbeat. */
private fun naturalEntry(inn: AutoMixTrack, g: Grid, inSpan: Double): Double {
    val full: Double = phraseAtOrAfter(g, max(inn.introEndSec ?: 0.0, g.downbeatSec))
    return max(g.downbeatSec, full - inSpan)
}

private class Spot(val x: Double, val y: Double, val score: Double)

fun planTransition(input: PlanInput): MixPlan {
    val rawOut: AutoMixTrack = input.outgoing
    val out: AutoMixTrack = asOutgoing(rawOut)
    val inn: AutoMixTrack = input.incoming
    val outRate: Double = if (input.outRate > 0) input.outRate else 1.0
    val outDur: Double = out.durationSec
    val measuredEnd: Double? = out.audibleEndSec
    val audibleEnd: Double = min(outDur, if (measuredEnd != null && measuredEnd > 1) measuredEnd else outDur)
    val inStart: Double = max(0.0, inn.audibleStartSec ?: 0.0)
    val earliest: Double = max(0.0, input.earliestOutSec)
    val fadeCap: Double = min(FADE_CAP_SEC, FADE_CAP_SHARE * outDur)
    val runwaySec: Double = max(0.0, (audibleEnd - END_GUARD_SEC - earliest) / outRate)
    val inDeckDur: Double = input.inDeckDurationSec

    val outGrid: Grid? = usableGrid(out)
    val inGrid: Grid? = if (input.haveAnalysis) usableGrid(inn) else null
    var rate = 1.0
    var beatLocked = false
    if (outGrid != null && inGrid != null) {
        rate = foldRate(outGrid.bpm * outRate / inGrid.bpm)
        beatLocked = stretchAllowed(rate)
    }
    val barOutSec: Double? = outGrid?.let { it.barSec / outRate }
    val barsAvailable: Int = if (barOutSec != null) floor(min(runwaySec, fadeCap) / barOutSec).toInt() else 0

    // The natural stretches an 8-bar blend would cover.
    val probeOut: Double =
        if (outGrid != null) naturalExit(out, outGrid, audibleEnd, 8 * outGrid.barSec) else max(0.0, audibleEnd - 10)
    val probeOutEnd: Double = if (outGrid != null) probeOut + 8 * outGrid.barSec else audibleEnd
    val probeIn: Double = if (inGrid != null) naturalEntry(inn, inGrid, 8 * inGrid.barSec) else inStart
    val probeInEnd: Double = probeIn + if (inGrid != null) 8 * inGrid.barSec else 10.0

    val outSung: Double = sungShare(rawOut.vocals, probeOut, probeOutEnd) ?: 0.0
    val inSung: Double = if (input.haveAnalysis) sungShare(inn.vocals, probeIn, probeInEnd) ?: 0.0 else 0.0
    val outConf: Double? = rawOut.tailBeats?.confidence
    val inConf: Double? = if (input.haveAnalysis) inn.headBeats?.confidence else null
    val outKey: CamelotKey? = out.camelot
    val inKey: CamelotKey? = inn.camelot
    val facts = PairFacts(
        haveAnalysis = input.haveAnalysis,
        outGrid = outGrid != null,
        beatLocked = beatLocked,
        keysClash = input.haveAnalysis && outKey != null && inKey != null &&
            out.keyConfidence >= KEY_CONFIDENT && inn.keyConfidence >= KEY_CONFIDENT &&
            camelotScore(outKey, inKey) == 0.0,
        vocalClash = outSung > SUNG_SHARE && inSung > SUNG_SHARE,
        soft = input.haveAnalysis && ((outConf != null && outConf < SOFT_BEAT_CONFIDENCE) ||
            (inConf != null && inConf < SOFT_BEAT_CONFIDENCE)),
        strongEntry = input.haveAnalysis && energyAt(inn, probeIn) >= STRONG_ENTRY,
        runwaySec = runwaySec,
        barsAvailable = barsAvailable,
        outId = out.fileKey,
        inId = inn.fileKey,
    )

    var decision: Decision = input.seamReason
        ?.let { Decision(styleOf(StyleId.SEAM), StyleId.SEAM, "seam", it) }
        ?: selectStrategy(facts)

    // A gapless join: the next song starts as this one's sound ends.
    if (decision.style.id == StyleId.SEAM) {
        val dur: Double = decision.style.seconds ?: 0.08
        return MixPlan(
            style = StyleId.SEAM,
            decision = decision,
            mixOutTrackTime = max(earliest, audibleEnd - dur * outRate),
            mixInTrackTime = clampMixIn(inStart, inn, dur, inDeckDur),
            inStartDelaySec = 0.0,
            durationSec = dur,
            rate = 1.0,
            bars = null,
            beatSec = null,
            bassSwapAt = null,
            facts = facts,
        )
    }

    // A grid style: on the outgoing song's bars.
    if (decision.style.onGrid && outGrid != null && barOutSec != null) {
        val style: Style = decision.style
        var cap: Int = minOf(style.bars ?: 8, input.maxBars, barsAvailable)
        if (style.beatMatched) cap = min(cap, effectiveBlendBars(cap, out.gridConfidence, inn.gridConfidence))
        var bars: Int = BAR_STEPS.firstOrNull { it <= cap } ?: 0
        var blendIn: Double = bars * outGrid.barSec

        // Exits: the natural one first, then whole phrases around it that still fit.
        val anchor: Double = naturalExit(out, outGrid, audibleEnd, blendIn)
        val latest: Double = audibleEnd - END_GUARD_SEC - blendIn
        var exits: List<Double> = listOf(0, -1, 1, -2, 2)
            .map { anchor + it * outGrid.phraseSec }
            .filter { it >= 0 && it >= earliest - 1e-6 && it <= latest + 1e-6 }
        if (exits.isEmpty()) {
            val x: Double = downbeatAtOrAfter(outGrid, earliest)
            val room: Double = audibleEnd - END_GUARD_SEC - x
            val limit: Int = min(bars, floor(room / outGrid.barSec).toInt())
            bars = BAR_STEPS.firstOrNull { it <= limit } ?: 0
            blendIn = bars * outGrid.barSec
            exits = if (bars > 0) listOf(x) else emptyList()
        }
        if (bars > 0 && exits.isNotEmpty()) {
            val durationSec: Double = bars * barOutSec
            val inSpan: Double = if (style.beatMatched) durationSec * rate else durationSec * (1 - style.inStartsAt)
            val inAnchor: Double
            val entries: List<Double>
            if (style.beatMatched && inGrid != null) {
                inAnchor = naturalEntry(inn, inGrid, inSpan)
                entries = (listOf(0, -1, 1).map { inAnchor + it * inGrid.phraseSec } + inGrid.downbeatSec)
                    .filter { it >= inGrid.downbeatSec - 1e-6 }
                    .distinct()
            } else {
                inAnchor = inGrid?.downbeatSec ?: inStart
                entries = listOf(inAnchor)
            }

            var best = Spot(exits.first(), entries.first(), Double.NEGATIVE_INFINITY)
            for (x in exits) {
                val vOut: Double = sungShare(rawOut.vocals, x, x + blendIn) ?: 0.0
                for (y in entries) {
                    val vIn: Double = if (input.haveAnalysis) sungShare(inn.vocals, y, y + inSpan) ?: 0.0 else 0.0
                    val score: Double = 0.6 * (1 - abs(energyAt(rawOut, x) - energyAt(inn, y))) -
                        0.25 * min(1.0, abs(x - anchor) / SCORE_SPAN_SEC) -
                        0.15 * min(1.0, abs(y - inAnchor) / SCORE_SPAN_SEC) -
                        0.4 * vOut * vIn
                    if (score > best.score + 1e-9) best = Spot(x, y, score)
                }
            }

            var mixIn: Double = best.y
            val clamped: Double = clampMixIn(mixIn, inn, inSpan, inDeckDur)
            mixIn = if (clamped < mixIn && inGrid != null) {
                // Pulled earlier by whole phrases or bars, so the beats keep their phase.
                val over: Double = mixIn - clamped
                val byPhrase: Double = mixIn - ceil(over / inGrid.phraseSec) * inGrid.phraseSec
                val byBar: Double = mixIn - ceil(over / inGrid.barSec) * inGrid.barSec
                if (byPhrase >= 0) byPhrase else if (byBar >= 0) byBar else clamped
            } else {
                clamped
            }

            return MixPlan(
                style = style.id,
                decision = decision,
                mixOutTrackTime = best.x,
                mixInTrackTime = mixIn,
                inStartDelaySec = style.inStartsAt * durationSec,
                durationSec = durationSec,
                rate = if (style.beatMatched) rate else 1.0,
                bars = bars,
                beatSec = outGrid.beatSec / outRate,
                bassSwapAt = style.bassSwapAt,
                facts = facts,
            )
        }
        // No bar fits: a short crossfade instead.
        decision = decision.copy(style = styleOf(StyleId.CROSSFADE), substitute = "no-room ${style.id.key} → crossfade")
    }

    // An off-grid style: a time-based blend into the audible end.
    val style: Style = if (decision.style.onGrid) styleOf(StyleId.CROSSFADE) else decision.style
    if (style.id != decision.style.id) {
        decision = decision.copy(style = style, substitute = "no-grid ${decision.style.id.key} → crossfade")
    }
    val durationSec: Double = max(0.5, minOf(style.seconds ?: 8.0, fadeCap, runwaySec))
    return MixPlan(
        style = style.id,
        decision = decision,
        mixOutTrackTime = max(earliest, audibleEnd - END_GUARD_SEC - durationSec * outRate),
        mixInTrackTime = clampMixIn(inStart, inn, durationSec, inDeckDur),
        inStartDelaySec = style.inStartsAt * durationSec,
        durationSec = durationSec,
        rate = 1.0,
        bars = null,
        beatSec = null,
        bassSwapAt = style.bassSwapAt,
        facts = facts,
    )
}
