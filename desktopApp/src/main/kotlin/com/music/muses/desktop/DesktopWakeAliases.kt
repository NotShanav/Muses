package com.music.muses.desktop

import kotlin.math.abs
import kotlin.math.min

/*
 * WAKE W3: how Parakeet hears the owner's wake word. Pure text logic: no I/O, no logging, nothing remembered.
 * Shared word comparison lives here ([WakeWords]) and is used by the verifier and the preset matcher.
 */

/** Word level helpers shared by the verifier and the preset matcher. */
internal object WakeWords {

    /** Spoken fillers that are ignored in front of a wake word and inside preset phrases. */
    val OPENING_FILLERS: Set<String> = setOf("um", "uh", "umm", "uhh", "hmm", "okay", "ok", "so")

    /** Normalised words: lower case, no accents, no punctuation, apostrophes removed ("daddy's" is "daddys"). */
    fun words(text: String): List<String> = VoiceText.words(text)

    /** "daddies" and "daddys" both become "daddy"; "muses" becomes "muse". Used only for comparing. */
    fun stem(word: String): String {
        if (word.length > 4 && word.endsWith("ies")) return word.dropLast(3) + "y"
        if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss")) return word.dropLast(1)
        return word
    }

    /** Levenshtein distance, small inputs only. */
    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { j -> j }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost: Int = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val swap: IntArray = prev
            prev = cur
            cur = swap
        }
        return prev[b.length]
    }

    /**
     * Two words count as the same when they are equal, share a stem, are both longer than 4 letters and one edit
     * apart, or have the same (non-trivial) phonetic key.
     */
    fun same(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (stem(a) == stem(b)) return true
        if (a.length > 4 && b.length > 4 && abs(a.length - b.length) <= 1 && editDistance(a, b) <= 1) return true
        val ka: String = VoicePhonetic.key(a)
        return ka.length >= 2 && ka == VoicePhonetic.key(b)
    }

    /** True when both lists have the same size and every word pair is [same]. */
    fun sameSequence(a: List<String>, b: List<String>): Boolean {
        if (a.isEmpty() || a.size != b.size) return false
        for (i in a.indices) if (!same(a[i], b[i])) return false
        return true
    }
}

internal object WakeAliasLearner {

    const val MAX_ALIASES: Int = 4
    const val MAX_WORDS: Int = 4

    /**
     * Keeps the first 1 to 4 words of each transcript, using the word count that occurs most often (a tie goes to the
     * longer one). Transcripts with fewer words than that are ignored. Result: up to 4 distinct normalised aliases,
     * most frequent first (equal counts keep the order they were first heard).
     */
    fun learn(transcripts: List<String>): List<String> {
        return try {
            val heard = ArrayList<List<String>>()
            for (t in transcripts) {
                val w: List<String> = WakeWords.words(t)
                if (w.isNotEmpty()) heard.add(w)
            }
            if (heard.isEmpty()) return emptyList()
            val lengthCounts = LinkedHashMap<Int, Int>()
            for (w in heard) {
                val n: Int = min(w.size, MAX_WORDS)
                lengthCounts[n] = (lengthCounts[n] ?: 0) + 1
            }
            var bestLength = 0
            var bestCount = 0
            for ((n, c) in lengthCounts) {
                if (c > bestCount || (c == bestCount && n > bestLength)) {
                    bestLength = n
                    bestCount = c
                }
            }
            val counts = LinkedHashMap<String, Int>()
            for (w in heard) {
                if (w.size < bestLength) continue
                val alias: String = w.take(bestLength).joinToString(" ")
                counts[alias] = (counts[alias] ?: 0) + 1
            }
            counts.entries.sortedByDescending { e -> e.value }.map { e -> e.key }.take(MAX_ALIASES)
        } catch (e: Exception) {
            emptyList()
        }
    }
}
