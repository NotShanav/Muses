package com.music.muses.desktop

import java.awt.Color
import java.awt.Graphics2D
import java.awt.font.FontRenderContext
import java.awt.font.TextLayout
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Window lights: each word is drawn into a coarse grid and every covered cell is a small
 * window. Lit windows cross each word from its first letter as it is sung.
 * Sizes are for a 1919 px wide screen and are multiplied by the screen's scale.
 */

internal object DeskLightsLook {
    const val COLUMNS = 92
    const val ROWS = 21 // cells in one row of text
    const val FONT = 17f // in cells
    const val BASELINE = 16
    const val SPACE = 6 // cells between words
    const val WINDOW = 0.75f // of a cell; the rest is wall
    const val NEIGHBOUR = 0.5f // size of the gone and coming lines
    const val NEIGHBOUR_WINDOW = 0.85f // less wall, so small letters stay readable
    const val READING_SIZE = 29f // 1.5 %
    const val GLOW = 4 // the glow is drawn at 1/4 size

    val UNLIT = Color(190, 205, 255, 51)
    val UNLIT_LOVE = Color(255, 150, 170, 66)
    val WARM = Color(0xFF, 0xC5, 0x72)
    val ORANGE = Color(0xFF, 0x9F, 0x55)
    val CREAM = Color(0xFF, 0xF6, 0xDC)
    val ROSE_SOFT = Color(0xFF, 0x7A, 0x8A)
    val ROSE_PALE = Color(0xFF, 0xD6, 0xDC)
    val GLOW_WARM = Color(0xFF, 0x9D, 0x4D, 190)
    val GLOW_LOVE = Color(0xFF, 0x2D, 0x50, 215)
    val CAPTION = Color(0xFF, 0xD2, 0xB0)

    // Gone: lamps being put out, a few already dark. Coming: a dim, cool building.
    val GONE = Color(255, 188, 124, 225)
    val GONE_DARK = Color(255, 176, 108, 120)
    val GONE_LOVE = Color(255, 92, 120, 250)
    val GONE_LOVE_DARK = Color(255, 92, 120, 160)
    val COMING = Color(205, 218, 255, 185)
    val COMING_LOVE = Color(255, 140, 162, 225)

    /** Whether the window [across] (0..1) of its word is on. */
    fun lit(positionMs: Long, startMs: Long, untilMs: Long, across: Float, reduced: Boolean): Boolean {
        if (positionMs < startMs) return false
        if (reduced) return true
        return (positionMs - startMs).toFloat() / (untilMs - startMs).coerceAtLeast(1L) * 1.6f > across
    }

    fun colour(k: Float, love: Boolean): Color = when {
        love -> if (k < 0.1f) ROSE_PALE else if (k < 0.65f) DeskColumnLook.ROSE else ROSE_SOFT
        else -> if (k < 0.12f) CREAM else if (k < 0.7f) WARM else ORANGE
    }

    private val frc = FontRenderContext(null, true, true)

    private fun layout(shown: String, size: Float): TextLayout =
        TextLayout(shown, DeskFonts.fit(DeskFonts.bold, shown, size), frc)

    /** The word's covered cells, and how many cells wide it is (never more than [columns]). */
    fun cells(word: String, columns: Int): Pair<List<Pair<Int, Int>>, Int> {
        var made = layout(word, FONT)
        // Tall marks in some scripts must not be cut off by the row.
        val bounds = made.bounds
        val fits = minOf(
            1f,
            (BASELINE / (-bounds.y).coerceAtLeast(1.0)).toFloat(),
            ((ROWS - BASELINE) / bounds.maxY.coerceAtLeast(1.0)).toFloat(),
        )
        if (fits < 1f) made = layout(word, FONT * fits.coerceAtLeast(0.6f))
        val wide = ceil(made.advance).toInt().coerceIn(1, columns.coerceAtLeast(1))
        val image = DeskDraw.image(wide, ROWS)
        val g = DeskDraw.graphics(image)
        g.color = Color.BLACK
        // A word longer than the grid is squeezed into it.
        if (made.advance > wide) g.scale(wide / made.advance.toDouble(), 1.0)
        made.draw(g, 0f, BASELINE.toFloat())
        g.dispose()
        val out = ArrayList<Pair<Int, Int>>()
        for (y in 0 until ROWS) for (x in 0 until wide) if (image.getRGB(x, y) ushr 24 > 100) out.add(x to y)
        return out to wide
    }
}

/** One window. [x] and [y] are pixels in the block; [across] is its place in the word, 0..1. */
internal class DeskWindowCell(
    val x: Float,
    val y: Float,
    val word: DeskWord,
    val untilMs: Long,
    val across: Float,
    val k: Float,
    val love: Boolean,
)

