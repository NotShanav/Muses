package com.music.muses.desktop

/*
 * WAKE W4: the pure helpers of the wake flow (the flow itself is `DesktopVoiceController.onWake`).
 * Audio stays in memory; nothing here logs, stores or remembers any text.
 */

/** What to do with a transcript that followed a wake fire. */
internal sealed interface WakeDecision {
    /** Parakeet did not hear the owner's wake word. Go idle silently. */
    object Rejected : WakeDecision

    /** The wake word was heard but nothing came after it. Listen once more. */
    object NeedMore : WakeDecision

    data class Preset(val preset: WakePreset) : WakeDecision

    /** [rest] goes to the normal command parser. */
    data class Normal(val rest: String) : WakeDecision
}

internal object WakeSession {

    /** A clip shorter than this cannot hold a command. */
    const val MIN_CLIP_MILLIS: Long = 300L
    /** Silence kept around the voiced part of the pre-roll. */
    const val PRE_ROLL_PAD_MILLIS: Int = 120
    /** Silence added around a take before it goes to the recognizer for alias learning. */
    const val TAKE_PAD_MILLIS: Int = 300

    /**
     * Pre-roll (cut to its voiced part, so the clip starts at the wake word) followed by the tail, with a gentle gain.
     * Null when the result is under 300 ms. A pre-roll with no voiced part is dropped.
     */
    fun joinClips(preRoll: ShortArray, tail: ShortArray): ShortArray? {
        val head: ShortArray = if (preRoll.isEmpty()) preRoll else VoiceAudio.trimSilence(preRoll, padMillis = PRE_ROLL_PAD_MILLIS)
        val joined = ShortArray(head.size + tail.size)
        System.arraycopy(head, 0, joined, 0, head.size)
        System.arraycopy(tail, 0, joined, head.size, tail.size)
        if (VoiceAudio.millis(joined.size) < MIN_CLIP_MILLIS) return null
        if (VoiceAudio.peak(joined) < VoiceRecorderMath.SILENT_PEAK) return null
        return VoiceAudio.normalizeGain(joined)
    }

    /** One take with silence on both sides, so the recognizer hears a clean short word. */
    fun padForRecognizer(take: ShortArray): ShortArray {
        val pad: Int = VoiceAudio.SAMPLE_RATE * TAKE_PAD_MILLIS / 1000
        val out = ShortArray(take.size + 2 * pad)
        System.arraycopy(take, 0, out, pad, take.size)
        return out
    }

    /** First pass: the wake word must be there (see [WakeVerifier]). */
    fun decide(heard: String, aliases: List<String>, presets: List<WakePreset>, fallbackLabel: String = ""): WakeDecision {
        return when (val verdict = WakeVerifier.verify(heard, aliases, fallbackLabel)) {
            WakeVerdict.Rejected -> WakeDecision.Rejected
            is WakeVerdict.Accepted -> decideRest(verdict.rest, presets)
        }
    }

    /** Second pass, or after the wake check: a preset, a normal command, or nothing said yet ([WakeDecision.NeedMore]). */
    fun decideRest(rest: String, presets: List<WakePreset>): WakeDecision {
        if (rest.isBlank()) return WakeDecision.NeedMore
        val preset: WakePreset? = WakePresetMatcher.match(rest, presets)
        return if (preset != null) WakeDecision.Preset(preset) else WakeDecision.Normal(rest)
    }
}
