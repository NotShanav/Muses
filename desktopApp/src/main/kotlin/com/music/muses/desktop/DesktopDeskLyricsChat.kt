package com.music.muses.desktop

import java.awt.Color
import java.awt.Graphics2D
import java.awt.font.FontRenderContext
import java.awt.font.TextLayout
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Text messages: two sung bubbles, the one being sung, and typing dots that turn into the
 * next one. The stack stands on a fixed floor like a chat, so the dots never move.
 * Sizes are for a 1919 px wide screen and are multiplied by the screen's scale.
 */

internal object DeskChatLook {
    const val SIZE = 38f // 2 % of the width
    const val READING_SIZE = 23f // 1.2 %, as in the mock-up
    const val PAD_X = 29f
    const val PAD_Y = 19f
    const val RADIUS = 42f
    const val TAIL = 8f
    const val GAP = 23f
    const val DOTS_WIDTH = 124f
    const val DOTS_HEIGHT = 70f

    /** How far below the column's middle the dots stand. */
    const val FLOOR = 220f
    const val MAX_WIDTH = 0.867f // of the column: 26 of 30 %

    const val UNSUNG = 0.18f
    const val OLD_ALPHA = 0.6f
    const val POP_MS = 350f

    val GREY = Color(0xF2, 0xF2, 0xF7)
    val BLUE = Color(0x0A, 0x84, 0xFF)
    val INK = Color(0x11, 0x11, 0x11)
    val DOT = Color(0x66, 0x66, 0x66)

    /** 0 to 1 with a slight overshoot on the way. */
    fun pop(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        val u = x - 1f
        return 1f + 2.4f * u * u * u + 1.4f * u * u
    }
}

/** A word inside its bubble: [x] and baseline [y] from the bubble's top left. */
private class ChatWord(val layout: TextLayout, val x: Float, val y: Float, val word: DeskWord, val strength: Float)

private class Bubble(val words: List<ChatWord>, val width: Float, val height: Float, val mine: Boolean) {
    var sung: BufferedImage? = null
}

private class Box(var x: Float, var y: Float, var width: Float, var height: Float)

