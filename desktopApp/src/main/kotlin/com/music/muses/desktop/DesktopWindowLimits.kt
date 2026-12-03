package com.music.muses.desktop

/**
 * P10: the one place that holds how small the main window may get. [DesktopDisplayGeometry.minimumSize]
 * (used by the window, the display watcher and the edge panel) reads these numbers; nothing else
 * keeps a copy.
 *
 * 420 x 320 dp is small enough for every normal snap: a half-width snap on a 1920 px laptop at 150%
 * is 640 dp wide. Below about 900 dp wide the layout is squeezed until the compact layout lands
 * (P11 and P12).
 */
internal object DesktopWindowLimits {

    /** The smallest window, in dp, wherever the screen is wide enough to hold it. */
    const val MIN_WIDTH_DP = 420.0
    const val MIN_HEIGHT_DP = 320.0

    /** What the window may shrink to when the work area itself is narrower than [MIN_WIDTH_DP] (portrait, tiny screens). */
    const val NARROW_MIN_WIDTH_DP = 360.0
    const val NARROW_MIN_HEIGHT_DP = 480.0

    /** The scale to use for [scale]: 1.0 when it is not a usable number. */
    fun safeScale(scale: Double): Double = if (scale.isFinite() && scale > 0.0) scale else 1.0

    /** [MIN_WIDTH_DP] x [MIN_HEIGHT_DP] in device pixels at [scale], not yet limited to any screen. */
    fun floorSize(scale: Double): DisplaySize {
        val s = safeScale(scale)
        return DisplaySize(
            Math.round(MIN_WIDTH_DP * s).toInt().coerceAtLeast(1),
            Math.round(MIN_HEIGHT_DP * s).toInt().coerceAtLeast(1),
        )
    }

    /**
     * Whether a window of one cell of a [columns] x [rows] grid on [work] (half = 2 x 1, third = 3 x 1,
     * quarter = 2 x 2) is at least as big as the window minimum for that screen.
     */
    fun fitsSnap(work: DisplayRect, scale: Double, columns: Int, rows: Int): Boolean {
        if (columns < 1 || rows < 1) return false
        val minimum = DesktopDisplayGeometry.minimumSize(work, scale)
        return work.width / columns >= minimum.width && work.height / rows >= minimum.height
    }
}
