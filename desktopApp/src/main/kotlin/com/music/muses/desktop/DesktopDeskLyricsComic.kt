package com.music.muses.desktop

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.Shape
import java.awt.TexturePaint
import java.awt.font.FontRenderContext
import java.awt.font.TextLayout
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Comic bubbles, Animated text bubbles and Verse captions, ported from the comic lyrics lab.
 * Words, timing and readings arrive ready from the scene; nothing here changes them.
 */

internal val DeskStyle.isComic: Boolean
    get() = this == DeskStyle.COMIC || this == DeskStyle.BUBBLES || this == DeskStyle.VERSE

internal enum class DeskTalk { TALK, SHOUT, THOUGHT }

internal enum class DeskVerse { STACK, GLITCH, MISPRINT, RANSOM, BANNER, SPLAT, SFX, STACKED, SCATTER }

internal class DeskVersePlan(
    val kind: DeskVerse,
    val zone: Int,
    val palette: Int,
    val size: Float,
    val tilt: Float,
    val seed: Int,
)

internal object DeskComicLook {
    const val UNSUNG = 0.18f
    const val POP_MS = 350f

    /** Where Verse captions land in Alternate, as fractions of the screen. */
    val ZONES = listOf(
        0.2f to 0.24f, 0.8f to 0.24f, 0.18f to 0.52f, 0.82f to 0.48f, 0.27f to 0.76f, 0.72f to 0.74f,
        0.5f to 0.77f, 0.5f to 0.22f, 0.34f to 0.14f, 0.66f to 0.86f, 0.14f to 0.8f, 0.86f to 0.2f,
    )

    /** How often the drawing changes, in milliseconds; 0 draws every frame. */
    fun stepMs(style: DeskStyle): Long = if (style == DeskStyle.BUBBLES || style == DeskStyle.VERSE) 91L else 0L

    /** Which of the three hand-drawn wobbles to use. */
    fun boil(style: DeskStyle, positionMs: Long, reduced: Boolean): Int {
        if (reduced) return 0
        val step = if (style == DeskStyle.COMIC) 143L else 91L
        return Math.floorMod(positionMs / step, 3L).toInt()
    }

    fun talk(text: String, longestMs: Long): DeskTalk {
        val t = text.trim()
        return when {
            t.endsWith("...") || t.endsWith("…") || t.startsWith("(") -> DeskTalk.THOUGHT
            longestMs >= 1_500L -> DeskTalk.SHOUT
            else -> DeskTalk.TALK
        }
    }

    private val SYLLABLE = Regex("[^aeiouy]*[aeiouy]+(?:[^aeiouy]+$|[^aeiouy](?=[^aeiouy]))?", RegexOption.IGNORE_CASE)

    /**
     * The pieces of [word] that move on their own, as character ranges. Scripts that join or
     * stack their letters (Devanagari, Arabic, CJK and so on) always move as one whole word.
     */
    fun units(word: String): List<IntRange> {
        if (word.any { it.code >= 0x0590 && it !in '\u2000'..'\u206F' }) return listOf(word.indices)
        val out = ArrayList<IntRange>()
        for (i in word.indices) {
            val mark = Character.getType(word[i]) == Character.NON_SPACING_MARK.toInt()
            if (mark && out.isNotEmpty()) out[out.lastIndex] = out.last().first..i else out.add(i..i)
        }
        return out
    }

    /** Character ranges that bounce together. Letters no rule claims join the piece beside them. */
    fun syllables(word: String): List<IntRange> {
        val found = SYLLABLE.findAll(word).map { it.range.first }.toList()
        if (found.size < 2) return listOf(word.indices)
        val starts = listOf(0) + found.drop(1)
        return starts.mapIndexed { i, a -> a until (starts.getOrNull(i + 1) ?: word.length) }
    }

    /** -1..1, the same for the same [n]. */
    fun rnd(n: Int): Float {
        val x = abs(sin(n * 12.9898) * 43758.5453)
        return ((x - floor(x)) * 2.0 - 1.0).toFloat()
    }

    /**
     * One plan per line, made in order so that a kind, zone or palette does not repeat straight
     * away. Seeded, so a rebuild (a resize, a new pane) gives the same page again.
     */
    fun plans(wordCounts: List<Int>): List<DeskVersePlan> {
        val random = Random(wordCounts.size * 31 + 7)
        val out = ArrayList<DeskVersePlan>(wordCounts.size)
        for ((i, n) in wordCounts.withIndex()) {
            val kinds = buildList {
                add(DeskVerse.STACK); add(DeskVerse.GLITCH); add(DeskVerse.MISPRINT); add(DeskVerse.RANSOM)
                if (n <= 4) { add(DeskVerse.BANNER); add(DeskVerse.SPLAT) }
                if (n <= 3) add(DeskVerse.SFX)
                if (n <= 5) add(DeskVerse.STACKED)
                if (n >= 3) add(DeskVerse.SCATTER)
            }
            val recent = (1..3).mapNotNull { out.getOrNull(i - it) }
            val kind = kinds.filter { k -> recent.none { it.kind == k } }.ifEmpty { kinds }.random(random)
            val zone = ZONES.indices.filter { z -> recent.take(2).none { it.zone == z } }.random(random)
            val palette = (0..5).filter { it != recent.firstOrNull()?.palette }.random(random)
            out.add(
                DeskVersePlan(
                    kind, zone, palette,
                    0.94f + random.nextFloat() * 0.12f, random.nextFloat() * 0.12f - 0.06f, random.nextInt(99),
                ),
            )
        }
        return out
    }
}

private val INK = Color(0x0D, 0x0A, 0x0C)
private val EDGE = Color(0x11, 0x11, 0x11)

private fun hex(rgb: Int) = Color(rgb)

/** Plate, under-plate, over-plate, ink. */
private val PALETTES = listOf(
    listOf(hex(0xFFE14A), hex(0xFF1F8F), hex(0x19E68C), hex(0x111111)),
    listOf(hex(0xFFF4D6), hex(0x21C7FF), hex(0xFF4B2B), hex(0x111111)),
    listOf(hex(0xFF2D8A), hex(0x21C7FF), hex(0xFFE14A), hex(0xFFFFFF)),
    listOf(hex(0x39E6D0), hex(0x6A2CFF), hex(0xFF3D7F), hex(0x111111)),
    listOf(hex(0xFF4B2B), hex(0x111111), hex(0xFFE14A), hex(0xFFFFFF)),
    listOf(hex(0x8CFF3A), hex(0x7A1FD1), hex(0xFF2D8A), hex(0x111111)),
)

