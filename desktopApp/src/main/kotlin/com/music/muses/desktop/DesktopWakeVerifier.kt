package com.music.muses.desktop

/*
 * WAKE W3: after the detector fires, Parakeet transcribes the whole clip. This decides whether the transcript
 * starts with the owner's wake word (any learned alias). Pure text, never throws, nothing logged.
 */

internal sealed interface WakeVerdict {
    /** [rest] is what was said after the wake word; it may be empty. */
    data class Accepted(val rest: String) : WakeVerdict
    object Rejected : WakeVerdict
}

internal object WakeVerifier {

    /** No aliases means nothing to check against: everything is accepted unchanged. */
    fun verify(heard: String, aliases: List<String>): WakeVerdict {
        return try {
            val cleanAliases = ArrayList<List<String>>()
            for (a in aliases) {
                val w: List<String> = WakeWords.words(a)
                if (w.isNotEmpty()) cleanAliases.add(w)
            }
            if (cleanAliases.isEmpty()) return WakeVerdict.Accepted(heard)
            // Same words twice: one without apostrophes to compare, one with them to hand back as the rest.
            val keep: List<String> = VoiceText.words(heard, keepApostrophes = true)
            val plain: List<String> = WakeWords.words(heard)
            if (plain.isEmpty() || keep.size != plain.size) return WakeVerdict.Rejected
            val skips = ArrayList<Int>()
            skips.add(0)
            if (plain[0] in WakeWords.OPENING_FILLERS && plain.size > 1) skips.add(1)
            for (alias in cleanAliases) {
                for (skip in skips) {
                    val used: Int = matchedWords(plain, skip, alias)
                    if (used >= 0) {
                        return WakeVerdict.Accepted(keep.drop(skip + used).joinToString(" "))
                    }
                }
            }
            WakeVerdict.Rejected
        } catch (e: Exception) {
            WakeVerdict.Rejected
        }
    }

    /**
     * How many words of [heard] from [skip] on are the [alias], trying the alias length first, then one fewer and one
     * more (a split or joined word: "hey muses" heard as "heymuses" or "hey mu ses"). -1 when none fits.
     */
    private fun matchedWords(heard: List<String>, skip: Int, alias: List<String>): Int {
        val k: Int = alias.size
        val order = intArrayOf(k, k - 1, k + 1)
        for (len in order) {
            if (len < 1 || skip + len > heard.size) continue
            val slice: List<String> = heard.subList(skip, skip + len)
            val ok: Boolean = if (len == k) {
                WakeWords.sameSequence(slice, alias)
            } else {
                WakeWords.same(slice.joinToString(""), alias.joinToString(""))
            }
            if (ok) return len
        }
        return -1
    }
}
