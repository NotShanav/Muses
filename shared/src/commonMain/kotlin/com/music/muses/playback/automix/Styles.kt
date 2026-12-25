/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

enum class StyleId(val key: String) {
    SEAM("seam"), CROSSFADE("crossfade"), SOFT_LANDING("soft-landing"), FILTER_HANDOVER("filter-handover"),
    ECHO_OUT("echo-out"), BASS_SWAP("bass-swap"), FILTER_SWEEP("filter-sweep"),
    EARLY_HANDOVER("early-handover"), QUICK_SWAP("quick-swap"), BEAT_ECHO_OUT("beat-echo-out"),
}

enum class Lane { GAIN, LOW, MID, HIGH, HP, LP, ECHO }

/** How a lane travels from the previous key to this one. */
enum class Ease { LINEAR, IN, OUT, COS, SIN }

data class Key(val at: Double, val value: Double, val ease: Ease = Ease.LINEAR)

data class Lanes(
    val gain: List<Key> = emptyList(),
    val low: List<Key> = emptyList(),
    val mid: List<Key> = emptyList(),
    val high: List<Key> = emptyList(),
    val hp: List<Key> = emptyList(),
    val lp: List<Key> = emptyList(),
    val echo: List<Key> = emptyList(),
) {
    operator fun get(lane: Lane): List<Key> = when (lane) {
        Lane.GAIN -> gain
        Lane.LOW -> low
        Lane.MID -> mid
        Lane.HIGH -> high
        Lane.HP -> hp
        Lane.LP -> lp
        Lane.ECHO -> echo
    }
}

data class Style(
    val id: StyleId,
    val name: String,
    /** The incoming song is stretched to the outgoing tempo. */
    val beatMatched: Boolean,
    /** Placed on the outgoing song's bars. */
    val onGrid: Boolean,
    val bars: Int?,
    val minBars: Int,
    val seconds: Double?,
    val inStartsAt: Double,
    val bassSwapAt: Double?,
    val out: Lanes,
    val into: Lanes,
)

private const val KILL: Double = -12.0
private const val SOFT_KILL: Double = -9.0
private const val OPEN_LOW: Double = 20.0
private const val OPEN_HIGH: Double = 20000.0

private fun k(at: Double, value: Double, ease: Ease = Ease.LINEAR): Key = Key(at, value, ease)

private val equalOut: List<Key> = listOf(k(0.0, 1.0), k(1.0, 0.0, Ease.COS))
private val equalIn: List<Key> = listOf(k(0.0, 0.0), k(1.0, 1.0, Ease.SIN))

private fun bassOut(at: Double, width: Double, depth: Double = KILL): List<Key> =
    listOf(k(0.0, 0.0), k(at - width / 2, 0.0), k(at + width / 2, depth))

private fun bassIn(at: Double, width: Double, depth: Double = KILL): List<Key> =
    listOf(k(0.0, depth), k(at - width / 2, depth), k(at + width / 2, 0.0))

