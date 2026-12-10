package com.music.muses.desktop

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** BOOT IMG: user pictures (10 to 80), random order, picture formats, EXIF orientation. Pure, no Skia, no disk. */
class DesktopBootImagesTest {

    @Test
    fun userPicturesNeedTenAndOnlyWhenAsked() {
        assertFalse(BootImageRules.useUser(BootImageSource.BUILT_IN, 50))
        assertFalse(BootImageRules.useUser(BootImageSource.MINE, 9))
        assertTrue(BootImageRules.useUser(BootImageSource.MINE, 10))
        assertTrue(BootImageRules.useUser(BootImageSource.BOTH, 80))
        assertFalse(BootImageRules.useUser(BootImageSource.BOTH, 3))
    }

    @Test
    fun builtInStaysUnlessMineIsEnough() {
        assertTrue(BootImageRules.useBuiltIn(BootImageSource.BUILT_IN, 0))
        assertTrue(BootImageRules.useBuiltIn(BootImageSource.MINE, 4))
        assertFalse(BootImageRules.useBuiltIn(BootImageSource.MINE, 10))
        assertTrue(BootImageRules.useBuiltIn(BootImageSource.BOTH, 40))
    }

    @Test
    fun limitKeepsAtMostEighty() {
        val all: List<Int> = (1..120).toList()
        val ordered: List<Int> = BootImageRules.limitUser(all, false, Random(1))
        assertEquals((1..80).toList(), ordered)
        val drawn: List<Int> = BootImageRules.limitUser(all, true, Random(1))
        assertEquals(80, drawn.size)
        assertEquals(80, drawn.toSet().size)
        assertTrue(drawn.all { it in 1..120 })
        assertEquals(all.take(30), BootImageRules.limitUser(all.take(30), false, Random(2)))
    }

    @Test
    fun permutationIsAPermutation() {
        val p: List<Int> = BootImageRules.permutation(25, Random(7))
        assertEquals((0 until 25).toList(), p.sorted())
        assertTrue(BootImageRules.permutation(0, Random(7)).isEmpty())
        assertTrue(BootImageRules.permutation(-3, Random(7)).isEmpty())
    }

    @Test
    fun shuffledPlaylistKeepsPatternAndUsesEverythingOnce() {
        val list: List<BootSceneRef> = BootPlaylist.shuffled(12, 5, Random(3), -1)
        assertEquals(17, list.size)
        assertFalse(list[0].art)
        assertTrue(list[1].art && list[2].art && !list[3].art)
        assertEquals((0 until 12).toList(), list.filter { it.art }.map { it.id }.sorted())
        assertEquals((0 until 5).toList(), list.filter { !it.art }.map { it.id }.sorted())
    }

    @Test
    fun shuffledPlaylistIsNotAlwaysTheFixedQueue() {
        val fixed: List<BootSceneRef> = BootPlaylist.build(30, 5)
        var different = 0
        for (seed in 1..10) {
            if (BootPlaylist.shuffled(30, 5, Random(seed), -1) != fixed) different += 1
        }
        assertTrue(different >= 9)
    }

    @Test
    fun shuffledPlaylistAvoidsTheLastFirstPicture() {
        for (seed in 1..40) {
            val list: List<BootSceneRef> = BootPlaylist.shuffled(10, 5, Random(seed), 4)
            val first: BootSceneRef = list.first { it.art }
            assertNotEquals(4, first.id)
        }
    }

    @Test
    fun shuffledPlaylistHandlesEmptyAndSingle() {
        assertTrue(BootPlaylist.shuffled(0, 0, Random(1), -1).isEmpty())
        val one: List<BootSceneRef> = BootPlaylist.shuffled(1, 0, Random(1), 0)
        assertEquals(listOf(BootSceneRef(true, 0)), one)
        assertEquals(5, BootPlaylist.shuffled(0, 5, Random(1), -1).size)
    }

    @Test
    fun imageNamesAreMatchedWithoutCaseAndRejectOthers() {
        for (n in listOf("a.jpg", "A.JPEG", "b.PNG", "c.webp", "d.bmp", "e.gif", "f.jfif")) assertTrue(BootImageRules.isImageName(n), n)
        for (n in listOf("a.txt", "b.avif", "c.heic", "README.txt", "jpg", "d.jpg.exe")) assertFalse(BootImageRules.isImageName(n), n)
    }

