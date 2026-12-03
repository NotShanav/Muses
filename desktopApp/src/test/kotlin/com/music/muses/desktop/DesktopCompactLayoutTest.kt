package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The small-window rules: Wide is untouched, Medium and Compact trim, mini mode starts under 500 dp. */
class DesktopCompactLayoutTest {

    private val allIds: List<String> =
        listOf("artwork", "metadata", "previous", "play", "next", "shuffle", "repeat", "buds", "more")

    @Test
    fun wideKeepsEveryPillElementAndTheOldSizes() {
        val wide: DesktopSizeClass = DesktopSizeClass.WIDE
        assertTrue(allIds.all { DesktopCompactMath.pillShows(it, wide) })
        assertTrue(DesktopCompactMath.pillShowsProgress(wide))
        assertEquals(158f, DesktopCompactMath.shelfCardWidth(158f, wide))
        assertTrue(DesktopCompactMath.showAlbumColumn(wide))
        assertTrue(DesktopCompactMath.showDuration(wide))
        assertFalse(DesktopCompactMath.hideSecondary(wide))
    }

    @Test
    fun mediumHidesOnlySecondaryControls() {
        val medium: DesktopSizeClass = DesktopSizeClass.MEDIUM
        val hidden: List<String> = allIds.filterNot { DesktopCompactMath.pillShows(it, medium) }
        assertEquals(listOf("shuffle", "repeat", "buds"), hidden)
        assertTrue(DesktopCompactMath.pillShowsProgress(medium))
        assertFalse(DesktopCompactMath.showAlbumColumn(medium))
    }

    @Test
    fun compactKeepsArtTitlePlayAndNextOnly() {
        val compact: DesktopSizeClass = DesktopSizeClass.COMPACT
        val shown: List<String> = allIds.filter { DesktopCompactMath.pillShows(it, compact) }
        assertEquals(listOf("artwork", "metadata", "play", "next"), shown)
        assertFalse(DesktopCompactMath.pillShowsProgress(compact))
        assertFalse(DesktopCompactMath.showDuration(compact))
    }

    @Test
    fun cardsShrinkWithTheWindowAndNeverBelowTheFloorOrAboveTheBase() {
        val medium: Float = DesktopCompactMath.shelfCardWidth(158f, DesktopSizeClass.MEDIUM)
        val compact: Float = DesktopCompactMath.shelfCardWidth(158f, DesktopSizeClass.COMPACT)
        assertTrue(compact < medium && medium < 158f)
        assertEquals(96f, DesktopCompactMath.shelfCardWidth(100f, DesktopSizeClass.COMPACT))
        assertTrue(DesktopCompactMath.shelfCardWidth(50f, DesktopSizeClass.COMPACT) <= 50f)
    }

    @Test
    fun miniModeStartsUnder500AndIgnoresNonsenseWidths() {
        assertTrue(DesktopCompactMath.isMiniMode(420f))
        assertTrue(DesktopCompactMath.isMiniMode(499.9f))
        assertFalse(DesktopCompactMath.isMiniMode(500f))
        assertFalse(DesktopCompactMath.isMiniMode(0f))
        assertFalse(DesktopCompactMath.isMiniMode(Float.NaN))
    }
}
