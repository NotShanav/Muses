package com.music.muses.ui.player

/**
 * The scroll offset that puts a lyric line where the [LyricsAnchor] says.
 *
 * It is the `scrollOffset` that `LazyListState.scrollToItem` takes: zero leaves the line at the top,
 * and a negative one leaves that much room above it. Pure, so it can be checked without a list.
 */
object LyricsAnchorMath {

    /**
     * [LyricsAnchor.TOP] is always 0, which is exactly what the panel did before the setting existed.
     *
     * [LyricsAnchor.CENTER] is `-(viewport / 2 - item / 2)`, held inside what the content allows so
     * the first and last lines do not float in empty space: with only [spaceAbovePx] of lines above the
     * line, it may sit no further down than that, and with only [spaceBelowPx] below it, no further up
     * than leaves that room. A list too short to satisfy both is top-aligned.
     *
     * The two spaces default to "plenty", which is the unclamped formula.
     */
    fun targetOffset(
        anchor: LyricsAnchor,
        viewportHeightPx: Int,
        itemHeightPx: Int,
        spaceAbovePx: Int = Int.MAX_VALUE,
        spaceBelowPx: Int = Int.MAX_VALUE,
    ): Int {
        if (anchor == LyricsAnchor.TOP) return 0
        val viewport: Int = viewportHeightPx.coerceAtLeast(0)
        val item: Int = itemHeightPx.coerceIn(0, viewport)
        val centered: Int = viewport / 2 - item / 2
        // Lowest the line may sit: the last line's bottom edge reaches the viewport's bottom.
        val lowest: Long = viewport.toLong() - item - spaceBelowPx.coerceAtLeast(0)
        val low: Int = lowest.coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        // Highest it may sit: the first line's top edge is the top of the content.
        val high: Int = spaceAbovePx.coerceAtLeast(0)
        val position: Int = if (low > high) high else centered.coerceIn(low, high)
        return -position
    }

    /**
     * [targetOffset] for the line at [lineIndex] when only the height of the line itself is known (and
     * not always: an off-screen row has none yet, so an eighth of the viewport stands in). Lines above
     * are counted at that same height. Only the first few lines are ever limited by this, and the list
     * clamps its own start, so an estimate is enough. Below the last line the panel keeps its own
     * generous padding, so nothing limits it there.
     */
    fun forLine(
        anchor: LyricsAnchor,
        viewportHeightPx: Int,
        itemHeightPx: Int,
        lineIndex: Int,
    ): Int {
        if (anchor == LyricsAnchor.TOP) return 0
        val height: Int = if (itemHeightPx > 0) itemHeightPx else viewportHeightPx.coerceAtLeast(0) / 8
        val above: Long = lineIndex.coerceAtLeast(0).toLong() * height
        return targetOffset(
            anchor = anchor,
            viewportHeightPx = viewportHeightPx,
            itemHeightPx = height,
            spaceAbovePx = above.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
    }
}