    @Test
    fun sourceCodesRoundTripAndUnknownIsBuiltIn() {
        for (s in BootImageSource.values()) assertEquals(s, BootImageRules.sourceOf(s.code))
        assertEquals(BootImageSource.BUILT_IN, BootImageRules.sourceOf(77))
    }

    @Test
    fun statusLineSaysWhatIsUsed() {
        assertTrue(BootImageRules.statusLine(BootImageSource.MINE, 6).contains("at least 10"))
        assertTrue(BootImageRules.statusLine(BootImageSource.MINE, 95).contains("Only 80"))
        assertTrue(BootImageRules.statusLine(BootImageSource.BOTH, 25).contains("all in use"))
        assertTrue(BootImageRules.statusLine(BootImageSource.BUILT_IN, 25).contains("built-in"))
    }

    private fun jpegWithOrientation(value: Int, little: Boolean): ByteArray {
        val tiff: MutableList<Int> = ArrayList()
        fun w16(v: Int) { if (little) { tiff.add(v and 0xFF); tiff.add((v shr 8) and 0xFF) } else { tiff.add((v shr 8) and 0xFF); tiff.add(v and 0xFF) } }
        fun w32(v: Int) { if (little) { w16(v and 0xFFFF); w16((v shr 16) and 0xFFFF) } else { w16((v shr 16) and 0xFFFF); w16(v and 0xFFFF) } }
        tiff.add(if (little) 'I'.code else 'M'.code)
        tiff.add(if (little) 'I'.code else 'M'.code)
        w16(42)
        w32(8)
        w16(1) // one entry
        w16(0x0112)
        w16(3)
        w32(1)
        w16(value)
        w16(0)
        w32(0)
        val body: List<Int> = listOf('E'.code, 'x'.code, 'i'.code, 'f'.code, 0, 0) + tiff
        val len: Int = body.size + 2
        val all: MutableList<Int> = arrayListOf(0xFF, 0xD8, 0xFF, 0xE1, (len shr 8) and 0xFF, len and 0xFF)
        all.addAll(body)
        all.addAll(listOf(0xFF, 0xD9, 0, 0))
        return ByteArray(all.size) { all[it].toByte() }
    }

    @Test
    fun exifOrientationIsReadInBothByteOrders() {
        for (v in 1..8) {
            assertEquals(v, BootExif.orientation(jpegWithOrientation(v, true)))
            assertEquals(v, BootExif.orientation(jpegWithOrientation(v, false)))
        }
    }

    @Test
    fun exifOrientationFallsBackToUpright() {
        assertEquals(1, BootExif.orientation(ByteArray(0)))
        assertEquals(1, BootExif.orientation(ByteArray(40) { 7 }))
        assertEquals(1, BootExif.orientation(jpegWithOrientation(9, true)))
        val cut: ByteArray = jpegWithOrientation(6, true).copyOf(14)
        assertEquals(1, BootExif.orientation(cut))
        // a PNG signature is not a JPEG
        assertEquals(1, BootExif.orientation(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test
    fun orientedSizeSwapsForQuarterTurns() {
        assertEquals(Pair(400, 300), BootExif.orientedSize(1, 400, 300))
        assertEquals(Pair(400, 300), BootExif.orientedSize(4, 400, 300))
        for (o in 5..8) assertEquals(Pair(300, 400), BootExif.orientedSize(o, 400, 300))
    }

    private fun apply(m: FloatArray, x: Float, y: Float): Pair<Float, Float> =
        Pair(m[0] * x + m[1] * y + m[2], m[3] * x + m[4] * y + m[5])

    @Test
    fun exifMatricesKeepCornersInsideTheUprightPicture() {
        val w = 400
        val h = 300
        for (o in 1..8) {
            val size: Pair<Int, Int> = BootExif.orientedSize(o, w, h)
            val m: FloatArray = BootExif.matrix(o, w, h)
            for (corner in listOf(Pair(0f, 0f), Pair(w.toFloat(), 0f), Pair(0f, h.toFloat()), Pair(w.toFloat(), h.toFloat()))) {
                val p: Pair<Float, Float> = apply(m, corner.first, corner.second)
                assertTrue(p.first in -0.001f..size.first + 0.001f, "o=$o x=${p.first}")
                assertTrue(p.second in -0.001f..size.second + 0.001f, "o=$o y=${p.second}")
            }
        }
        // rotate 90 clockwise (6): the stored top-left corner ends up top-right
        val six: Pair<Float, Float> = apply(BootExif.matrix(6, 400, 300), 0f, 0f)
        assertEquals(300f, six.first)
        assertEquals(0f, six.second)
    }
}
