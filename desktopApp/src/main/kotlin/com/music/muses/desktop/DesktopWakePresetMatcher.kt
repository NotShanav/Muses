package com.music.muses.desktop

/*
 * WAKE W3: matching what was said after the wake word against the presets, and checking new presets.
 * Pure text; nothing is logged or stored.
 */

internal object WakePresetMatcher {

    /** Ignored anywhere in the spoken rest and in a trigger. */
    val FILLER: Set<String> = setOf("please", "now", "okay", "ok", "hey")

    fun triggerWords(text: String): List<String> = WakeWords.words(text).filter { w -> w !in FILLER }

    /**
     * The preset whose trigger is the WHOLE of [rest] (fillers ignored), compared word by word with the same
     * tolerance as the verifier, so "daddys home", "daddy's home" and "daddies home" all hit. Disabled presets never
     * match; the longest trigger wins. "daddy" alone and "play daddy's home" are not hits.
     */
    fun match(rest: String, presets: List<WakePreset>): WakePreset? {
        return try {
            val spoken: List<String> = triggerWords(rest)
            if (spoken.isEmpty()) return null
            var best: WakePreset? = null
            var bestWords = 0
            var bestChars = 0
            for (p in presets) {
                if (!p.enabled) continue
                val t: List<String> = triggerWords(p.trigger)
                if (!WakeWords.sameSequence(spoken, t)) continue
                val chars: Int = t.sumOf { w -> w.length }
                if (t.size > bestWords || (t.size == bestWords && chars > bestChars)) {
                    best = p
                    bestWords = t.size
                    bestChars = chars
                }
            }
            best
        } catch (e: Exception) {
            null
        }
    }
}

internal object WakePresetValidation {

    const val MIN_SINGLE_WORD_LETTERS: Int = 6

    /** null = fine, else a short message for the owner. */
    fun trigger(text: String, existing: List<WakePreset>, editingId: String?): String? {
        val words: List<String> = WakePresetMatcher.triggerWords(text)
        if (words.isEmpty()) return "Type the phrase you will say."
        if (words.size < 2 && words[0].length < MIN_SINGLE_WORD_LETTERS) {
            return "Use two or more words, or one longer word."
        }
        for (p in existing) {
            if (editingId != null && p.id == editingId) continue
            if (WakeWords.sameSequence(words, WakePresetMatcher.triggerWords(p.trigger))) {
                return "Another preset already uses this phrase."
            }
        }
        if (DesktopVoiceCommandParser.parse(text, emptyList()) != VoiceCommand.Unknown) {
            return "This sounds like a normal voice command. Pick a different phrase."
        }
        return null
    }

    /** null = fine. The command must be one the normal parser understands. */
    fun command(text: String, playlistNames: List<String>): String? {
        if (text.isBlank()) return "Type the command to run."
        if (DesktopVoiceCommandParser.parse(text, playlistNames) == VoiceCommand.Unknown) {
            return "Muses does not understand this command."
        }
        return null
    }
}
