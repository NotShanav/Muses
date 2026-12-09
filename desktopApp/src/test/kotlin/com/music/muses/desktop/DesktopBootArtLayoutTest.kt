package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** BOOT B3: manifest parsing, decode size and the zoom window. */
class DesktopBootArtLayoutTest {

    @Test
    fun manifestSkipsCommentsBlanksAndPaths() {
        val text = """
            # comment

            met_1.webp|Violin|Someone|CC0|https://example.org|0.3|0.7
            ../evil.webp|x
            sub/dir.webp|x
            notes.txt|x
            aic_2.webp
            C:\x.webp
        """.trimIndent()
        val list: List<BootArtEntry> = BootArtLayout.parseManifest(text)
        assertEquals(listOf("met_1.webp", "aic_2.webp"), list.map { it.file })
        assertEquals("Violin", list[0].title)
        assertEquals(0.3f, list[0].focalX)
        assertEquals(0.7f, list[0].focalY)
        assertEquals("aic_2.webp", list[1].title)
        assertEquals(0.5f, list[1].focalX)
    }

    @Test
    fun badFocalValuesFallBack() {
        val list: List<BootArtEntry> = BootArtLayout.parseManifest("a.webp|t|c|l|p|nope|9")
        assertEquals(0.5f, list[0].focalX)
        assertEquals(1f, list[0].focalY)
    }

    @Test
    fun emptyManifestIsEmpty() {
        assertTrue(BootArtLayout.parseManifest("").isEmpty())
    }

    @Test
    fun decodeSizeNeverUpscalesAndCoversTheWindow() {
        assertEquals(Pair(1000, 500), BootArtLayout.decodeSize(1000, 500, 4000, 2000))
        val s: Pair<Int, Int> = BootArtLayout.decodeSize(4000, 2000, 1000, 500)
        assertTrue(s.first >= 1000 && s.second >= 500)
        assertTrue(s.first < 4000)
        assertEquals(Pair(1, 1), BootArtLayout.decodeSize(0, 0, 100, 100))
    }

    @Test
    fun sourceStaysInsideThePictureAndKeepsTheWindowShape() {
        for (variant in 0..1) {
            for (step in 0..10) {
                val t: Float = step / 10f
                val s: BootArtSource = BootArtLayout.source(2000, 1000, 1200, 800, t, 0.9f, 0.1f, variant)
                assertTrue(s.left >= 0 && s.top >= 0)
                assertTrue(s.left + s.width <= 2000)
                assertTrue(s.top + s.height <= 1000)
                val aspect: Float = s.width.toFloat() / s.height.toFloat()
                assertTrue(aspect > 1.45f && aspect < 1.55f)
            }
        }
    }

    @Test
    fun zoomDirectionFollowsTheVariant() {
        val inStart: BootArtSource = BootArtLayout.source(2000, 1000, 1000, 500, 0f, 0.5f, 0.5f, 0)
        val inEnd: BootArtSource = BootArtLayout.source(2000, 1000, 1000, 500, 1f, 0.5f, 0.5f, 0)
        assertTrue(inEnd.width < inStart.width)
        val outStart: BootArtSource = BootArtLayout.source(2000, 1000, 1000, 500, 0f, 0.5f, 0.5f, 1)
        assertTrue(outStart.width < inStart.width)
    }

    @Test
    fun oddInputsDoNotThrow() {
        BootArtLayout.source(0, 0, 0, 0, Float.NaN, Float.NaN, Float.NaN, -3)
        val s: BootArtSource = BootArtLayout.source(500, 2000, 1000, 500, 0.5f, 0.5f, 0.5f, -1)
        assertTrue(s.width in 1..500 && s.height in 1..2000)
    }
}
