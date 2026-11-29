package com.music.bitchord.desktop

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect

/**
 * LIQUID L2: the springs of the liquid glass, built on [MusesMotion.resolve] so "Reduce animation"
 * turns every one of them into the 120 ms tween with no overshoot.
 */
internal object DesktopLiquidMotion {
    /** Press swell, finger down: bouncy. */
    const val SWELL_DOWN_DAMPING = 0.48f
    const val SWELL_DOWN_STIFFNESS = 420f

    /** Press swell, finger up: a softer bounce back. */
    const val SWELL_UP_DAMPING = 0.62f
    const val SWELL_UP_STIFFNESS = 300f

    /** A selection pill chasing its target: slower and looser, so it stretches. */
    const val FOLLOW_DAMPING = 0.64f
    const val FOLLOW_STIFFNESS = 240f

    /** Growth at swell 1 (measured from the real iOS bar): left and right, top and bottom, in dp. */
    const val GROW_X_DP = 7f
    const val GROW_Y_DP = 3f

    /** The animated swell may overshoot, but the geometry never shrinks or grows beyond these. */
    const val SWELL_MIN = -0.35f
    const val SWELL_MAX = 1.6f

    /** Spring of the swell value (0 at rest, 1 pressed). */
    fun swellSpec(pressed: Boolean, reduceMotion: Boolean = MusesMotion.reduceNow()): FiniteAnimationSpec<Float> =
        MusesMotion.resolve(
            if (pressed) {
                spring<Float>(dampingRatio = SWELL_DOWN_DAMPING, stiffness = SWELL_DOWN_STIFFNESS)
            } else {
                spring<Float>(dampingRatio = SWELL_UP_DAMPING, stiffness = SWELL_UP_STIFFNESS)
            },
            reduceMotion,
        )

    /** Spring of a rectangle chasing its layout rectangle. */
    fun followSpec(reduceMotion: Boolean = MusesMotion.reduceNow()): FiniteAnimationSpec<Rect> =
        MusesMotion.resolve(
            spring<Rect>(
                dampingRatio = FOLLOW_DAMPING,
                stiffness = FOLLOW_STIFFNESS,
                visibilityThreshold = Rect(0.5f, 0.5f, 0.5f, 0.5f),
            ),
            reduceMotion,
        )

    /**
     * The shape to register for a piece whose (possibly chasing) rectangle is given in root px: grown by
     * [GROW_X_DP] left and right and [GROW_Y_DP] top and bottom times [swell] (clamped to
     * [SWELL_MIN]..[SWELL_MAX]; a swell that is not a number counts as 0).
     */
    fun registered(
        id: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radiusPx: Float,
        mergePx: Float,
        swell: Float,
        density: Float,
    ): LiquidShapeSpec {
        val s = if (swell.isNaN() || swell.isInfinite()) 0f else swell.coerceIn(SWELL_MIN, SWELL_MAX)
        val d = DesktopLiquidMath.safeDensity(density)
        val gx = GROW_X_DP * d * s
        val gy = GROW_Y_DP * d * s
        return LiquidShapeSpec(id, left - gx, top - gy, right + gx, bottom + gy, radiusPx, mergePx)
    }
}