val STYLES: Map<StyleId, Style> = listOf(
    Style(
        StyleId.SEAM, "gapless", false, false, null, 0, 0.08, 0.0, null,
        out = Lanes(gain = listOf(k(0.0, 1.0), k(1.0, 0.0))),
        into = Lanes(gain = listOf(k(0.0, 0.0), k(1.0, 1.0))),
    ),
    Style(
        StyleId.CROSSFADE, "crossfade", false, false, null, 0, 8.0, 0.0, null,
        out = Lanes(gain = equalOut),
        into = Lanes(gain = equalIn),
    ),
    Style(
        StyleId.SOFT_LANDING, "soft landing", false, false, null, 0, 10.0, 0.0, null,
        out = Lanes(gain = listOf(k(0.0, 1.0), k(0.6, 0.75), k(1.0, 0.0, Ease.COS))),
        into = Lanes(
            gain = listOf(k(0.0, 0.0), k(1.0, 1.0, Ease.IN)),
            low = listOf(k(0.0, -6.0), k(0.7, -6.0), k(1.0, 0.0)),
        ),
    ),
    Style(
        StyleId.FILTER_HANDOVER, "filter handover", false, true, 8, 2, null, 0.0, 0.5,
        out = Lanes(gain = equalOut, hp = listOf(k(0.0, OPEN_LOW), k(1.0, 1800.0)), low = bassOut(0.5, 0.125)),
        into = Lanes(gain = equalIn, lp = listOf(k(0.0, 350.0), k(1.0, OPEN_HIGH)), low = bassIn(0.5, 0.125)),
    ),
    Style(
        StyleId.ECHO_OUT, "echo out", false, true, 4, 2, null, 0.4, null,
        out = Lanes(
            echo = listOf(k(0.0, 0.0), k(0.25, 0.0), k(0.45, 0.8), k(0.65, 0.0)),
            gain = listOf(k(0.0, 1.0), k(0.25, 1.0), k(0.45, 0.7), k(0.65, 0.0, Ease.COS)),
            hp = listOf(k(0.0, OPEN_LOW), k(0.25, OPEN_LOW), k(0.45, 400.0, Ease.IN)),
        ),
        into = Lanes(
            gain = listOf(k(0.0, 0.0), k(0.4, 0.0), k(0.7, 1.0, Ease.SIN)),
            low = listOf(k(0.0, KILL), k(0.6, KILL), k(0.8, 0.0)),
        ),
    ),
    Style(
        StyleId.BASS_SWAP, "bass swap", true, true, 16, 8, null, 0.0, 0.5,
        out = Lanes(gain = equalOut, low = bassOut(0.5, 0.0625), high = listOf(k(0.0, 0.0), k(1.0, -8.0))),
        into = Lanes(gain = equalIn, low = bassIn(0.5, 0.0625), high = listOf(k(0.0, -8.0), k(1.0, 0.0))),
    ),
    Style(
        StyleId.FILTER_SWEEP, "filter sweep", true, true, 8, 8, null, 0.0, 0.5,
        out = Lanes(
            gain = listOf(k(0.0, 1.0), k(0.5, 0.9), k(1.0, 0.0, Ease.COS)),
            hp = listOf(k(0.0, OPEN_LOW), k(0.5, OPEN_LOW), k(1.0, 1800.0, Ease.IN)),
            low = bassOut(0.5, 0.125),
        ),
        into = Lanes(
            gain = listOf(k(0.0, 0.0), k(0.5, 0.85, Ease.SIN), k(1.0, 1.0)),
            lp = listOf(k(0.0, 400.0), k(0.6, OPEN_HIGH, Ease.OUT)),
            low = bassIn(0.5, 0.125),
        ),
    ),
    Style(
        StyleId.EARLY_HANDOVER, "early handover", true, true, 8, 8, null, 0.0, 0.3,
        out = Lanes(
            gain = listOf(k(0.0, 1.0), k(0.3, 0.8), k(1.0, 0.0, Ease.COS)),
            low = bassOut(0.3, 0.125),
            high = listOf(k(0.0, 0.0), k(1.0, -10.0)),
        ),
        into = Lanes(gain = listOf(k(0.0, 0.0), k(0.3, 1.0, Ease.SIN)), low = bassIn(0.3, 0.125)),
    ),
    Style(
        StyleId.QUICK_SWAP, "quick swap", true, true, 4, 1, null, 0.0, 0.5,
        out = Lanes(gain = equalOut, low = bassOut(0.5, 0.2, SOFT_KILL), mid = listOf(k(0.0, 0.0), k(1.0, -6.0))),
        into = Lanes(gain = equalIn, low = bassIn(0.5, 0.2, SOFT_KILL)),
    ),
    Style(
        StyleId.BEAT_ECHO_OUT, "echo out on the beat", true, true, 4, 2, null, 0.0, 0.5,
        out = Lanes(
            echo = listOf(k(0.0, 0.0), k(0.3, 0.0), k(0.5, 0.75), k(0.6, 0.0)),
            gain = listOf(k(0.0, 1.0), k(0.5, 1.0), k(0.6, 0.0, Ease.IN)),
            hp = listOf(k(0.0, OPEN_LOW), k(0.3, OPEN_LOW), k(0.55, 500.0, Ease.IN)),
        ),
        into = Lanes(
            gain = listOf(k(0.0, 0.0), k(0.4, 0.3), k(0.6, 1.0, Ease.SIN)),
            low = listOf(k(0.0, KILL), k(0.45, KILL), k(0.55, 0.0)),
        ),
    ),
).associateBy { it.id }

fun styleOf(id: StyleId): Style = STYLES.getValue(id)

/** A lane's resting value when a style does not name it. */
fun laneDefault(lane: Lane): Double = when (lane) {
    Lane.GAIN -> 1.0
    Lane.HP -> OPEN_LOW
    Lane.LP -> OPEN_HIGH
    else -> 0.0
}

private fun shape(ease: Ease, u: Double): Double = when (ease) {
    Ease.IN -> u * u
    Ease.OUT -> 1 - (1 - u) * (1 - u)
    Ease.SIN -> sin(u * PI / 2)
    Ease.COS -> 1 - cos(u * PI / 2)
    Ease.LINEAR -> u
}

private fun interpolate(keys: List<Key>, progress: Double, octaves: Boolean): Double {
    if (progress <= keys.first().at) return keys.first().value
    for (i in 1 until keys.size) {
        val a: Key = keys[i - 1]
        val b: Key = keys[i]
        if (progress > b.at) continue
        val span: Double = b.at - a.at
        val u: Double = if (span > 0) shape(b.ease, (progress - a.at) / span) else 1.0
        return if (octaves) exp(ln(a.value) + (ln(b.value) - ln(a.value)) * u) else a.value + (b.value - a.value) * u
    }
    return keys.last().value
}

/**
 * A lane's value at blend progress 0..1. Filter lanes (every key 20 Hz or more) travel in octaves.
 * An empty lane answers 0; use the [Lane] overload for resting values.
 */
fun laneValue(keys: List<Key>, progress: Double): Double =
    if (keys.isEmpty()) 0.0 else interpolate(keys, progress, keys.all { it.value >= OPEN_LOW })

fun laneValue(lane: Lane, keys: List<Key>, progress: Double): Double =
    if (keys.isEmpty()) laneDefault(lane) else interpolate(keys, progress, lane == Lane.HP || lane == Lane.LP)

/** True when the style moves a filter. */
fun usesFilters(style: Style): Boolean =
    listOf(style.out.hp, style.out.lp, style.into.hp, style.into.lp).any { it.isNotEmpty() }