internal class DeskChat(
    private val scale: Float,
    private val maxHeight: Float,
    private val text: (Int) -> DeskLineText,
    /** Blue and on the right: every other sung line. */
    private val mine: (Int) -> Boolean,
) {
    private val frc = FontRenderContext(null, true, true)
    private val bubbles = HashMap<Int, Bubble>()
    private val pad = ceil(70f * scale).toInt()

    private class Piece(val word: DeskWord, val main: TextLayout, val reading: TextLayout?) {
        val width = maxOf(main.advance, reading?.advance ?: 0f)
    }

    /** Never wider than [width]: a long word is set smaller. */
    private fun sized(shown: String, size: Float, width: Float): TextLayout {
        val probe = TextLayout(shown, DeskFonts.fit(DeskFonts.medium, shown, size), frc)
        if (probe.advance <= width) return probe
        return TextLayout(shown, DeskFonts.fit(DeskFonts.medium, shown, size * width / probe.advance), frc)
    }

    private fun rows(pieces: List<Piece>, width: Float, space: Float): List<List<Piece>> {
        val rows = ArrayList<MutableList<Piece>>()
        var used = 0f
        for (piece in pieces) {
            val gap = if (rows.isNotEmpty() && rows.last().last().word.spaceAfter) space else 0f
            if (rows.isEmpty() || used + gap + piece.width > width) {
                rows.add(mutableListOf(piece))
                used = piece.width
            } else {
                rows.last().add(piece)
                used += gap + piece.width
            }
        }
        return rows
    }

    private fun total(row: List<Piece>, space: Float): Float {
        var sum = 0f
        row.forEachIndexed { i, p -> sum += p.width + if (i > 0 && row[i - 1].word.spaceAfter) space else 0f }
        return sum
    }

    private fun build(i: Int, column: Int, shrink: Float): Bubble {
        val line = text(i)
        val words = line.words
        val reading = line.reading
        val size = DeskChatLook.SIZE * scale * shrink
        val small = DeskChatLook.READING_SIZE * scale * shrink
        val padX = DeskChatLook.PAD_X * scale
        val padY = DeskChatLook.PAD_Y * scale
        val inner = column * DeskChatLook.MAX_WIDTH - padX * 2
        val paired = reading.size == words.size
        val pieces = words.mapIndexed { n, w ->
            val said = reading.getOrNull(n)?.takeIf { paired && !it.text.equals(w.text, ignoreCase = true) }
            Piece(w, sized(w.text, size, inner), said?.let { sized(it.text, small, inner) })
        }
        val space = size * 0.3f
        val main = rows(pieces, inner, space)
        // Word counts differ, so the reading cannot sit word by word: its own rows underneath.
        val under = if (paired || reading.isEmpty()) emptyList()
        else rows(reading.map { Piece(it, sized(it.text, small, inner), null) }, inner, small * 0.3f)
        val wide = maxOf(main.maxOfOrNull { total(it, space) } ?: 0f, under.maxOfOrNull { total(it, small * 0.3f) } ?: 0f)

        val placed = ArrayList<ChatWord>()
        var y = padY

        /** One row, left to right, or right to left for right-to-left scripts. */
        fun place(row: List<Piece>, gapSize: Float, put: (Piece, Float) -> Unit) {
            val rtl = row.first().word.text.any { it in '\u0590'..'\u08FF' }
            var x = padX + if (rtl) total(row, gapSize) else 0f
            row.forEachIndexed { n, p ->
                val gap = if (n > 0 && row[n - 1].word.spaceAfter) gapSize else 0f
                if (rtl) x -= gap + p.width else x += gap
                put(p, x)
                if (!rtl) x += p.width
            }
        }
        for (row in main) {
            val baseline = y + size * 1.02f
            place(row, space) { p, x ->
                placed.add(ChatWord(p.main, x, baseline, p.word, 1f))
                p.reading?.let { placed.add(ChatWord(it, x, baseline + small * 1.3f, p.word, 0.7f)) }
            }
            y += size * 1.35f + if (row.any { it.reading != null }) small * 1.35f else 0f
        }
        for (row in under) {
            place(row, small * 0.3f) { p, x -> placed.add(ChatWord(p.main, x, y + small * 1.05f, p.word, 0.7f)) }
            y += small * 1.4f
        }
        return Bubble(placed, wide + padX * 2, y + padY, mine(i))
    }

    private fun bubble(i: Int, column: Int): Bubble = bubbles.getOrPut(i) {
        if (bubbles.size > 8) bubbles.clear()
        var shrink = 1f
        var built = build(i, column, shrink)
        while (built.height > maxHeight && shrink > 0.45f) {
            shrink *= 0.9f
            built = build(i, column, shrink)
        }
        built
    }

    /** A rounded box whose corner on the speaker's side is nearly square. */
    private fun shape(box: Box, mine: Boolean): Path2D {
        val r = minOf(DeskChatLook.RADIUS * scale, box.height / 2f, box.width / 2f).coerceAtLeast(0f)
        val tail = minOf(DeskChatLook.TAIL * scale, r)
        val br = if (mine) tail else r
        val bl = if (mine) r else tail
        val x = box.x.toDouble()
        val y = box.y.toDouble()
        val right = x + box.width
        val bottom = y + box.height
        return Path2D.Double().apply {
            moveTo(x + r, y)
            lineTo(right - r, y)
            quadTo(right, y, right, y + r)
            lineTo(right, bottom - br)
            quadTo(right, bottom, right - br, bottom)
            lineTo(x + bl, bottom)
            quadTo(x, bottom, x, bottom - bl)
            lineTo(x, y + r)
            quadTo(x, y, x + r, y)
            closePath()
        }
    }

    /** The bubble's body and its soft shadow, drawn at a quarter size so it costs little each frame. */
    private fun body(g: Graphics2D, box: Box, mine: Boolean, alpha: Float) {
        val quarter = DeskDraw.image(
            ceil((box.width + pad * 2) / 4f).toInt(),
            ceil((box.height + pad * 2) / 4f).toInt(),
        )
        val s = DeskDraw.graphics(quarter)
        s.scale(0.25, 0.25)
        s.color = Color(0, 0, 0, 0x77)
        s.translate((pad - box.x).toDouble(), (pad - box.y + 11f * scale).toDouble())
        s.fill(shape(box, mine))
        s.dispose()
        val soft = DeskDraw.blur(quarter, (5f * scale).roundToInt().coerceAtLeast(1))
        DeskDraw.put(g, soft, (box.x - pad).toDouble(), (box.y - pad).toDouble(), 4.0, alpha)
        val copy = g.create() as Graphics2D
        copy.composite = java.awt.AlphaComposite.SrcOver.derive(alpha.coerceIn(0f, 1f))
        copy.color = if (mine) DeskChatLook.BLUE else DeskChatLook.GREY
        copy.fill(shape(box, mine))
        copy.dispose()
    }

    private fun words(g: Graphics2D, bubble: Bubble, x: Float, y: Float, alpha: Float, positionMs: Long?) {
        val copy = g.create() as Graphics2D
        copy.color = if (bubble.mine) Color.WHITE else DeskChatLook.INK
        for (w in bubble.words) {
            val lit = if (positionMs == null || positionMs >= w.word.startMs) 1f else DeskChatLook.UNSUNG
            copy.composite = java.awt.AlphaComposite.SrcOver.derive((alpha * w.strength * lit).coerceIn(0f, 1f))
            w.layout.draw(copy, x + w.x, y + w.y)
        }
        copy.dispose()
    }

    /** A sung bubble, flattened once so it fades as one piece. */
    private fun old(g: Graphics2D, bubble: Bubble, x: Float, y: Float, alpha: Float) {
        val image = bubble.sung ?: DeskDraw.image(ceil(bubble.width).toInt() + pad * 2, ceil(bubble.height).toInt() + pad * 2).also {
            val into = DeskDraw.graphics(it)
            val box = Box(pad.toFloat(), pad.toFloat(), bubble.width, bubble.height)
            body(into, box, bubble.mine, 1f)
            words(into, bubble, box.x, box.y, 1f, null)
            into.dispose()
            bubble.sung = it
        }
        DeskDraw.put(g, image, (x - pad).toDouble(), (y - pad).toDouble(), 1.0, alpha)
    }

    /** Three dots, a wave running through them. The wave follows the song, so a pause holds it still. */
    private fun dots(g: Graphics2D, box: Box, mine: Boolean, alpha: Float, phase: Float?) {
        val copy = g.create() as Graphics2D
        val size = 14f * scale
        val step = 25f * scale
        for (n in 0..2) {
            val wave = if (phase == null) 0.7f
            else 0.35f + 0.65f * maxOf(0f, sin((phase - n * 0.16f) * 2f * PI.toFloat()))
            copy.composite = java.awt.AlphaComposite.SrcOver.derive((alpha * wave).coerceIn(0f, 1f))
            copy.color = if (mine) Color.WHITE else DeskChatLook.DOT
            val cx = box.x + box.width / 2f + (n - 1) * step
            val cy = box.y + box.height / 2f
            copy.fill(java.awt.geom.Ellipse2D.Float(cx - size / 2f, cy - size / 2f, size, size))
        }
        copy.dispose()
    }

    /**
     * Draws one pane. [gone] are the sung lines, newest first: two are shown and a third fades
     * out as it leaves. [now] and [next] are line numbers or -1. [shows] says whether this pane
     * draws a line; the others still take their room, so both panes agree on the heights.
     * [sinceMs] is the time since the line changed, huge when nothing should move.
     * [wasSinging] is true when the line before this one had words.
     */
    fun draw(
        g: Graphics2D,
        gone: List<Int>,
        now: Int,
        next: Int,
        shows: (Int) -> Boolean,
        left: (Int) -> Int,
        width: (Int) -> Int,
        middle: Float,
        sinceMs: Float,
        wasSinging: Boolean,
        positionMs: Long,
        reduced: Boolean,
    ) {
        val raw = if (reduced) 1f else (sinceMs / DeskChatLook.POP_MS).coerceIn(0f, 1f)
        val eased = DeskColumnLook.easeOut(raw)
        // The new bubble and the ones it pushes up share one curve, so they never overlap.
        val k = DeskChatLook.pop(raw)
        val gap = DeskChatLook.GAP * scale
        val floor = middle + DeskChatLook.FLOOR * scale
        val dotsWidth = DeskChatLook.DOTS_WIDTH * scale
        val dotsHeight = DeskChatLook.DOTS_HEIGHT * scale

        fun edge(i: Int, wide: Float): Float = if (mine(i)) left(i) + width(i) - wide else left(i).toFloat()

        // The bottom of the newest bubble: just above the dots' place.
        var bottom = floor - dotsHeight - gap
        val current = if (now >= 0) bubble(now, width(now)) else null
        val currentBox = current?.let { Box(edge(now, it.width), bottom - it.height, it.width, it.height) }
        // How far the older bubbles still have to travel up.
        var lag = 0f
        if (current != null) {
            bottom -= current.height + gap
            lag = (current.height + gap) * (1f - k)
        }

        val leaving = if (wasSinging) 3 else 2
        gone.take(leaving).forEachIndexed { n, i ->
            val b = bubble(i, width(i))
            val y = bottom - b.height
            bottom = y - gap
            val alpha = when {
                n >= 2 -> DeskChatLook.OLD_ALPHA * (1f - eased)
                n == 0 && wasSinging -> 1f + (DeskChatLook.OLD_ALPHA - 1f) * eased
                else -> DeskChatLook.OLD_ALPHA
            }
            // A stack of very long lines loses its oldest bubble rather than cutting it in half.
            if (shows(i) && y >= 0f) old(g, b, edge(i, b.width), y + lag, alpha)
        }

        if (current != null && currentBox != null && shows(now)) {
            // Out of the dots: the same colour and side, growing into the bubble.
            fun mix(from: Float, to: Float) = from + (to - from) * k
            val box = Box(
                mix(edge(now, dotsWidth), currentBox.x),
                mix(floor - dotsHeight, currentBox.y),
                mix(dotsWidth, currentBox.width),
                mix(dotsHeight, currentBox.height),
            )
            body(g, box, current.mine, 1f)
            if (raw < 0.4f) dots(g, box, current.mine, 1f - raw / 0.4f, null)
            val inside = g.create() as Graphics2D
            inside.clip(shape(box, current.mine))
            val x = if (current.mine) box.x + box.width - current.width else box.x
            val y = box.y + (box.height - current.height) / 2f
            words(inside, current, x, y, ((raw - 0.2f) / 0.5f).coerceIn(0f, 1f), positionMs)
            inside.dispose()
        }

        if (next >= 0 && shows(next)) {
            // New dots wait until the last ones have left as a bubble.
            val alpha = if (current == null || reduced) 1f else ((sinceMs - 220f) / 180f).coerceIn(0f, 1f)
            if (alpha > 0f) {
                val box = Box(edge(next, dotsWidth), floor - dotsHeight, dotsWidth, dotsHeight)
                body(g, box, mine(next), alpha)
                dots(g, box, mine(next), alpha, if (reduced) null else Math.floorMod(positionMs, 1200L) / 1200f)
            }
        }
    }
}
