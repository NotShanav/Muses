package com.music.muses.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAnchorMathTest {
    @Test
    fun `top is always zero so today's behaviour is unchanged`() {
        assertEquals(0, LyricsAnchorMath.targetOffset(LyricsAnchor.TOP, 900, 80))
        assertEquals(0, LyricsAnchorMath.targetOffset(LyricsAnchor.TOP, 0, 0))
        assertEquals(0, LyricsAnchorMath.forLine(LyricsAnchor.TOP, 900, 80, 12))
    }

    @Test
    fun `center is minus half the viewport less half the line`() {
        assertEquals(-(900 / 2 - 80 / 2), LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80))
        assertEquals(-450, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 0))
    }

    @Test
    fun `the first line does not float below the top of the content`() {
        assertEquals(0, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80, spaceAbovePx = 0))
        assertEquals(-120, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80, spaceAbovePx = 120))
    }

    @Test
    fun `the last line does not float above the bottom of the content`() {
        // 900 - 80 - 100 = 720 is the lowest the line may sit when only 100 px follows it.
        assertEquals(-720, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80, spaceBelowPx = 100))
        // Enough room below leaves it centred.
        assertEquals(-410, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80, spaceBelowPx = 5000))
    }

    @Test
    fun `a list too short to centre is top aligned`() {
        assertEquals(-20, LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, 900, 80, spaceAbovePx = 20, spaceBelowPx = 20))
    }

    @Test
    fun `nonsense sizes never throw and never push the line below the viewport`() {
        for (viewport in listOf(-5, 0, 1, 900)) {
            for (item in listOf(-5, 0, 1, 80, 5000)) {
                val offset = LyricsAnchorMath.targetOffset(LyricsAnchor.CENTER, viewport, item)
                assertTrue(offset <= 0)
                assertTrue(-offset <= viewport.coerceAtLeast(0))
            }
        }
        assertTrue(LyricsAnchorMath.forLine(LyricsAnchor.CENTER, 900, 0, -3) <= 0)
    }

    @Test
    fun `for line counts the lines above at the line's own height`() {
        assertEquals(0, LyricsAnchorMath.forLine(LyricsAnchor.CENTER, 900, 80, 0))
        assertEquals(-80, LyricsAnchorMath.forLine(LyricsAnchor.CENTER, 900, 80, 1))
        assertEquals(-410, LyricsAnchorMath.forLine(LyricsAnchor.CENTER, 900, 80, 10))
    }

    @Test
    fun `saved names come back and anything else is top`() {
        assertEquals(LyricsAnchor.CENTER, LyricsAnchor.fromName("CENTER"))
        assertEquals(LyricsAnchor.CENTER, LyricsAnchor.fromName(" center "))
        assertEquals(LyricsAnchor.TOP, LyricsAnchor.fromName("TOP"))
        assertEquals(LyricsAnchor.TOP, LyricsAnchor.fromName(null))
        assertEquals(LyricsAnchor.TOP, LyricsAnchor.fromName("MIDDLE"))
    }
}