private object ComicFonts {
    private fun load(file: String, fallback: Int): Font = runCatching {
        checkNotNull(ComicFonts::class.java.getResourceAsStream("/desklyrics/$file")).use { Font.createFont(Font.TRUETYPE_FONT, it) }
    }.getOrElse { Font(Font.SANS_SERIF, fallback, 1) }

    val comic by lazy { load("comicneue-bold.ttf", Font.BOLD) }
    val comicItalic by lazy { load("comicneue-bolditalic.ttf", Font.BOLD or Font.ITALIC) }
    val bangers by lazy { load("bangers.ttf", Font.BOLD) }
    val georgia by lazy { Font("Georgia", Font.BOLD, 1) }
}

/** One letter (or whole word): [from] until [to] are its characters in the shown word. */
private class Letter(val layout: TextLayout, val from: Int, val to: Int) {
    val width = layout.advance
    val outline: Shape by lazy { layout.getOutline(null) }
}

private class ComicWord(
    val word: DeskWord,
    val n: Int,
    val letters: List<Letter>,
    val syllables: List<IntRange>,
    val length: Int,
    val reading: Boolean,
) {
    val width = letters.fold(0f) { sum, l -> sum + l.width }
}

private class ComicRow(val words: List<ComicWord>, val width: Float, val height: Float, val spaceBefore: List<Float>) {
    var x = 0f // middle
    var y = 0f // middle
}

private class Lobe(val rows: List<ComicRow>, val w: Float, val h: Float) {
    var x = 0f
    var y = 0f
}

private class Built(
    val rows: List<ComicRow>,
    val lobes: List<Lobe>,
    val w: Float,
    val h: Float,
    val size: Float,
    val pad: Float,
    val z: Float,
    val mine: Boolean,
    val talk: DeskTalk,
    val plan: DeskVersePlan?,
    val index: Int,
)

/** A finished picture of a block, and its drop shadow at a quarter size. */
private class Picture(val image: BufferedImage, val shadow: BufferedImage?)