internal class DeskCaption(val layout: TextLayout, val x: Float, val y: Float, val word: DeskWord, val love: Boolean)

internal class DeskLightsBlock(
    val cells: List<DeskWindowCell>,
    val pitch: Float,
    val height: Float,
    val captions: List<DeskCaption>,
)

internal class DeskLights(
    private val scale: Float,
    private val maxHeight: Float,
    private val text: (Int) -> DeskLineText,
) {
    private val frc = FontRenderContext(null, true, true)
    private val current = HashMap<Int, DeskLightsBlock>()
    private val neighbours = HashMap<Int, Pair<BufferedImage, Float>>()

    private class Piece(
        val index: Int,
        val cells: List<Pair<Int, Int>>,
        val wide: Int,
        val reading: TextLayout?,
        val width: Float,
    )

    private fun reading(shown: String, width: Float): TextLayout {
        val size = DeskLightsLook.READING_SIZE * scale
        val probe = TextLayout(shown, DeskFonts.fit(DeskFonts.bold, shown, size), frc)
        if (probe.advance <= width) return probe
        return TextLayout(shown, DeskFonts.fit(DeskFonts.bold, shown, size * width / probe.advance), frc)
    }

    private fun isRtl(s: String): Boolean = s.any { it in '\u0590'..'\u08FF' }

    private fun love(words: List<DeskWord>, other: List<DeskWord>, i: Int): Boolean =
        DeskKeywords.isRomantic(words[i].text) ||
            (other.size == words.size && DeskKeywords.isRomantic(other[i].text))

    private fun gap(words: List<DeskWord>, before: Int, pitch: Float): Float =
        pitch * if (words[before].spaceAfter) DeskLightsLook.SPACE else 1

    /** Lays the words out in rows and hands each its left edge (word by word) and row top. */
    private fun rows(
        units: List<Piece>,
        words: List<DeskWord>,
        width: Int,
        pitch: Float,
        right: Boolean,
        readingRoom: Float,
        put: (Piece, Float, Float, Boolean) -> Unit,
    ): Float {
        val rows = ArrayList<MutableList<Piece>>()
        var used = 0f
        for (unit in units) {
            val space = rows.lastOrNull()?.let { gap(words, it.last().index, pitch) } ?: 0f
            if (rows.isEmpty() || used + space + unit.width > width) {
                rows.add(mutableListOf(unit))
                used = unit.width
            } else {
                rows.last().add(unit)
                used += space + unit.width
            }
        }
        var y = 0f
        for (row in rows) {
            var total = 0f
            row.forEachIndexed { n, u -> total += u.width + if (n > 0) gap(words, row[n - 1].index, pitch) else 0f }
            val rtl = isRtl(words[row.first().index].text)
            val start = if (right || rtl) width - total else 0f
            var x = if (rtl) start + total else start
            row.forEachIndexed { n, u ->
                val space = if (n > 0) gap(words, row[n - 1].index, pitch) else 0f
                if (rtl) x -= space + u.width else x += space
                put(u, x, y, rtl)
                if (!rtl) x += u.width
            }
            y += pitch * DeskLightsLook.ROWS + if (row.any { it.reading != null }) readingRoom else 0f
        }
        return y
    }

    private fun build(seed: Int, line: DeskLineText, width: Int, right: Boolean, shrink: Float): DeskLightsBlock {
        val words = line.words
        val said = line.reading
        val pitch = width.toFloat() / DeskLightsLook.COLUMNS * shrink
        val columns = (width / pitch).toInt()
        val small = DeskLightsLook.READING_SIZE * scale
        val paired = said.size == words.size
        val units = words.mapIndexed { i, w ->
            val (cells, wide) = DeskLightsLook.cells(w.text, columns)
            val under = said.getOrNull(i)?.takeIf { paired && !it.text.equals(w.text, ignoreCase = true) }
                ?.let { reading(it.text, width.toFloat()) }
            Piece(i, cells, wide, under, maxOf(wide * pitch, under?.advance ?: 0f))
        }
        val cells = ArrayList<DeskWindowCell>()
        val captions = ArrayList<DeskCaption>()
        fun until(list: List<DeskWord>, i: Int) = list.getOrNull(i + 1)?.startMs ?: list[i].endMs
        var height = rows(units, words, width, pitch, right, small * 1.45f) { u, x, y, rtl ->
            val word = words[u.index]
            val red = love(words, said, u.index)
            val random = Random(seed * 997 + u.index)
            // The windows sit against the same edge as the column.
            val from = if (right || rtl) x + u.width - u.wide * pitch else x
            for ((cx, cy) in u.cells) {
                val across = (cx.toFloat() / u.wide).let { if (rtl) 1f - (cx + 1f) / u.wide else it }
                cells.add(DeskWindowCell(from + cx * pitch, y + cy * pitch, word, until(words, u.index), across, random.nextFloat(), red))
            }
            u.reading?.let {
                val at = if (right || rtl) x + u.width - it.advance else x
                captions.add(DeskCaption(it, at, y + pitch * DeskLightsLook.ROWS + small * 0.95f, word, red))
            }
        }
        // Word counts differ: one wrapped caption under the windows.
        if (!paired && said.isNotEmpty()) {
            val space = small * 0.4f
            val lines = ArrayList<MutableList<Pair<Int, TextLayout>>>()
            var used = 0f
            said.forEachIndexed { i, w ->
                val made = reading(w.text, width.toFloat())
                if (lines.isEmpty() || used + space + made.advance > width) {
                    lines.add(mutableListOf(i to made))
                    used = made.advance
                } else {
                    lines.last().add(i to made)
                    used += space + made.advance
                }
            }
            for (row in lines) {
                var x = if (right) width - (row.sumOf { it.second.advance.toDouble() }.toFloat() + space * (row.size - 1)) else 0f
                for ((i, made) in row) {
                    captions.add(DeskCaption(made, x, height + small, said[i], DeskKeywords.isRomantic(said[i].text)))
                    x += made.advance + space
                }
                height += small * 1.45f
            }
        }
        return DeskLightsBlock(cells, pitch, height, captions)
    }

    /** The cells are worked out once for each line. */
    fun block(i: Int, width: Int, right: Boolean): DeskLightsBlock = current.getOrPut(i) {
        if (current.size > 4) current.clear()
        val line = text(i)
        var shrink = 1f
        var built = build(i, line, width, right, shrink)
        while (built.height > maxHeight && shrink > 0.45f) {
            shrink *= 0.9f
            built = build(i, line, width, right, shrink)
        }
        built
    }

    /** A gone or coming line in small, dim windows. Returns the image and its text height. */
    private fun neighbour(i: Int, width: Int, right: Boolean, gone: Boolean): Pair<BufferedImage, Float> =
        neighbours.getOrPut(i * 2 + if (gone) 1 else 0) {
            if (neighbours.size > 8) neighbours.clear()
            val line = text(i)
            val words = line.words
            val pitch = width.toFloat() / DeskLightsLook.COLUMNS * DeskLightsLook.NEIGHBOUR
            val columns = (width / pitch).toInt()
            val units = words.mapIndexed { n, w ->
                val (cells, wide) = DeskLightsLook.cells(w.text, columns)
                Piece(n, cells, wide, null, wide * pitch)
            }
            val windows = ArrayList<Pair<Rectangle2D.Float, Color>>()
            val pad = ceil(30f * scale).toInt()
            val side = pitch * DeskLightsLook.NEIGHBOUR_WINDOW
            val height = rows(units, words, width, pitch, right, 0f) { u, x, y, _ ->
                val red = love(words, line.reading, u.index)
                val random = Random(i * 997 + u.index)
                for ((cx, cy) in u.cells) {
                    val dark = random.nextFloat() < 0.22f
                    val colour = if (!gone) {
                        if (red) DeskLightsLook.COMING_LOVE else DeskLightsLook.COMING
                    } else if (red) {
                        if (dark) DeskLightsLook.GONE_LOVE_DARK else DeskLightsLook.GONE_LOVE
                    } else {
                        if (dark) DeskLightsLook.GONE_DARK else DeskLightsLook.GONE
                    }
                    windows.add(Rectangle2D.Float(pad + x + cx * pitch, pad + y + cy * pitch, side, side) to colour)
                }
            }
            val image = DeskDraw.image(width + pad * 2, ceil(height).toInt() + pad * 2)
            val g = DeskDraw.graphics(image)
            // A dark edge, so dim windows still read over a bright picture.
            val shade = DeskDraw.image(image.width, image.height)
            val s = DeskDraw.graphics(shade)
            s.color = Color(8, 10, 30, 190)
            for ((r, _) in windows) s.fill(Rectangle2D.Float(r.x - 1f, r.y, r.width + 2f, r.height + 2f))
            s.dispose()
            g.drawImage(DeskDraw.blur(shade, (2f * scale).roundToInt().coerceAtLeast(1)), 0, 0, null)
            for ((r, colour) in windows) {
                g.color = colour
                g.fill(r)
            }
            g.dispose()
            image to height
        }

    fun drawCurrent(g: Graphics2D, block: DeskLightsBlock, x: Float, y: Float, alpha: Float, positionMs: Long, reduced: Boolean) {
        if (alpha <= 0.004f) return
        val copy = g.create() as Graphics2D
        copy.composite = java.awt.AlphaComposite.SrcOver.derive(alpha.coerceIn(0f, 1f))
        val side = block.pitch * DeskLightsLook.WINDOW
        val lit = block.cells.filter { DeskLightsLook.lit(positionMs, it.word.startMs, it.untilMs, it.across, reduced) }
        val shape = Rectangle2D.Float()

        if (lit.isNotEmpty()) {
            val pad = 40f * scale
            val small = DeskLightsLook.GLOW
            val wide = lit.maxOf { it.x } + side
            val tall = lit.maxOf { it.y } + side
            val glow = DeskDraw.image(ceil((wide + pad * 2) / small).toInt(), ceil((tall + pad * 2) / small).toInt())
            val s = DeskDraw.graphics(glow)
            s.scale(1.0 / small, 1.0 / small)
            for (c in lit) {
                s.color = if (c.love) DeskLightsLook.GLOW_LOVE else DeskLightsLook.GLOW_WARM
                // A little larger than the window, so the glow keeps its strength once spread.
                shape.setRect(pad + c.x - side / 2f, pad + c.y - side / 2f, side * 2f, side * 2f)
                s.fill(shape)
            }
            s.dispose()
            val soft = DeskDraw.blur(glow, (2.5f * scale).roundToInt().coerceAtLeast(1))
            DeskDraw.put(g, soft, (x - pad).toDouble(), (y - pad).toDouble(), small.toDouble(), alpha * 0.85f)
        }

        for (c in block.cells) {
            val on = DeskLightsLook.lit(positionMs, c.word.startMs, c.untilMs, c.across, reduced)
            copy.color = if (on) DeskLightsLook.colour(c.k, c.love)
            else if (c.love) DeskLightsLook.UNLIT_LOVE else DeskLightsLook.UNLIT
            shape.setRect(x + c.x, y + c.y, side, side)
            copy.fill(shape)
        }
        for (caption in block.captions) {
            val on = positionMs >= caption.word.startMs
            copy.composite = java.awt.AlphaComposite.SrcOver.derive((alpha * if (on) 1f else 0.45f).coerceIn(0f, 1f))
            copy.color = DeskColumnLook.SHADOW
            caption.layout.draw(copy, x + caption.x + 1f, y + caption.y + 2f * scale)
            copy.color = if (caption.love) DeskLightsLook.ROSE_SOFT else DeskLightsLook.CAPTION
            caption.layout.draw(copy, x + caption.x, y + caption.y)
        }
        copy.dispose()
    }

    /** Draws one pane, with the same places and moves as the column styles. */
    fun draw(
        g: Graphics2D,
        prev: Int,
        now: Int,
        next: Int,
        left: (Int) -> Int,
        width: (Int) -> Int,
        right: (Int) -> Boolean,
        middle: Float,
        tall: Int,
        t: Float,
        positionMs: Long,
        reduced: Boolean,
    ) {
        val fade = t.coerceIn(0f, 1f)
        val gap = DeskColumnLook.GAP * scale
        val block = if (now >= 0) block(now, width(now), right(now)) else null
        val half = (block?.height ?: 0f) / 2f
        val top = middle - half
        val bottom = middle + half

        fun put(i: Int, gone: Boolean) {
            if (i < 0) return
            val (image, height) = neighbour(i, width(i), right(i), gone)
            val pad = (image.width - width(i)) / 2f
            // Beside a very long line the small one shrinks to what is left of the screen.
            val room = if (gone) top - gap else tall - bottom - gap
            val fit = (room / height).coerceIn(0f, 1f)
            if (fit < 0.4f) return
            val rest = if (gone) top - gap - height * fit else bottom + gap
            val from = if (gone) middle - height / 2f else rest + 30f * scale
            val y = from + (rest - from) * t
            val size = fit * if (gone) 1f + 0.5f * (1f - fade) else 1f
            val alpha = if (gone) 1f + (0.8f - 1f) * fade else 0.9f * fade
            val anchor = if (right(i)) left(i) + width(i) + pad * size else left(i) - pad * size
            val x = if (right(i)) anchor - image.width * size else anchor
            DeskDraw.put(g, image, x.toDouble(), (y - pad * size).toDouble(), size.toDouble(), alpha)
        }

        put(prev, true)
        put(next, false)
        if (block != null) drawCurrent(g, block, left(now).toFloat(), top + 40f * scale * (1f - t), fade, positionMs, reduced)
    }
}
