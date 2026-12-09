package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** BOOT B1: the assembly timeline (pure) and the traced logo data (no Skia, no window). */
class DesktopBootAssemblyTest {

    private fun all(l: BootAssemblyLayers): List<Float> = listOf(l.stem, l.ribbon, l.fold, l.note, l.shimmer)

    @Test
    fun startsEmptyAndEndsComplete() {
        assertTrue(all(bootAssemblyLayers(0f)).all { it == 0f })
        assertTrue(all(bootAssemblyLayers(1f)).all { it == 1f })
    }

    @Test
    fun outOfRangeAndNaNAreSafe() {
        assertEquals(bootAssemblyLayers(0f), bootAssemblyLayers(-3f))
        assertEquals(bootAssemblyLayers(1f), bootAssemblyLayers(7f))
        assertEquals(bootAssemblyLayers(0f), bootAssemblyLayers(Float.NaN))
        assertEquals(bootAssemblyLayers(1f), bootAssemblyLayers(Float.POSITIVE_INFINITY))
    }

    @Test
    fun everyLayerStaysInRangeAndNeverGoesBackwards() {
        var prev: List<Float> = all(bootAssemblyLayers(0f))
        for (i in 1..200) {
            val now: List<Float> = all(bootAssemblyLayers(i / 200f))
            for (k in now.indices) {
                assertTrue(now[k] in 0f..1f, "layer $k out of range at step $i")
                assertTrue(now[k] >= prev[k], "layer $k went backwards at step $i")
            }
            prev = now
        }
    }

    @Test
    fun layersArriveInOrderStemRibbonFoldNote() {
        val l = bootAssemblyLayers(0.2f)
        assertTrue(l.stem > l.ribbon, "stem leads the ribbon")
        assertTrue(l.ribbon > l.fold, "ribbon leads the fold")
        assertEquals(0f, l.note)
        assertEquals(0f, l.shimmer)
        val m = bootAssemblyLayers(0.6f)
        assertEquals(1f, m.stem)
        assertTrue(m.fold > m.note, "fold leads the note")
        assertEquals(0f, m.shimmer)
    }

    @Test
    fun windowsOverlapSoItIsOneMotion() {
        val l = bootAssemblyLayers(0.3f)
        assertTrue(l.stem > 0f && l.stem < 1f)
        assertTrue(l.ribbon > 0f && l.ribbon < 1f)
        assertTrue(bootAssemblyLayers(0.52f).let { it.fold > 0f && it.fold < 1f && it.note > 0f && it.note < 1f })
    }

    @Test
    fun shimmerOnlyStartsAfterTheNoteIsDown() {
        assertEquals(0f, bootAssemblyLayers(0.69f).shimmer)
        assertTrue(bootAssemblyLayers(0.9f).shimmer > 0f)
        assertEquals(1f, bootAssemblyLayers(0.9f).note)
    }

    // ---- traced logo data -------------------------------------------------------------------------------------------

    private fun endpoints(piece: BootLogoPiece): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        for (s in BootLogoSource.segments(piece)) {
            when (s) {
                is BootSeg.Move -> out.add(s.x to s.y)
                is BootSeg.Line -> out.add(s.x to s.y)
                is BootSeg.Cubic -> out.add(s.x to s.y)
                is BootSeg.Close -> {}
            }
        }
        return out
    }

    @Test
    fun everyPieceIsOneClosedShape() {
        for (piece in BootLogoPiece.values()) {
            val segs: List<BootSeg> = BootLogoSource.segments(piece)
            assertTrue(segs.first() is BootSeg.Move, "$piece starts with a move")
            assertTrue(segs.last() is BootSeg.Close, "$piece ends with close")
            assertEquals(1, segs.count { it is BootSeg.Move }, "$piece has one contour")
            assertEquals(1, segs.count { it is BootSeg.Close }, "$piece closes once")
        }
    }

    @Test
    fun piecesStayInsideTheArtworkBoxAndTouchAllFourSides() {
        val all: List<Pair<Float, Float>> = BootLogoPiece.values().flatMap { endpoints(it) }
        for ((x, y) in all) {
            assertTrue(x >= BootLogoSource.LEFT - 0.5f && x <= BootLogoSource.RIGHT + 0.5f, "x=$x")
            assertTrue(y >= BootLogoSource.TOP - 0.5f && y <= BootLogoSource.BOTTOM + 0.5f, "y=$y")
        }
        assertEquals(BootLogoSource.LEFT, all.minOf { it.first })
        assertEquals(BootLogoSource.RIGHT, all.maxOf { it.first })
        assertEquals(BootLogoSource.TOP, all.minOf { it.second })
        assertEquals(BootLogoSource.BOTTOM, all.maxOf { it.second })
    }

    @Test
    fun fitKeepsAspectCentresAndHandlesEmpty() {
        val exact = bootLogoFit(androidx.compose.ui.geometry.Size(BootLogoSource.WIDTH, BootLogoSource.HEIGHT))
        assertEquals(1f, exact.scale, 1e-4f)
        assertEquals(0f, exact.dx, 1e-3f)
        assertEquals(0f, exact.dy, 1e-3f)
        val wide = bootLogoFit(androidx.compose.ui.geometry.Size(BootLogoSource.WIDTH * 2f, BootLogoSource.HEIGHT))
        assertEquals(1f, wide.scale, 1e-4f)
        assertEquals(BootLogoSource.WIDTH / 2f, wide.dx, 1e-2f)
        assertEquals(0f, wide.x(BootLogoSource.LEFT) - wide.dx, 1e-3f)
        val none = bootLogoFit(androidx.compose.ui.geometry.Size(0f, 100f))
        assertEquals(0f, none.scale)
    }
}
