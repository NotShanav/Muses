/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.roundToInt

/** What the planner knows about the pair. */
data class PairFacts(
    val haveAnalysis: Boolean,
    val outGrid: Boolean,
    val beatLocked: Boolean,
    val keysClash: Boolean,
    val vocalClash: Boolean,
    val soft: Boolean,
    val strongEntry: Boolean,
    val runwaySec: Double,
    val barsAvailable: Int,
    val outId: String,
    val inId: String,
)

data class Decision(
    val style: Style,
    val selected: StyleId,
    val strategy: String,
    val why: String,
    val substitute: String? = null,
)

/** Less than this left and there is only a gapless join. */
const val MIN_RUNWAY_SEC: Double = 1.5

private class Strategy(
    val name: String,
    val why: String,
    val applies: (PairFacts) -> Boolean,
    val candidates: (PairFacts) -> List<Pair<StyleId, Int>>,
)

private val STRATEGIES: List<Strategy> = listOf(
    Strategy("groove", "one tempo, keys and vocals clear", { it.beatLocked && !it.soft && !it.keysClash && !it.vocalClash }) {
        listOf(StyleId.BASS_SWAP to 2, StyleId.FILTER_SWEEP to 2, StyleId.EARLY_HANDOVER to if (it.strongEntry) 3 else 1)
    },
    Strategy("groove-clash", "one tempo, but the keys or the vocals clash: kept short", { it.beatLocked && !it.soft }) {
        listOf(StyleId.BEAT_ECHO_OUT to if (it.vocalClash) 2 else 1, StyleId.QUICK_SWAP to if (it.vocalClash) 1 else 2)
    },
    Strategy("phrase", "tempi too far apart to match: placed on the phrase", { it.outGrid && !it.soft }) {
        if (it.vocalClash || it.keysClash) {
            listOf(StyleId.ECHO_OUT to 2, StyleId.FILTER_HANDOVER to 1)
        } else {
            listOf(StyleId.FILTER_HANDOVER to 2, StyleId.ECHO_OUT to 1)
        }
    },
    Strategy("soft", "a loose pulse: no beat mix", { it.soft }) { listOf(StyleId.SOFT_LANDING to 1) },
)

/** djb2 over the UTF-8 bytes of "out:in", as an unsigned 32-bit number. */
fun pairHash(outId: String, inId: String): Long {
    var h: UInt = 5381u
    for (b in "$outId:$inId".encodeToByteArray()) h = (h shl 5) + h + (b.toInt() and 0xFF).toUInt()
    return h.toLong()
}

private fun pick(candidates: List<Pair<StyleId, Int>>, f: PairFacts): StyleId {
    val usable: List<Pair<StyleId, Int>> = candidates.filter { (id, weight) ->
        weight > 0 && (!styleOf(id).onGrid || styleOf(id).minBars <= f.barsAvailable)
    }
    if (usable.isEmpty()) return candidates.first().first
    val top: Int = usable.maxOf { it.second }
    val tied: List<Pair<StyleId, Int>> = usable.filter { it.second == top }
    return tied[(pairHash(f.outId, f.inId) % tied.size).toInt()].first
}

fun selectStrategy(f: PairFacts): Decision {
    if (f.runwaySec < MIN_RUNWAY_SEC) {
        val left: Double = (f.runwaySec * 10).roundToInt() / 10.0
        return Decision(styleOf(StyleId.SEAM), StyleId.SEAM, "refused", "$left s left: gapless")
    }
    if (!f.haveAnalysis) {
        return Decision(styleOf(StyleId.CROSSFADE), StyleId.CROSSFADE, "fallback", "not analysed in time")
    }
    for (s in STRATEGIES) {
        if (!s.applies(f)) continue
        val selected: StyleId = pick(s.candidates(f), f)
        var style: Style = styleOf(selected)
        var substitute: String? = null
        if (style.onGrid && style.minBars > f.barsAvailable) {
            val shorter: StyleId =
                if (style.beatMatched && f.barsAvailable >= styleOf(StyleId.QUICK_SWAP).minBars) {
                    StyleId.QUICK_SWAP
                } else {
                    StyleId.CROSSFADE
                }
            substitute = "short-runway ${selected.key} → ${shorter.key}"
            style = styleOf(shorter)
        }
        return Decision(style, selected, s.name, s.why, substitute)
    }
    return Decision(
        styleOf(StyleId.CROSSFADE),
        StyleId.CROSSFADE,
        "fallback",
        if (f.outGrid) "no strategy fits" else "this song has no beat grid at its end",
    )
}
