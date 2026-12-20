package com.music.muses.desktop

/** WAKE W1: one enrolled take as mean-normalised MFCC frames (see [WakeFeatures.mfcc]). Features only, never audio. */
internal class WakeTemplate(val frames: Array<FloatArray>)

/**
 * WAKE W1: the owner's wake word. [baseThreshold] is the cost at or below which a window counts as a match at
 * sensitivity 0.5. [aliases] is how Parakeet hears the wake word (learned by W3), normalised words.
 */
internal class WakeModel(
    val templates: List<WakeTemplate>,
    val baseThreshold: Float,
    val aliases: List<String> = emptyList(),
)

/** WAKE W1: result of [WakeDtw.subsequence]. [endIndex] is the last window frame used, -1 when there is no match. */
internal data class WakeMatch(val cost: Float, val endIndex: Int)