internal class DeskComic(
    private val style: DeskStyle,
    /** Screen scale times this side's resize. */
    private val scale: Float,
    private val zoom: Float,
    private val screen: DeskScreen,
    private val config: DeskConfig,
    private val lines: Int,
    private val isGap: (Int) -> Boolean,
    private val startMs: (Int) -> Long,
    private val text: (Int) -> DeskLineText,
    /** Every other sung line: blue, and on the right in Alternate. */
    private val mine: (Int) -> Boolean,
    private val column: (Boolean) -> Pair<Int, Int>,
) {
    private val frc = FontRenderContext(null, true, true)
    private val built = HashMap<Int, Built>()
    private val still = HashMap<Pair<Int, Int>, Picture>()
    private var live: Pair<List<Long>, Picture>? = null
    private val tiles = HashMap<Int, TexturePaint>()
    private val plans by lazy { DeskComicLook.plans(List(lines) { if (isGap(it)) 0 else text(it).words.size }) }

    private val alternate = config.side == DeskSide.ALTERNATE
    private val verse = style == DeskStyle.VERSE

    // ---- layout ----

    private fun face(word: DeskWord, n: Int, big: Boolean, size: Float, plan: DeskVersePlan?, shown: String): Font {
        val (font, px) = when {
            style == DeskStyle.BUBBLES -> DeskFonts.bold to size
            style == DeskStyle.COMIC -> if (big) ComicFonts.comicItalic to size * 1.15f else ComicFonts.comic to size
            else -> when (plan?.kind) {
                DeskVerse.SFX, DeskVerse.BANNER, DeskVerse.STACKED, DeskVerse.SPLAT -> ComicFonts.bangers to size
                DeskVerse.MISPRINT -> DeskFonts.bold.deriveFont(Font.ITALIC) to size
                DeskVerse.RANSOM -> when (n % 3) {
                    0 -> ComicFonts.bangers to size * 1.3f
                    1 -> ComicFonts.georgia to size
                    else -> ComicFonts.comic to size
                }
                else -> ComicFonts.comicItalic to if (big) size * 1.2f else size
            }
        }
        return DeskFonts.fit(font, shown, px)
    }

    private fun word(word: DeskWord, n: Int, big: Boolean, size: Float, plan: DeskVersePlan?, reading: Boolean): ComicWord {
        val shown = word.text.uppercase()
        val font = face(word, n, big, size, plan, shown)
        val units = if (reading) listOf(shown.indices) else DeskComicLook.units(shown)
        val letters = units.map { r -> Letter(TextLayout(shown.substring(r), font, frc), r.first, r.last + 1) }
        return ComicWord(word, n, letters, DeskComicLook.syllables(shown), shown.length, reading)
    }

    private fun wrap(words: List<ComicWord>, gap: Float, max: Float, per: Int, height: Float): List<ComicRow> {
        val rows = ArrayList<ComicRow>()
        var row = ArrayList<ComicWord>()
        var spaces = ArrayList<Float>()
        var used = 0f
        fun close() {
            if (row.isNotEmpty()) rows.add(ComicRow(row, used, height, spaces))
            row = ArrayList(); spaces = ArrayList(); used = 0f
        }
        for (w in words) {
            val space = if (row.isNotEmpty() && row.last().word.spaceAfter) gap else 0f
            if (row.isNotEmpty() && (used + space + w.width > max || row.size >= per)) close()
            val before = if (row.isEmpty()) 0f else space
            row.add(w)
            spaces.add(before)
            used += before + w.width
        }
        close()
        return rows
    }

    private fun block(i: Int): Built = built.getOrPut(i) {
        if (built.size > 12) {
            built.clear()
            still.clear()
        }
        val line = text(i)
        val plan = if (verse) plans[i] else null
        val kind = plan?.kind
        val base = when (style) {
            DeskStyle.COMIC -> 40f
            DeskStyle.BUBBLES -> 36.5f
            else -> 54f * plan!!.size * when (kind) {
                DeskVerse.BANNER -> 1.15f
                DeskVerse.SFX -> 1.6f
                DeskVerse.STACKED -> 1.4f
                DeskVerse.SPLAT -> 1.3f
                DeskVerse.MISPRINT -> 1.25f
                else -> 1f
            }
        }
        var s = base * scale
        val longest = line.words.maxByOrNull { it.endMs - it.startMs }
        val talk = DeskComicLook.talk(line.words.joinToString(" ") { it.text }, longest?.let { it.endMs - it.startMs } ?: 0L)
        val chunk = kind == DeskVerse.SCATTER || kind == DeskVerse.STACK
        val widest = column(onRight(i)).second.toFloat()
        var main = line.words.mapIndexed { n, w -> word(w, n, w === longest, s, plan, false) }
        // A single very long word is set smaller, never cut.
        val longWord = main.maxOfOrNull { it.width } ?: 0f
        if (longWord > widest) {
            s *= widest / longWord
            main = line.words.mapIndexed { n, w -> word(w, n, w === longest, s, plan, false) }
        }
        val gap = s * if (kind == DeskVerse.RANSOM) 0.6f else 0.3f
        val total = main.sumOf { (it.width + gap).toDouble() }.toFloat()
        val square = sqrt(total * s * if (kind == DeskVerse.BANNER) 9f else 3.6f)
        val max = maxOf(main.maxOfOrNull { it.width } ?: 0f, minOf(total, square, widest)) + 1f
        val per = if (kind == DeskVerse.STACKED) 1 else if (chunk) 2 else 99
        val tall = s * when {
            chunk -> 1.8f
            kind == DeskVerse.STACKED -> 0.95f
            kind == DeskVerse.RANSOM -> 1.5f
            else -> 1.18f
        }
        val top = wrap(main, gap, max, per, tall)
        val said = line.reading.mapIndexed { n, w -> word(w, n, false, s * 0.55f, null, true) }
        val under = if (said.isEmpty()) emptyList() else wrap(said, s * 0.18f, maxOf(max, minOf(widest, s * 6f)), 99, s * 0.72f)
        val rows = top + under
        val stagger = if (chunk) s * 1.6f else 0f
        val textHeight = rows.fold(0f) { sum, r -> sum + r.height }
        var w = (rows.maxOfOrNull { it.width } ?: 0f) + s * 1.6f + stagger
        var h = textHeight + s * 1.1f
        var lobes = emptyList<Lobe>()
        if (style == DeskStyle.COMIC) {
            val cut = if (talk == DeskTalk.TALK && rows.size > 1 && under.isEmpty()) (rows.size + 1) / 2 else rows.size
            lobes = listOf(rows.take(cut), rows.drop(cut)).filter { it.isNotEmpty() }.map { part ->
                Lobe(
                    part,
                    part.maxOf { it.width } * 1.3f + s * 1.7f,
                    part.fold(0f) { sum, r -> sum + r.height } * 1.35f + s * 1.3f,
                )
            }
            if (lobes.isEmpty()) lobes = listOf(Lobe(emptyList(), s * 3f, s * 2f))
            w = lobes.maxOf { it.w } + if (lobes.size > 1) s * 2f else 0f
            if (lobes.size > 1) {
                lobes[1].x = w - lobes[1].w
                lobes[1].y = lobes[0].h - s * 0.4f
            }
            h = lobes.last().y + lobes.last().h
            for (lobe in lobes) {
                var y = lobe.y + (lobe.h - lobe.rows.fold(0f) { sum, r -> sum + r.height }) / 2f
                for (row in lobe.rows) {
                    row.x = lobe.x + lobe.w / 2f
                    row.y = y + row.height / 2f
                    y += row.height
                }
            }
        } else {
            var y = h / 2f - textHeight / 2f
            rows.forEachIndexed { n, row ->
                row.x = w / 2f + if (chunk) (if (n % 2 == 1) 0.5f else -0.5f) * stagger else 0f
                row.y = y + row.height / 2f
                y += row.height
            }
        }
        val spread = if (talk == DeskTalk.SHOUT && style == DeskStyle.COMIC || kind == DeskVerse.SFX || kind == DeskVerse.SPLAT) 0.22f else 0f
        val pad = ceil(s * 2f + maxOf(w, h) * spread)
        val tallest = screen.height * 0.34f * zoom.coerceAtMost(2f)
        val fit = minOf(1f, tallest / h, widest * (if (verse) 1.2f else 1f) / w)
        Built(rows, lobes, w, h, s, pad, fit, mine(i), talk, plan, i)
    }

    private fun onRight(i: Int): Boolean = when {
        config.side == DeskSide.LEFT -> false
        config.side == DeskSide.RIGHT -> true
        verse -> DeskComicLook.ZONES[plans[i].zone].first > 0.5f
        else -> mine(i)
    }

    // ---- painting a block ----

    private fun Graphics2D.alpha(a: Float) {
        composite = AlphaComposite.SrcOver.derive(a.coerceIn(0f, 1f))
    }

    private fun line(g: Graphics2D, width: Float, dash: FloatArray? = null) {
        g.stroke = if (dash == null) BasicStroke(width.coerceAtLeast(0.5f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
        else BasicStroke(width.coerceAtLeast(0.5f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, dash, 0f)
    }

    private fun halftone(size: Float): TexturePaint {
        val n = maxOf(4, (size * 0.22f).roundToInt())
        return tiles.getOrPut(n) {
            val tile = DeskDraw.image(n, n)
            val g = DeskDraw.graphics(tile)
            g.color = Color(0, 0, 0, 0x44)
            g.fill(Ellipse2D.Float(n * 0.22f, n * 0.22f, n * 0.56f, n * 0.56f))
            g.dispose()
            TexturePaint(tile, Rectangle(0, 0, n, n))
        }
    }

    private fun polygon(points: List<Pair<Float, Float>>): Path2D.Float = Path2D.Float().apply {
        points.forEachIndexed { k, (x, y) -> if (k == 0) moveTo(x, y) else lineTo(x, y) }
        closePath()
    }

    private fun quad(g: Graphics2D, colour: Color, x: Float, y: Float, w: Float, h: Float, skew: Float = 0f) {
        g.color = colour
        g.fill(polygon(listOf(x + skew to y, x + w + skew to y, x + w - skew to y + h, x - skew to y + h)))
    }

    /** The offset colour plates behind a caption. */
    private fun plate(g: Graphics2D, pal: List<Color>, x: Float, y: Float, w: Float, h: Float, s: Float, dashed: Boolean) {
        quad(g, pal[1], x - 0.22f * s, y + 0.22f * s, w, h)
        quad(g, pal[2], x + 0.22f * s, y - 0.22f * s, w, h)
        quad(g, pal[0], x, y, w, h)
        g.color = Color(0, 0, 0, 0x22)
        var a = x
        while (a < x + w) {
            var b = 0f
            while (b < h) {
                val r = s * 0.08f * b / h
                g.fill(Ellipse2D.Float(a - r, y + b - r, r * 2f, r * 2f))
                b += s * 0.22f
            }
            a += s * 0.22f
        }
        g.color = EDGE
        line(g, s * 0.08f, if (dashed) floatArrayOf(maxOf(1f, s * 0.05f), s * 0.2f) else null)
        g.draw(Rectangle2D.Float(x, y, w, h))
    }

    private fun comicBody(g: Graphics2D, b: Built, v: Int) {
        val s = b.size
        val side = if (b.mine) 1f else -1f
        val last = b.lobes.last()
        val bx = last.x + last.w / 2f + side * last.w * 0.18f
        val by = last.y + last.h
        fun shape(o: Lobe, grow: Float = 1f): Path2D.Float {
            val n = if (b.talk == DeskTalk.SHOUT) 32 else 72
            return polygon(
                (0 until n).map { k ->
                    val a = k / n.toFloat() * 6.283f
                    val m = grow * when (b.talk) {
                        DeskTalk.SHOUT -> if (k % 2 == 1) 1f else 1.25f + DeskComicLook.rnd(k + b.index) * 0.12f
                        DeskTalk.THOUGHT -> 0.96f + 0.12f * abs(sin(a * 6f))
                        else -> 1f
                    }
                    (o.x + o.w / 2f + cos(a) * o.w / 2f * m + DeskComicLook.rnd(k + v * 51) * 1.3f * scale) to
                        (o.y + o.h / 2f + sin(a) * o.h / 2f * m + DeskComicLook.rnd(k + v * 83) * 1.3f * scale)
                },
            )
        }
        val tail = Path2D.Float().apply {
            moveTo(bx - s * 0.45f, by - s * 0.35f)
            quadTo(bx + side * s * 0.2f, by + s * 0.6f, bx + side * s * 1.4f, by + s * 1.4f)
            quadTo(bx + side * s * 0.8f, by + s * 0.3f, bx + s * 0.45f, by - s * 0.35f)
            closePath()
        }
        val parts = b.lobes.map { shape(it) } + if (b.talk == DeskTalk.THOUGHT) emptyList() else listOf(tail)
        fun all(dx: Float, dy: Float, paint: (Graphics2D, Shape) -> Unit) {
            val moved = g.create() as Graphics2D
            moved.translate(dx.toDouble(), dy.toDouble())
            parts.forEach { paint(moved, it) }
            moved.dispose()
        }
        val back = if (b.talk == DeskTalk.SHOUT) hex(0xE3242B) else listOf(hex(0x1F6FD0), hex(0xE3242B), hex(0xF5A300))[b.index % 3]
        all(s * 0.42f, s * 0.48f) { c, p ->
            c.color = back
            c.fill(p)
            c.paint = halftone(s)
            c.fill(p)
        }
        g.color = INK
        line(g, s * 0.2f)
        all(s * 0.07f, s * 0.11f) { c, p -> c.draw(p); c.fill(p) }
        all(0f, 0f) { c, p -> c.draw(p) }
        all(0f, 0f) { c, p ->
            c.color = if (b.talk == DeskTalk.SHOUT) hex(0xFFE45C) else hex(0xFFFBEE)
            c.fill(p)
        }
        g.color = INK
        if (b.lobes.size == 1 && b.talk == DeskTalk.TALK) {
            line(g, s * 0.05f)
            g.draw(shape(b.lobes[0], 0.9f))
        }
        if (b.talk == DeskTalk.THOUGHT) for (k in 0..2) {
            val r = s * (0.3f - 0.07f * k)
            val dot = Ellipse2D.Float(bx + side * s * 0.5f * k - r, by + s * (0.4f + 0.45f * k) - r, r * 2f, r * 2f)
            g.color = hex(0xFFFBEE)
            g.fill(dot)
            g.color = INK
            line(g, s * 0.1f)
            g.draw(dot)
        }
        if (b.talk == DeskTalk.SHOUT) {
            line(g, s * 0.09f)
            val cx = b.w / 2f
            val cy = b.h / 2f
            for (k in 0 until 14) {
                val a = k / 14f * 6.283f + DeskComicLook.rnd(k + v) * 0.1f
                val x = cx + cos(a) * b.w * 0.66f
                val y = cy + sin(a) * b.h * 0.68f
                g.draw(
                    java.awt.geom.Line2D.Float(
                        x, y,
                        cx + cos(a) * (b.w * 0.66f + s * (0.7f + DeskComicLook.rnd(k) * 0.3f)),
                        cy + sin(a) * (b.h * 0.68f + s * 0.6f),
                    ),
                )
            }
        }
    }

    private fun body(g: Graphics2D, b: Built, v: Int) {
        val s = b.size
        if (style == DeskStyle.COMIC) {
            comicBody(g, b, v)
            return
        }
        if (style == DeskStyle.BUBBLES) {
            val r = minOf(s * 1.1f, b.h / 2f)
            val q = s * 0.2f
            g.color = if (b.mine) DeskChatLook.BLUE else DeskChatLook.GREY
            g.fill(RoundRectangle2D.Float(0f, 0f, b.w, b.h, r * 2f, r * 2f))
            // The corner on the speaker's side is nearly square.
            val x = if (b.mine) b.w - r else 0f
            g.fill(RoundRectangle2D.Float(x, b.h - r, r, r, q * 2f, q * 2f))
            return
        }
        val plan = b.plan ?: return
        val pal = PALETTES[plan.palette]
        if (plan.kind == DeskVerse.BANNER || plan.kind == DeskVerse.GLITCH) {
            plate(g, pal, 0f, 0f, b.w, b.h, s, plan.kind == DeskVerse.BANNER)
        }
        if (plan.kind == DeskVerse.SFX || plan.kind == DeskVerse.SPLAT) {
            val sfx = plan.kind == DeskVerse.SFX
            val n = if (sfx) 28 else 48
            g.color = pal[if (sfx) 2 else 1]
            g.fill(
                polygon(
                    (0 until n).map { k ->
                        val a = k / n.toFloat() * 6.283f
                        val m = if (sfx) (if (k % 2 == 1) 0.75f else 1.15f + DeskComicLook.rnd(k + plan.seed + v) * 0.2f)
                        else 0.9f + DeskComicLook.rnd(k + plan.seed) * 0.28f
                        (b.w / 2f + cos(a) * b.w / 2f * m) to (b.h / 2f + sin(a) * b.h / 2f * m)
                    },
                ),
            )
            if (!sfx) for (k in 0 until 22) {
                val a = DeskComicLook.rnd(k + plan.seed) * 3.14f
                val x = b.w / 2f + cos(a) * b.w * (0.55f + DeskComicLook.rnd(k) * 0.1f)
                val y = b.h / 2f + sin(a) * b.h * (0.6f + DeskComicLook.rnd(k * 3) * 0.15f)
                val r = s * (0.09f + 0.07f * DeskComicLook.rnd(k * 7))
                g.fill(Ellipse2D.Float(x - r, y - r, r * 2f, r * 2f))
            }
        }
    }

    private fun letters(g: Graphics2D, b: Built, positionMs: Long, v: Int, reduced: Boolean) {
        val s = b.size
        val plan = b.plan
        val kind = plan?.kind
        val pal = plan?.let { PALETTES[it.palette] }
        val chunk = kind == DeskVerse.SCATTER || kind == DeskVerse.STACK
        val jitter = if (reduced) 0f else 3f * scale * when (style) {
            DeskStyle.BUBBLES -> 0.35f
            DeskStyle.COMIC -> 0.2f
            else -> 1f
        }
        b.rows.forEachIndexed { ri, row ->
            val first = row.words.first()
            if (pal != null && chunk && !first.reading) {
                if (positionMs < first.word.startMs) return@forEachIndexed
                val c = g.create() as Graphics2D
                c.translate(row.x.toDouble(), row.y.toDouble())
                c.rotate((DeskComicLook.rnd(plan.seed + ri) * if (kind == DeskVerse.SCATTER) 0.11f else 0.03f).toDouble())
                plate(c, pal, -row.width / 2f - s * 0.45f, -s * 0.75f, row.width + s * 0.9f, s * 1.5f, s, false)
                c.dispose()
            }
            val rtl = first.word.text.any { it in '\u0590'..'\u08FF' }
            var at = row.x + if (rtl) row.width / 2f else -row.width / 2f
            row.words.forEachIndexed { wi, word ->
                val gap = row.spaceBefore[wi]
                if (rtl) at -= gap + word.width else at += gap
                val from = at
                if (!rtl) at += word.width
                val time = word.word
                val sung = positionMs >= time.startMs
                if (!sung && (chunk || kind == DeskVerse.STACKED || kind == DeskVerse.RANSOM)) return@forEachIndexed
                if (word.reading) {
                    val c = g.create() as Graphics2D
                    val colour = when {
                        style == DeskStyle.BUBBLES -> if (b.mine) Color.WHITE else EDGE
                        style == DeskStyle.COMIC -> INK
                        kind == DeskVerse.GLITCH || kind == DeskVerse.BANNER -> pal!![3]
                        else -> Color.WHITE
                    }
                    val letter = word.letters.first()
                    c.translate(from.toDouble(), (row.y + row.height * 0.3f).toDouble())
                    c.alpha(if (sung) 0.85f else 0.3f)
                    // On bare wallpaper a reading needs its own edge to stay readable.
                    if (colour === Color.WHITE && style == DeskStyle.VERSE) {
                        c.color = EDGE
                        line(c, s * 0.1f)
                        c.draw(letter.outline)
                    }
                    c.color = colour
                    letter.layout.draw(c, 0f, 0f)
                    c.dispose()
                    return@forEachIndexed
                }
                val cut = if (pal == null) EDGE else listOf(pal[0], pal[1], Color.WHITE, EDGE)[(word.n + plan.seed) % 4]
                if (kind == DeskVerse.RANSOM) {
                    val c = g.create() as Graphics2D
                    c.translate((from + word.width / 2f).toDouble(), row.y.toDouble())
                    c.rotate((DeskComicLook.rnd(word.n + plan.seed) * 0.12f).toDouble())
                    quad(c, cut, -word.width / 2f - s * 0.2f, -s * 0.7f, word.width + s * 0.4f, s * 1.4f, DeskComicLook.rnd(word.n) * s * 0.15f)
                    c.dispose()
                }
                val chars = time.progress(positionMs) * word.length
                val loud = sung && positionMs < time.endMs && time.endMs - time.startMs > 600L
                var x = from
                word.letters.forEachIndexed { m, letter ->
                    val syllable = word.syllables.firstOrNull { letter.from in it } ?: word.syllables.last()
                    val p = (chars - syllable.first) / (syllable.last - syllable.first + 1)
                    val act = sung && p > 0f && p < 1f
                    val q = b.index * 301 + word.n * 37 + m * 17 + v * 29
                    val arc = if (kind == DeskVerse.SFX) ((x - b.w / 2f) / b.w).let { it * it } * s * 1.2f else 0f
                    val c = g.create() as Graphics2D
                    c.alpha(if (sung) 1f else DeskComicLook.UNSUNG)
                    val bounce = if (act && !reduced) sin(minOf(1f, p * 2f) * PI.toFloat()) * s * 0.16f else 0f
                    c.translate(
                        (x + letter.width / 2f + DeskComicLook.rnd(q) * jitter * if (loud) 0.8f else 0.2f).toDouble(),
                        (row.y + arc - bounce + DeskComicLook.rnd(q + 5) * jitter * 0.3f).toDouble(),
                    )
                    if (!reduced) {
                        var turn = DeskComicLook.rnd(q + 9) * 0.03f * jitter / (3f * scale)
                        if (kind == DeskVerse.SFX) turn += DeskComicLook.rnd(m + plan.seed) * 0.14f
                        c.rotate(turn.toDouble())
                        if (act) c.scale(1.08, if (loud) 1.25 else 1.18)
                    }
                    // The lab centres on the middle of the letters, Java draws from the baseline.
                    c.translate((-letter.width / 2f).toDouble(), ((letter.layout.ascent - letter.layout.descent) / 2f).toDouble())
                    if (pal != null) {
                        if (kind == DeskVerse.SFX || kind == DeskVerse.STACKED) {
                            c.color = pal[1]
                            for (e in 6 downTo 1) {
                                c.translate(e * s * 0.025, e * s * 0.025.toDouble())
                                c.fill(letter.outline)
                                c.translate(-e * s * 0.025, -e * s * 0.025.toDouble())
                            }
                        }
                        if (kind == DeskVerse.SFX || kind == DeskVerse.STACKED || kind == DeskVerse.SPLAT || kind == DeskVerse.MISPRINT) {
                            c.color = EDGE
                            line(c, s * 0.13f)
                            c.draw(letter.outline)
                        }
                        if (kind == DeskVerse.MISPRINT) {
                            c.color = hex(0xFF1F8F)
                            letter.layout.draw(c, -s * (0.09f + 0.03f * DeskComicLook.rnd(v)), 0f)
                            c.color = hex(0x19D9FF)
                            letter.layout.draw(c, s * 0.09f, s * 0.04f)
                        }
                    }
                    c.color = when {
                        style == DeskStyle.BUBBLES -> if (b.mine) Color.WHITE else EDGE
                        style == DeskStyle.COMIC -> if (act) hex(0xD0102A) else INK
                        kind == DeskVerse.SFX || kind == DeskVerse.SPLAT -> if (act) Color.WHITE else pal!![0]
                        kind == DeskVerse.STACKED -> if (act) Color.WHITE else pal!![if (ri % 2 == 1) 2 else 0]
                        kind == DeskVerse.MISPRINT -> if (act) hex(0xFFE14A) else Color.WHITE
                        kind == DeskVerse.RANSOM -> if (act) hex(0xD6145F) else if (cut == EDGE) Color.WHITE else EDGE
                        else -> if (act) hex(0xD6145F) else pal!![3]
                    }
                    letter.layout.draw(c, 0f, 0f)
                    c.dispose()
                    x += letter.width
                }
            }
        }
    }

    private fun picture(b: Built, positionMs: Long, v: Int, reduced: Boolean): Picture {
        var image = DeskDraw.image(ceil(b.w + b.pad * 2).toInt(), ceil(b.h + b.pad * 2).toInt())
        val g = DeskDraw.graphics(image)
        g.translate(b.pad.toDouble(), b.pad.toDouble())
        body(g, b, v)
        letters(g, b, positionMs, v, reduced)
        g.dispose()
        // Comic bubbles are drawn clean; the other two boil and cast a shadow.
        if (style == DeskStyle.COMIC) return Picture(image, null)
        if (!reduced) image = DeskBoil.apply(image, v, scale)
        val small = DeskDraw.image((image.width + 3) / 4, (image.height + 3) / 4)
        val sg = DeskDraw.graphics(small)
        sg.scale(0.25, 0.25)
        sg.drawImage(image, 0, 0, null)
        sg.composite = AlphaComposite.SrcIn
        sg.color = Color(0, 0, 0, 0x78)
        sg.fillRect(0, 0, image.width, image.height)
        sg.dispose()
        return Picture(image, DeskDraw.blur(small, (b.size * 0.06f).roundToInt().coerceAtLeast(1)))
    }

    /** The block with every word sung, kept for each wobble. */
    private fun done(b: Built, v: Int, reduced: Boolean): Picture = still.getOrPut(b.index to v) {
        if (still.size > 24) still.clear()
        picture(b, Long.MAX_VALUE / 4, v, reduced)
    }

    private fun now(b: Built, positionMs: Long, v: Int, reduced: Boolean): Picture {
        val key = listOf(b.index.toLong(), positionMs, v.toLong(), if (reduced) 1L else 0L)
        live?.takeIf { it.first == key }?.let { return it.second }
        return picture(b, positionMs, v, reduced).also { live = key to it }
    }

    private fun put(
        g: Graphics2D,
        pane: DeskPane,
        b: Built,
        picture: Picture,
        left: Float,
        top: Float,
        z: Float,
        alpha: Float,
        tilt: Float,
        hits: MutableList<Rectangle>?,
    ) {
        if (alpha <= 0.004f || z <= 0.01f) return
        val x = left - pane.x
        val y = top - pane.y
        hits?.add(Rectangle(x.toInt(), y.toInt(), (b.w * z).toInt(), (b.h * z).toInt()))
        val c = g.create() as Graphics2D
        c.alpha(alpha)
        c.translate((x + b.w * z / 2f).toDouble(), (y + b.h * z / 2f).toDouble())
        c.rotate(tilt.toDouble())
        c.translate((-(b.w / 2f + b.pad) * z).toDouble(), (-(b.h / 2f + b.pad) * z).toDouble())
        c.scale(z.toDouble(), z.toDouble())
        picture.shadow?.let {
            val at = AffineTransform.getTranslateInstance(0.0, b.size * 0.28)
            at.scale(4.0, 4.0)
            c.drawImage(it, at, null)
        }
        c.drawImage(picture.image, 0, 0, null)
        c.dispose()
    }

    // ---- scenes ----

    private fun typing(g: Graphics2D, pane: DeskPane, right: Boolean, blue: Boolean, floor: Float, positionMs: Long, reduced: Boolean) {
        val w = maxOf(61f, 126f * scale)
        val h = maxOf(34f, 70f * scale)
        val (x, width) = column(right)
        val left = (if (blue) x + width - w else x.toFloat()) - pane.x
        val top = floor - h - pane.y
        val c = g.create() as Graphics2D
        val box = RoundRectangle2D.Float(left, top, w, h, h, h)
        c.color = if (blue && style == DeskStyle.BUBBLES) DeskChatLook.BLUE else hex(0xFFFDF8)
        c.fill(box)
        if (style == DeskStyle.COMIC) {
            c.color = hex(0x110D12)
            line(c, 4f * scale)
            c.draw(box)
        }
        for (n in 0..2) {
            val wave = if (reduced) 0.5f else maxOf(0f, sin((positionMs / 1200f - n * 0.16f) * 2f * PI.toFloat()))
            c.alpha(0.35f + 0.65f * wave)
            c.color = if (blue && style == DeskStyle.BUBBLES) Color.WHITE else hex(0x555555)
            val r = h * 0.1f
            c.fill(Ellipse2D.Float(left + w / 2f + (n - 1) * h * 0.36f - r, top + h / 2f - r, r * 2f, r * 2f))
        }
        c.dispose()
    }

    private fun previous(from: Int): Int {
        var i = from - 1
        while (i >= 0 && isGap(i)) i--
        return i
    }

    private fun following(from: Int): Int {
        var i = from + 1
        while (i < lines && isGap(i)) i++
        return if (i < lines) i else -1
    }

    /** Comic and text bubbles: a chat that stands on the typing dots and pushes upwards. */
    private fun chat(
        g: Graphics2D,
        pane: DeskPane,
        index: Int,
        positionMs: Long,
        raw: Float,
        v: Int,
        reduced: Boolean,
        hits: MutableList<Rectangle>,
    ) {
        val s = 42f * scale
        val gap = s * 1.6f
        val dots = maxOf(34f, 70f * scale)
        val floor = minOf(screen.height - s * 2f, screen.height * 0.5f + 300f * scale)
        val k = if (raw < 1f) DeskChatLook.pop(raw) else 1f
        fun shows(i: Int) = !alternate || onRight(i) == pane.right
        fun left(b: Built, w: Float): Float {
            val (x, width) = column(onRight(b.index))
            // A shout's rays reach past the bubble, so it stands a little inside the column.
            val inset = if (style == DeskStyle.COMIC && b.talk == DeskTalk.SHOUT) w * 0.14f else 0f
            return if (b.mine) x + width - w - inset else x + inset
        }
        val sung = index >= 0 && !isGap(index)
        var bottom = floor - dots - gap
        var lag = 0f
        if (sung) {
            val b = block(index)
            val z = b.z * (0.4f + 0.6f * k)
            if (shows(index)) {
                put(g, pane, b, now(b, positionMs, v, reduced), left(b, b.w * z), bottom - b.h * z, z, raw * 3f, 0f, hits)
            }
            lag = (b.h * b.z + gap) * (1f - k)
            bottom -= b.h * b.z + gap
        }
        var i = if (sung) previous(index) else previous(index + 1)
        var n = 1
        while (n <= 3 && i >= 0) {
            val b = block(i)
            val y = bottom - b.h * b.z
            val alpha = when {
                !sung -> 0.6f
                n == 3 -> 0.6f * (1f - raw)
                n == 1 -> 1f - 0.4f * raw
                else -> 0.6f
            }
            // A bubble that would poke out of the top is left off, never cut in half.
            if (shows(i) && y >= screen.workTop) {
                put(g, pane, b, done(b, v, reduced), left(b, b.w * b.z), y + lag, b.z, alpha, 0f, hits)
            }
            bottom -= b.h * b.z + gap
            i = previous(i)
            n++
        }
        val next = following(index)
        val settled = index < 0 || positionMs - startMs(index) > 250L
        if (next >= 0 && settled && shows(next)) typing(g, pane, onRight(next), mine(next), floor, positionMs, reduced)
    }

    /** Left or Right: one column, the line before shrinking away above and the next waiting below. */
    private fun captions(g: Graphics2D, pane: DeskPane, index: Int, positionMs: Long, raw: Float, v: Int, reduced: Boolean, hits: MutableList<Rectangle>) {
        if (index < 0) return
        val e = DeskColumnLook.easeOut(raw)
        val (colX, colWidth) = column(pane.right)
        val cx = colX + colWidth / 2f
        fun left(w: Float) = maxOf(10f, minOf(screen.width - w - 10f, cx - w / 2f))
        if (isGap(index)) {
            val i = previous(index)
            if (i < 0) return
            val b = block(i)
            val fade = 1f - ((positionMs - startMs(index)) / 1_600f).coerceIn(0f, 1f)
            put(g, pane, b, done(b, v, reduced), left(b.w * b.z), screen.height * 0.5f - b.h * b.z / 2f, b.z, 0.6f * fade, b.plan!!.tilt * 0.3f, hits)
            return
        }
        val b = block(index)
        val gap = b.size * 0.8f
        val top = screen.height * 0.5f - b.h * b.z / 2f
        val before = previous(index)
        if (before >= 0) {
            val p = block(before)
            val z = p.z * (1f - 0.45f * e)
            put(g, pane, p, done(p, v, reduced), left(p.w * z), top - (gap + p.h * p.z * 0.55f) * e, z, 1f - 0.65f * e, p.plan!!.tilt * 0.3f, hits)
        }
        val z = b.z * (0.55f + 0.45f * e)
        put(g, pane, b, now(b, positionMs, v, reduced), left(b.w * z), top + (b.h * b.z + gap) * (1f - e), z, 0.35f + 0.65f * e, b.plan!!.tilt * 0.3f, hits)
        val after = following(index)
        if (after >= 0) {
            val n = block(after)
            val small = n.z * 0.55f
            put(g, pane, n, done(n, v, reduced), left(n.w * small), top + b.h * b.z + gap, small, 0.3f * e, 0f, null)
        }
    }

    /** Alternate: captions land round the screen, the left and right halves moving on their own. */
    private fun scatter(g: Graphics2D, pane: DeskPane, index: Int, positionMs: Long, raw: Float, v: Int, reduced: Boolean, hits: MutableList<Rectangle>) {
        fun at(b: Built, z: Float): Pair<Float, Float> {
            val zone = DeskComicLook.ZONES[b.plan!!.zone]
            val w = b.w * z
            val h = b.h * z
            var x = zone.first * screen.width - w / 2f
            val y = (zone.second * screen.height - h / 2f)
                .coerceIn(screen.workTop + 10f, maxOf(screen.workTop + 10f, screen.workBottom - h - 10f))
            val clock = config.clock
            val level = y < screen.height * clock.bottom && y + h > screen.height * clock.top
            if (config.keepClearOfClock && level) {
                x = if (zone.first <= 0.5f) minOf(x, screen.width * clock.left - w) else maxOf(x, screen.width * clock.right)
            }
            val low = maxOf(10f, pane.x + 10f)
            val high = minOf(screen.width - 10f, pane.x + pane.width - 10f) - w
            return x.coerceIn(low, maxOf(low, high)) to y
        }
        fun mineHere(i: Int) = onRight(i) == pane.right
        val singing = index >= 0 && !isGap(index)
        val before = if (index < 0) -1 else previous(if (singing) index else index + 1)
        val age = if (index < 0) 0f else (positionMs - startMs(index)) / 1_000f
        if (before >= 0 && age < 1.6f && mineHere(before)) {
            val p = block(before)
            val z = p.z * (1f - 0.2f * raw)
            val (x, y) = at(p, z)
            put(g, pane, p, done(p, v, reduced), x, y, z, 0.5f * (1f - ((age - 0.8f) / 0.8f).coerceIn(0f, 1f)), p.plan!!.tilt, hits)
        }
        if (singing && mineHere(index)) {
            val b = block(index)
            val z = b.z * (0.6f + 0.4f * DeskChatLook.pop(raw))
            val (x, y) = at(b, z)
            put(g, pane, b, now(b, positionMs, v, reduced), x, y, z, raw * 3f, b.plan!!.tilt, hits)
        }
        val after = following(index)
        if (after >= 0 && mineHere(after) && startMs(after) - positionMs < 1_200L) {
            val n = block(after)
            val z = n.z * 0.55f
            val (x, y) = at(n, z)
            put(g, pane, n, done(n, v, reduced), x, y, z, 0.28f, n.plan!!.tilt, null)
        }
    }

    /**
     * Draws one pane and notes where its blocks landed in [hits], in pane pixels.
     * [sinceMs] is the time since the line changed, huge when nothing should move.
     */
    fun draw(
        g: Graphics2D,
        pane: DeskPane,
        index: Int,
        positionMs: Long,
        sinceMs: Float,
        reduced: Boolean,
        hits: MutableList<Rectangle>,
    ) {
        val raw = if (reduced) 1f else (sinceMs / DeskComicLook.POP_MS).coerceIn(0f, 1f)
        val v = DeskComicLook.boil(style, positionMs, reduced)
        when {
            !verse -> chat(g, pane, index, positionMs, raw, v, reduced, hits)
            alternate -> scatter(g, pane, index, positionMs, raw, v, reduced, hits)
            else -> captions(g, pane, index, positionMs, raw, v, reduced, hits)
        }
    }
}

/** The hand-drawn wobble: every pixel nudged by smooth noise, one field for each of three frames. */
private object DeskBoil {
    private const val TILE = 256
    private const val CELLS = 12
    private val fields = java.util.concurrent.ConcurrentHashMap<Int, Pair<FloatArray, FloatArray>>()

    private fun noise(seed: Int): FloatArray {
        val random = Random(seed)
        val grid = FloatArray(CELLS * CELLS) { random.nextFloat() - 0.5f }
        return FloatArray(TILE * TILE) { i ->
            val x = (i % TILE) * CELLS / TILE.toFloat()
            val y = (i / TILE) * CELLS / TILE.toFloat()
            val x0 = x.toInt()
            val y0 = y.toInt()
            val fx = (x - x0).let { it * it * (3f - 2f * it) }
            val fy = (y - y0).let { it * it * (3f - 2f * it) }
            fun cell(a: Int, b: Int) = grid[(b % CELLS) * CELLS + a % CELLS]
            val top = cell(x0, y0) + (cell(x0 + 1, y0) - cell(x0, y0)) * fx
            val low = cell(x0, y0 + 1) + (cell(x0 + 1, y0 + 1) - cell(x0, y0 + 1)) * fx
            top + (low - top) * fy
        }
    }

    fun apply(source: BufferedImage, v: Int, scale: Float): BufferedImage {
        val (dx, dy) = fields.getOrPut(v) { noise(v * 7 + 3) to noise(v * 7 + 4) }
        val w = source.width
        val h = source.height
        val from = (source.raster.dataBuffer as DataBufferInt).data
        val out = DeskDraw.image(w, h)
        val to = (out.raster.dataBuffer as DataBufferInt).data
        val reach = 3.5f * scale
        for (y in 0 until h) {
            for (x in 0 until w) {
                val at = (y and 255) * TILE + (x and 255)
                val sx = x + dx[at] * reach
                val sy = y + dy[at] * reach
                val x0 = floor(sx).toInt()
                val y0 = floor(sy).toInt()
                if (x0 < 0 || y0 < 0 || x0 >= w - 1 || y0 >= h - 1) continue
                val i = y0 * w + x0
                val a = from[i]
                val b = from[i + 1]
                val c = from[i + w]
                val d = from[i + w + 1]
                // Flat areas, including empty ones, need no mixing.
                if (a == b && a == c && a == d) {
                    to[y * w + x] = a
                    continue
                }
                val fx = ((sx - x0) * 256).toInt()
                val fy = ((sy - y0) * 256).toInt()
                var mixed = 0
                var shift = 0
                while (shift < 32) {
                    val upper = (a ushr shift and 0xFF) * (256 - fx) + (b ushr shift and 0xFF) * fx
                    val lower = (c ushr shift and 0xFF) * (256 - fx) + (d ushr shift and 0xFF) * fx
                    mixed = mixed or (((upper * (256 - fy) + lower * fy) ushr 16) shl shift)
                    shift += 8
                }
                to[y * w + x] = mixed
            }
        }
        return out
    }
}
