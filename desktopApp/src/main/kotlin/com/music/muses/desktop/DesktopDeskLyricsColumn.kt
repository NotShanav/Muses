package com.music.muses.desktop

import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.font.FontRenderContext
import java.awt.font.TextLayout
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Soft focus and Magazine: word by word drawing, with the reading under its
 * own word, one faint line that has gone and one that is coming.
 * Sizes are for a 1919 px wide screen and are multiplied by the screen's scale.
 */

/** The newer styles share a 30 % column; all but the first two draw it themselves. */
internal val DeskStyle.isColumn: Boolean
    get() = this == DeskStyle.FOCUS || this == DeskStyle.MAGAZINE || this == DeskStyle.TEXTS || this == DeskStyle.WINDOWS || isComic

/** One line's words: what is shown, and the reading for it (empty when off). */
internal class DeskLineText(val words: List<DeskWord>, val reading: List<DeskWord>)

internal object DeskColumnLook {
    const val FOCUS_SIZE = 96f // 5 % of the width
    const val MAGAZINE_SIZE = 71f // 3.7 %, down from the mock-up's 4.4 %
    const val MAGAZINE_BIG = 1.6f // down from 1.75
    const val NEIGHBOUR_SIZE = 44f // 2.3 %
    const val READING_SIZE = 27f // 1.4 %
    const val GAP = 30f

    const val FOCUS_UNSUNG = 0.25f
    const val MAGAZINE_UNSUNG = 0.14f
    const val KEYWORD_UNSUNG = 0.45f
    const val GONE_ALPHA = 0.34f
    const val COMING_ALPHA = 0.46f
    const val RISE_MS = 350f

    val PEACH = Color(255, 214, 190)
    val ROSE = Color(0xFF, 0x4D, 0x6A)
    val SHADOW = Color(8, 10, 30)

    fun size(style: DeskStyle): Float = if (style == DeskStyle.FOCUS) FOCUS_SIZE else MAGAZINE_SIZE

    /** The word Magazine blows up: the longest, the later one on a tie; -1 if all are single characters. */
    fun bigWord(words: List<String>): Int {
        var best = -1
        var length = 1
        words.forEachIndexed { i, w ->
            val n = w.count { it.isLetterOrDigit() }
            if (n >= length && n > 1) {
                best = i
                length = n
            }
        }
        return best
    }

    /** 0..1 of Soft focus coming sharp: the first 55 % of the word's time. */
    fun sharpness(positionMs: Long, startMs: Long, untilMs: Long): Float =
        ((positionMs - startMs) / ((untilMs - startMs).coerceAtLeast(200L) * 0.55f)).coerceIn(0f, 1f)

    fun easeOut(x: Float): Float {
        val u = 1f - x.coerceIn(0f, 1f)
        return 1f - u * u * u
    }
}

/** A word rendered once, with its soft copies made when first needed. */
private class Glyph(layout: TextLayout, val size: Float, color: Color) {
    val pad = ceil(size * 0.45f).toInt()
    val width = layout.advance
    private val image = DeskDraw.image(ceil(width).toInt() + pad * 2, ceil(size * 1.5f).toInt() + pad * 2)
    private val soft = HashMap<Int, BufferedImage>()
    val baseline = pad + size

    init {
        val g = DeskDraw.graphics(image)
        g.color = color
        layout.draw(g, pad.toFloat(), baseline)
        g.dispose()
    }

    private fun tinted(color: Color): BufferedImage {
        val out = DeskDraw.image(image.width, image.height)
        val g = DeskDraw.graphics(out)
        g.drawImage(image, 0, 0, null)
        g.composite = java.awt.AlphaComposite.SrcIn
        g.color = color
        g.fillRect(0, 0, out.width, out.height)
        g.dispose()
        return out
    }

    private val shadow by lazy { DeskDraw.blur(tinted(DeskColumnLook.SHADOW), (size * 0.07f).roundToInt().coerceAtLeast(2)) }
    private val glow by lazy { DeskDraw.blur(tinted(DeskColumnLook.PEACH), (size * 0.12f).roundToInt().coerceAtLeast(3)) }

    /** [blur] is 0 (sharp) to [LEVELS]. */
    private fun body(blur: Int): BufferedImage =
        if (blur <= 0) image
        else soft.getOrPut(blur) { DeskDraw.blur(image, (size * 0.075f * blur / LEVELS).roundToInt().coerceAtLeast(1)) }

