/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.min

private val MAJOR: Map<String, Int> = mapOf(
    "C" to 8, "G" to 9, "D" to 10, "A" to 11, "E" to 12, "B" to 1, "F#" to 2, "Gb" to 2, "C#" to 3,
    "Db" to 3, "G#" to 4, "Ab" to 4, "D#" to 5, "Eb" to 5, "A#" to 6, "Bb" to 6, "F" to 7,
)

private val MINOR: Map<String, Int> = mapOf(
    "A" to 8, "E" to 9, "B" to 10, "F#" to 11, "Gb" to 11, "C#" to 12, "Db" to 12, "G#" to 1, "Ab" to 1,
    "D#" to 2, "Eb" to 2, "A#" to 3, "Bb" to 3, "F" to 4, "C" to 5, "G" to 6, "D" to 7,
)

fun toCamelot(key: String, scale: String): CamelotKey? {
    val major: Boolean = when (scale.lowercase()) {
        "major" -> true
        "minor" -> false
        else -> return null
    }
    val num: Int = (if (major) MAJOR else MINOR)[key] ?: return null
    return CamelotKey(num, if (major) 'B' else 'A')
}

/** "A minor" as a Camelot key, or null when it is not one. */
fun camelotOf(name: String): CamelotKey? {
    val parts: List<String> = name.trim().split(' ').filter { it.isNotEmpty() }
    return if (parts.size == 2) toCamelot(parts[0], parts[1]) else null
}

fun formatCamelot(c: CamelotKey?): String = if (c == null) "—" else "${c.num}${c.letter}"

/** Same key 3; one step or relative major/minor 2.5; two steps 1; otherwise 0. */
fun camelotScore(from: CamelotKey, to: CamelotKey): Double {
    val distance: Int = min((from.num - to.num + 12) % 12, (to.num - from.num + 12) % 12)
    if (from.letter != to.letter) return if (distance == 0) 2.5 else 0.0
    return when (distance) {
        0 -> 3.0
        1 -> 2.5
        2 -> 1.0
        else -> 0.0
    }
}
