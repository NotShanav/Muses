package com.music.muses.desktop

import kotlin.math.max

/**
 * WAKE W1: speech-like gate with an adaptive noise floor. One [update] per 10 ms frame (the RMS of its 25 ms).
 * True while the frame is about [RATIO] times the floor and above a small absolute minimum, and for a short
 * hangover after that so the end of a word is not cut off. Not thread-safe.
 */
internal class WakeGate {
    private var floor: Double = -1.0
    private var hangLeft: Int = 0

    /** True while speech-like. */
    fun update(frameRms: Double): Boolean {
        val rms: Double = if (frameRms.isNaN() || frameRms < 0.0) 0.0 else frameRms
        if (floor < 0.0) floor = max(rms, MIN_FLOOR)
        val speechLike: Boolean = rms >= MIN_RMS && rms >= floor * RATIO
        if (speechLike) {
            hangLeft = HANGOVER_FRAMES
        } else if (hangLeft > 0) {
            hangLeft -= 1
        }
        val open: Boolean = speechLike || hangLeft > 0
        // Noise floor: falls fast, rises slowly (slower still while the gate is open).
        floor = if (rms < floor) {
            floor + (rms - floor) * FALL_RATE
        } else {
            floor + (rms - floor) * (if (open) RISE_RATE_OPEN else RISE_RATE_CLOSED)
        }
        if (floor < MIN_FLOOR) floor = MIN_FLOOR
        return open
    }

    /** Forgets the noise floor and any hangover. */
    fun reset() {
        floor = -1.0
        hangLeft = 0
    }

    companion object {
        const val RATIO: Double = 3.0
        const val MIN_RMS: Double = 80.0
        const val HANGOVER_FRAMES: Int = 20
        private const val MIN_FLOOR: Double = 1.0
        private const val FALL_RATE: Double = 0.1
        private const val RISE_RATE_CLOSED: Double = 0.002
        private const val RISE_RATE_OPEN: Double = 0.0002
    }
}