    /** Draws with the text's left edge at [x] and baseline at [y]. */
    fun draw(g: Graphics2D, x: Float, y: Float, alpha: Float, blur: Int = 0, glowing: Float = 0f) {
        val left = (x - pad).toDouble()
        val top = (y - baseline).toDouble()
        DeskDraw.put(g, shadow, left, top + size * 0.04, 1.0, alpha * 0.8f)
        if (glowing > 0f) DeskDraw.put(g, glow, left, top, 1.0, alpha * glowing * 0.6f)
        DeskDraw.put(g, body(blur), left, top, 1.0, alpha)
    }

    companion object {
        const val LEVELS = 5
    }
}

/** A word in place. [index] is its number in the line; [untilMs] is when the next word starts. */
private class Placed(
    val glyph: Glyph,
    val x: Float,
    val y: Float,
    val word: DeskWord,
    val untilMs: Long,
    val romantic: Boolean,
)

private class Current(val words: List<Placed>, val readings: List<Placed>, val height: Float)

internal class DeskColumn(
    private val style: DeskStyle,
    private val scale: Float,
    private val maxHeight: Float,
    private val text: (Int) -> DeskLineText,
) {
    private val frc = FontRenderContext(null, true, true)
    private val current = HashMap<Int, Current>()
    private val neighbours = HashMap<Int, Pair<BufferedImage, Float>>()

    private class Unit(
        val index: Int,
        val main: TextLayout,
        val mainSize: Float,
        val reading: TextLayout?,
        val big: Boolean,
    ) {
        val width = maxOf(main.advance, reading?.advance ?: 0f)
    }

    private fun layout(shown: String, face: Font, size: Float): TextLayout =
        TextLayout(shown, DeskFonts.fit(face, shown, size), frc)

    /** Never wider than [width]: a long word is set smaller. */
    private fun sized(shown: String, face: Font, size: Float, width: Int): Pair<TextLayout, Float> {
        val probe = layout(shown, face, size)
        if (probe.advance <= width) return probe to size
        val smaller = size * width / probe.advance
        return layout(shown, face, smaller) to smaller
    }

    private fun isRtl(s: String): Boolean = s.any { it in '\u0590'..'\u08FF' }

    /** Greedy rows. A big unit has a row to itself. */
    private fun rows(units: List<Unit>, words: List<DeskWord>, width: Int, space: Float): List<List<Unit>> {
        val rows = ArrayList<MutableList<Unit>>()
        var used = 0f
        for (unit in units) {
            val last = rows.lastOrNull()?.lastOrNull()
            val gap = if (last != null && words[last.index].spaceAfter) space else 0f
            if (last == null || unit.big || last.big || used + gap + unit.width > width) {
                rows.add(mutableListOf(unit))
                used = unit.width
            } else {
                rows.last().add(unit)
                used += gap + unit.width
            }
        }
        return rows
    }

    private fun build(line: DeskLineText, width: Int, right: Boolean, shrink: Float): Current {
        val words = line.words
        val reading = line.reading
        val base = DeskColumnLook.size(style) * scale * shrink
        val readingSize = DeskColumnLook.READING_SIZE * scale
        val paired = reading.size == words.size
        val bigAt = if (style == DeskStyle.MAGAZINE) DeskColumnLook.bigWord(words.map { it.text }) else -1
        val face = DeskFonts.serifItalic
        val units = words.mapIndexed { i, w ->
            val big = i == bigAt
            val shown = if (big) w.text.uppercase(java.util.Locale.getDefault()) else w.text
            val (main, size) = sized(shown, if (big) DeskFonts.grotesque else face, if (big) base * DeskColumnLook.MAGAZINE_BIG else base, width)
            val said = reading.getOrNull(i)?.takeIf { paired && !it.text.equals(w.text, ignoreCase = true) }
            Unit(i, main, size, said?.let { sized(it.text, DeskFonts.medium, readingSize, width).first }, big)
        }
        val placed = ArrayList<Placed>()
        val under = ArrayList<Placed>()
        val space = base * 0.28f
        var y = 0f
        fun until(list: List<DeskWord>, i: Int) = list.getOrNull(i + 1)?.startMs ?: list[i].endMs
        for (row in rows(units, words, width, space)) {
            val tallest = row.maxOf { it.mainSize }
            val baseline = y + tallest * 0.92f
            val hasReading = row.any { it.reading != null }
            var total = 0f
            row.forEachIndexed { i, u -> total += u.width + if (i > 0 && words[row[i - 1].index].spaceAfter) space else 0f }
            val rtl = isRtl(words[row.first().index].text)
            val start = if (right || rtl) width - total else 0f
            var x = if (rtl) start + total else start
            row.forEachIndexed { i, u ->
                val gap = if (i > 0 && words[row[i - 1].index].spaceAfter) space else 0f
                if (rtl) x -= gap + u.width else x += gap
                val word = words[u.index]
                val romantic = style == DeskStyle.MAGAZINE &&
                    (DeskKeywords.isRomantic(word.text) || (paired && DeskKeywords.isRomantic(reading[u.index].text)))
                val color = if (romantic) DeskColumnLook.ROSE else Color.WHITE
                val glyph = Glyph(u.main, u.mainSize, color)
                placed.add(Placed(glyph, x + if (right) u.width - glyph.width else 0f, baseline, word, until(words, u.index), romantic))
                u.reading?.let {
                    val small = Glyph(it, readingSize, color)
                    under.add(Placed(small, x + if (right) u.width - small.width else 0f, baseline + readingSize * 1.35f, word, until(words, u.index), romantic))
                }
                if (!rtl) x += u.width
            }
            y = baseline + tallest * 0.28f + if (hasReading) readingSize * 1.5f else 0f
        }
        // Word counts differ, so the reading cannot sit word by word: one wrapped line underneath.
        if (!paired && reading.isNotEmpty()) {
            val small = reading.mapIndexed { i, w -> Unit(i, sized(w.text, DeskFonts.medium, readingSize, width).first, readingSize, null, false) }
            val gap = readingSize * 0.3f
            y += readingSize * 0.3f
            for (row in rows(small, reading, width, gap)) {
                var total = 0f
                row.forEachIndexed { i, u -> total += u.width + if (i > 0) gap else 0f }
                var x = if (right) width - total else 0f
                for (u in row) {
                    val w = reading[u.index]
                    val romantic = style == DeskStyle.MAGAZINE && DeskKeywords.isRomantic(w.text)
                    val glyph = Glyph(u.main, readingSize, if (romantic) DeskColumnLook.ROSE else Color.WHITE)
                    under.add(Placed(glyph, x, y + readingSize, w, until(reading, u.index), romantic))
                    x += u.width + gap
                }
                y += readingSize * 1.4f
            }
        }
        return Current(placed, under, y)
    }

    private fun currentBlock(i: Int, width: Int, right: Boolean): Current = current.getOrPut(i) {
        if (current.size > 4) current.clear()
        val line = text(i)
        var shrink = 1f
        var built = build(line, width, right, shrink)
        while (built.height > maxHeight && shrink > 0.45f) {
            shrink *= 0.9f
            built = build(line, width, right, shrink)
        }
        built
    }

    /** A gone or coming line: small, one face, no big word. Returns the image and its text height. */
    private fun neighbour(i: Int, width: Int, right: Boolean, gone: Boolean): Pair<BufferedImage, Float> =
        neighbours.getOrPut(i * 2 + if (gone) 1 else 0) {
            if (neighbours.size > 8) neighbours.clear()
            val words = text(i).words
            val size = DeskColumnLook.NEIGHBOUR_SIZE * scale
            val units = words.mapIndexed { n, w -> sized(w.text, DeskFonts.serifItalic, size, width).let { Unit(n, it.first, it.second, null, false) } }
            val space = size * 0.28f
            val rows = rows(units, words, width, space)
            val height = rows.size * size * 1.2f
            val pad = ceil(size).toInt()
            val image = DeskDraw.image(width + pad * 2, ceil(height).toInt() + pad * 2)
            val g = DeskDraw.graphics(image)
            var y = pad + size * 0.92f
            for (row in rows) {
                var total = 0f
                row.forEachIndexed { n, u -> total += u.width + if (n > 0 && words[row[n - 1].index].spaceAfter) space else 0f }
                val rtl = isRtl(words[row.first().index].text)
                val start = pad + if (right || rtl) width - total else 0f
                var x = if (rtl) start + total else start
                row.forEachIndexed { n, u ->
                    val gap = if (n > 0 && words[row[n - 1].index].spaceAfter) space else 0f
                    if (rtl) x -= gap + u.width else x += gap
                    g.color = DeskColumnLook.SHADOW
                    u.main.draw(g, x + 1f, y + 2f * scale)
                    g.color = if (style == DeskStyle.MAGAZINE && DeskKeywords.isRomantic(words[u.index].text)) DeskColumnLook.ROSE else Color.WHITE
                    u.main.draw(g, x, y)
                    if (!rtl) x += u.width
                }
                y += size * 1.2f
            }
            g.dispose()
            // Soft focus keeps both neighbours out of focus, the gone one more.
            val radius = if (style != DeskStyle.FOCUS) 0 else (size * if (gone) 0.045f else 0.025f).roundToInt()
            (if (radius > 0) DeskDraw.blur(image, radius) else image) to height
        }

    private fun drawCurrent(g: Graphics2D, block: Current, x: Float, y: Float, alpha: Float, positionMs: Long, reduced: Boolean) {
        for (p in block.words) {
            val started = positionMs >= p.word.startMs
            val unsung = if (p.romantic) DeskColumnLook.KEYWORD_UNSUNG
            else if (style == DeskStyle.FOCUS) DeskColumnLook.FOCUS_UNSUNG else DeskColumnLook.MAGAZINE_UNSUNG
            if (style == DeskStyle.FOCUS) {
                val q = if (!started) 0f else if (reduced) 1f else DeskColumnLook.sharpness(positionMs, p.word.startMs, p.untilMs)
                val blur = if (reduced) 0 else ((1f - q) * Glyph.LEVELS).roundToInt()
                p.glyph.draw(g, x + p.x, y + p.y, alpha * (unsung + (1f - unsung) * q), blur, q)
            } else {
                val q = if (!started) 0f else if (reduced) 1f
                else DeskColumnLook.easeOut((positionMs - p.word.startMs) / DeskColumnLook.RISE_MS)
                val drop = if (reduced) 0f else p.glyph.size * 0.18f * (1f - q)
                p.glyph.draw(g, x + p.x, y + p.y + drop, alpha * (unsung + (1f - unsung) * q))
            }
        }
        for (p in block.readings) {
            val on = positionMs >= p.word.startMs
            p.glyph.draw(g, x + p.x, y + p.y, alpha * if (on) 1f else 0.5f)
        }
    }

    /**
     * Draws one pane. [prev], [now] and [next] are line numbers, -1 when this pane does not show
     * them. [left] and [width] are the text column in the pane, [middle] its vertical centre.
     * [t] is the eased move into [now]; it may overshoot.
     */
    fun draw(
        g: Graphics2D,
        prev: Int,
        now: Int,
        next: Int,
        left: (Int) -> Int,
        width: (Int) -> Int,
        right: (Int) -> Boolean,
        middle: Float,
        t: Float,
        positionMs: Long,
        reduced: Boolean,
    ) {
        val fade = t.coerceIn(0f, 1f)
        val gap = DeskColumnLook.GAP * scale
        val block = if (now >= 0) currentBlock(now, width(now), right(now)) else null
        val half = (block?.height ?: 0f) / 2f
        val top = middle - half
        val bottom = middle + half

        fun put(i: Int, gone: Boolean) {
            if (i < 0) return
            val (image, height) = neighbour(i, width(i), right(i), gone)
            val pad = (image.width - width(i)) / 2f
            val rest = if (gone) top - gap - height else bottom + gap
            // The gone line shrinks out of where it was sung; the coming one drifts up into place.
            val from = if (gone) middle - height / 2f else rest + 30f * scale
            val y = from + (rest - from) * t
            val size = if (gone) 1f + 0.5f * (1f - fade) else 1f
            val alpha = if (gone) 0.8f + (DeskColumnLook.GONE_ALPHA - 0.8f) * fade else DeskColumnLook.COMING_ALPHA * fade
            val anchor = if (right(i)) left(i) + width(i) + pad * size else left(i) - pad * size
            val x = if (right(i)) anchor - image.width * size else anchor
            DeskDraw.put(g, image, x.toDouble(), (y - pad * size).toDouble(), size.toDouble(), alpha)
        }

        put(prev, true)
        put(next, false)
        if (block != null) drawCurrent(g, block, left(now).toFloat(), top + 40f * scale * (1f - t), fade, positionMs, reduced)
    }
}
