package com.music.muses.desktop

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.min

/**
 * BOOT B1: the Muses logo (file `Gradient_M_Ribbon_App_Icon.png`) traced into four vector pieces, plus the boot palette.
 * Experimental start-up animation, desktop only. Pure data and small helpers: no state, no I/O.
 */

/** The logo gradient (peach, pink, purple on near-black). Sampled from the icon. */
internal object BootPalette {
    val background: Color = Color(0xFF050207)
    val peach: Color = Color(0xFFFDA88E)
    val pink: Color = Color(0xFFF5458D)
    val purple: Color = Color(0xFF9C29E6)
    val deepPurple: Color = Color(0xFF2A0A44)
}

/** Back to front: the stem with its diagonal, the big ribbon (with the right leg), the dark inner fold, the note head. */
internal enum class BootLogoPiece { STEM, RIBBON, FOLD, NOTE }

/** One drawing command in the icon's own pixel space (1254 x 1254 source image). */
internal sealed interface BootSeg {
    data class Move(val x: Float, val y: Float) : BootSeg
    data class Line(val x: Float, val y: Float) : BootSeg
    data class Cubic(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : BootSeg
    object Close : BootSeg
}

/** Where the artwork sits in the source image, and the traced outlines. */
internal object BootLogoSource {
    const val LEFT: Float = 297f
    const val TOP: Float = 367f
    const val RIGHT: Float = 955f
    const val BOTTOM: Float = 861f
    const val WIDTH: Float = RIGHT - LEFT
    const val HEIGHT: Float = BOTTOM - TOP

    fun segments(piece: BootLogoPiece): List<BootSeg> = when (piece) {
        BootLogoPiece.STEM -> stem
        BootLogoPiece.RIBBON -> ribbon
        BootLogoPiece.FOLD -> fold
        BootLogoPiece.NOTE -> note
    }

    private val stem: List<BootSeg> = listOf(
        BootSeg.Move(365f, 404f),
        BootSeg.Cubic(365f, 382f, 381f, 367f, 400f, 367f),
        BootSeg.Cubic(410f, 367f, 419f, 370f, 428f, 376f),
        BootSeg.Line(650f, 528f),
        BootSeg.Line(580f, 577f),
        BootSeg.Line(506f, 527f),
        BootSeg.Line(500f, 531f),
        BootSeg.Line(500f, 650f),
        BootSeg.Line(366f, 690f),
        BootSeg.Close,
    )

    private val ribbon: List<BootSeg> = listOf(
        BootSeg.Move(580f, 577f),
        BootSeg.Cubic(626f, 498f, 745f, 430f, 820f, 388f),
        BootSeg.Cubic(840f, 377f, 860f, 371f, 880f, 371f),
        BootSeg.Cubic(925f, 371f, 955f, 420f, 955f, 490f),
        BootSeg.Line(955f, 705f),
        BootSeg.Cubic(955f, 742f, 938f, 776f, 905f, 798f),
        BootSeg.Line(830f, 837f),
        BootSeg.Cubic(822f, 841f, 817f, 837f, 817f, 831f),
        BootSeg.Line(817f, 603f),
        BootSeg.Line(937f, 603f),
        BootSeg.Line(937f, 540f),
        BootSeg.Cubic(930f, 495f, 895f, 474f, 855f, 482f),
        BootSeg.Cubic(790f, 497f, 700f, 560f, 652f, 597f),
        BootSeg.Cubic(642f, 606f, 625f, 606f, 615f, 598f),
        BootSeg.Close,
    )

    /** Drawn over the ribbon; its lower part (y > 603, x 817..937) overlaps the ribbon's right leg on purpose. */
    private val fold: List<BootSeg> = listOf(
        BootSeg.Move(506f, 527f),
        BootSeg.Line(580f, 577f),
        BootSeg.Line(615f, 598f),
        BootSeg.Cubic(625f, 606f, 642f, 606f, 652f, 597f),
        BootSeg.Cubic(700f, 560f, 790f, 497f, 855f, 482f),
        BootSeg.Cubic(895f, 474f, 930f, 495f, 937f, 540f),
        BootSeg.Line(937f, 650f),
        BootSeg.Line(817f, 650f),
        BootSeg.Line(817f, 603f),
        BootSeg.Cubic(740f, 598f, 670f, 630f, 610f, 702f),
        BootSeg.Cubic(570f, 748f, 530f, 790f, 490f, 822f),
        BootSeg.Line(500f, 806f),
        BootSeg.Line(500f, 531f),
        BootSeg.Close,
    )

    private val note: List<BootSeg> = listOf(
        BootSeg.Move(500f, 650f),
        BootSeg.Cubic(450f, 648f, 385f, 665f, 345f, 698f),
        BootSeg.Cubic(312f, 724f, 297f, 752f, 297f, 778f),
        BootSeg.Cubic(297f, 826f, 335f, 861f, 378f, 861f),
        BootSeg.Cubic(440f, 860f, 500f, 825f, 500f, 770f),
        BootSeg.Close,
    )
}

/** Maps source-image points into a box of `size` (artwork fitted and centred, aspect kept). */
internal data class BootLogoFit(val scale: Float, val dx: Float, val dy: Float) {
    fun x(sx: Float): Float = dx + (sx - BootLogoSource.LEFT) * scale
    fun y(sy: Float): Float = dy + (sy - BootLogoSource.TOP) * scale
}

internal fun bootLogoFit(size: Size): BootLogoFit {
    val w: Float = size.width
    val h: Float = size.height
    if (!(w > 0f) || !(h > 0f)) return BootLogoFit(0f, 0f, 0f)
    val scale: Float = min(w / BootLogoSource.WIDTH, h / BootLogoSource.HEIGHT)
    return BootLogoFit(scale, (w - BootLogoSource.WIDTH * scale) / 2f, (h - BootLogoSource.HEIGHT * scale) / 2f)
}

/** The traced piece scaled to fit `size`, centred. All four pieces share the same fit, so they line up. */
internal fun bootLogoPath(piece: BootLogoPiece, size: Size): Path {
    val fit: BootLogoFit = bootLogoFit(size)
    val path = Path()
    for (seg: BootSeg in BootLogoSource.segments(piece)) {
        when (seg) {
            is BootSeg.Move -> path.moveTo(fit.x(seg.x), fit.y(seg.y))
            is BootSeg.Line -> path.lineTo(fit.x(seg.x), fit.y(seg.y))
            is BootSeg.Cubic -> path.cubicTo(
                fit.x(seg.x1), fit.y(seg.y1), fit.x(seg.x2), fit.y(seg.y2), fit.x(seg.x), fit.y(seg.y),
            )
            is BootSeg.Close -> path.close()
        }
    }
    return path
}
