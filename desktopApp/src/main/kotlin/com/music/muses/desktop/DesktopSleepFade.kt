package com.music.muses.desktop

import kotlin.math.roundToInt

/**
 * The pure rules of the sleep timer's fade-out and its custom duration.
 *
 * Ported from the phone's `SleepTimer` (BitChord adaptation): the same 30 second linear fade,
 * the same 5 minute steps up to twelve hours. Nothing here touches the player, the clock or the
 * UI, so all of it can be checked without any of them. [DesktopSleepDriver] is what applies it.
 */
internal object DesktopSleepFade {

    /** The volume ramps down over this long before the timer ends. */
    const val FADE_OUT_DURATION_MS: Long = 30_000L

    /** The custom slider moves in steps this size, from one step up to [MAX_MINUTES]. */
    const val STEP_MINUTES: Int = 5

    /** Longest custom duration: twelve hours. */
    const val MAX_MINUTES: Int = 720

    /** How often the driver looks while a fade is due or running. */
    const val TICK_MS: Long = 100L

    /** How often it looks while the fade is still far off. */
    const val IDLE_TICK_MS: Long = 1_000L

    /**
     * Volume multiplier (0..1) for [remainingMs] before the deadline: 1 outside the last
     * [fadeDurationMs], then a straight line down to 0 at the deadline.
     */
    fun calculateFadeVolume(
        remainingMs: Long,
        fadeDurationMs: Long = FADE_OUT_DURATION_MS,
        fadeOutEnabled: Boolean = true,
    ): Float {
        if (!fadeOutEnabled || remainingMs >= fadeDurationMs) return 1f
        if (remainingMs <= 0L || fadeDurationMs <= 0L) return 0f
        return (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** The custom duration a slider at [fraction] (0..1) of its travel stands for. */
    fun minutesAt(fraction: Float): Int {
        // A drag can hand over NaN in odd layouts; treat it as the start of the slider.
        val safe: Float = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
        val raw: Float = STEP_MINUTES + safe * (MAX_MINUTES - STEP_MINUTES)
        val steps: Int = (raw / STEP_MINUTES).roundToInt()
        return (steps * STEP_MINUTES).coerceIn(STEP_MINUTES, MAX_MINUTES)
    }

    /** Where [minutes] sits along the custom slider, the inverse of [minutesAt]. */
    fun fractionOf(minutes: Int): Float {
        val raw: Float = (minutes - STEP_MINUTES).toFloat() / (MAX_MINUTES - STEP_MINUTES).toFloat()
        return raw.coerceIn(0f, 1f)
    }

    /** Whether [minutes] is a duration the custom start accepts. */
    fun isValidCustom(minutes: Int): Boolean = minutes in STEP_MINUTES..MAX_MINUTES

    /** "45 min", "1 h", "1 h 30 min". */
    fun formatMinutes(minutes: Int): String {
        val total: Int = minutes.coerceAtLeast(0)
        val hours: Int = total / 60
        val rest: Int = total % 60
        return when {
            hours == 0 -> "$rest min"
            rest == 0 -> "$hours h"
            else -> "$hours h $rest min"
        }
    }

    /** What one tick of the driver should do. */
    data class Step(
        /** Multiplier for the user's own volume; 1 means leave it alone. */
        val fade: Float,
        /** The deadline has passed: pause, then give the volume back. */
        val expired: Boolean,
    )

    /** The decision for a timed timer with [remainingMs] left; null remaining means no timed timer. */
    fun step(remainingMs: Long?): Step {
        if (remainingMs == null) return Step(fade = 1f, expired = false)
        if (remainingMs <= 0L) return Step(fade = 0f, expired = true)
        return Step(fade = calculateFadeVolume(remainingMs), expired = false)
    }

    /** How long to wait before the next look: fast near the end, slow while the fade is far off. */
    fun tickDelayMs(remainingMs: Long): Long {
        val untilFade: Long = remainingMs - FADE_OUT_DURATION_MS
        return when {
            untilFade <= IDLE_TICK_MS -> TICK_MS
            else -> IDLE_TICK_MS
        }
    }
}
