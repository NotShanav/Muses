package com.music.muses.desktop

import java.awt.AlphaComposite
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.MultipleGradientPaint
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.TextLayout
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.util.Locale

/** Desktop lyrics drawing, in plain Java2D so one premultiplied image can go straight to Windows. */

internal object DeskFonts {
    private fun load(file: String): Font = runCatching {
        checkNotNull(DeskFonts::class.java.getResourceAsStream("/desklyrics/$file")).use { Font.createFont(Font.TRUETYPE_FONT, it) }
    }.getOrElse { Font(Font.SANS_SERIF, Font.BOLD, 1) }

    private val inter by lazy { load("inter.ttf") }
    private val anton by lazy { load("anton.ttf") }
    private val typewriter by lazy { load("typewriter.ttf") }
    private val caveat by lazy { load("caveat.ttf") }
    private val cormorant by lazy { load("cormorant.ttf") }

    // The column styles' faces.
    val serifItalic by lazy { load("instrumentserif.ttf") }
    val grotesque by lazy { load("bricolage.ttf") }
    val medium by lazy { load("inter-medium.ttf") }
    val bold by lazy { load("inter-bold.ttf") }

    // Windows faces for the scripts the style fonts do not cover.
    private val fallbacks by lazy {
        listOf("Segoe UI", "Nirmala UI", "Yu Gothic UI", "Malgun Gothic", "Microsoft YaHei", "Leelawadee UI")
            .map { Font(it, Font.BOLD, 1) }
            .filter { it.family != Font.DIALOG }
    }

    /** Text size for [style] on a 1919 px wide screen. */
    fun baseSize(style: DeskStyle): Float = when (style) {
        DeskStyle.POSTER -> 230f
        DeskStyle.TYPEWRITER -> 62f
        DeskStyle.ROOFTOP -> 100f
        DeskStyle.REFLECTION -> 92f
        else -> 78f
    }

    fun face(style: DeskStyle): Font = when (style) {
        DeskStyle.POSTER -> anton
        DeskStyle.TYPEWRITER -> typewriter
        DeskStyle.ROOFTOP -> caveat
        DeskStyle.REFLECTION -> cormorant
        else -> inter
    }

    fun forText(text: String, style: DeskStyle, size: Float): Font = fit(face(style), text, size)

    /** [own], or a Windows face when it cannot write [text]. */
    fun fit(own: Font, text: String, size: Float): Font {
        if (own.canDisplayUpTo(text) == -1) return own.deriveFont(size)
        val other = fallbacks.firstOrNull { it.canDisplayUpTo(text) == -1 } ?: Font(Font.DIALOG, Font.BOLD, 1)
        return other.deriveFont(size)
    }
}

internal class DeskBox(
    val word: DeskWord,
    val index: Int,
    val shown: String,
    val x: Float,
    val baseline: Float,
    val width: Float,
    val top: Float,
    val height: Float,
    val layout: TextLayout,
    val rtl: Boolean,
)

/** A laid-out line: the words, and the pronunciation under them when there is one. */
internal class DeskBlock(val boxes: List<DeskBox>, val sub: List<DeskBox>, val width: Int, val height: Int) {
    private var cache: BufferedImage? = null
    private var soft: BufferedImage? = null

    fun sharp(pad: Int, render: (Graphics2D) -> Unit): BufferedImage = cache ?: DeskDraw.image(width + pad * 2, height + pad * 2).also { img ->
        val g = DeskDraw.graphics(img)
        g.translate(pad, pad)
        render(g)
        g.dispose()
        cache = img
    }

    fun blurred(pad: Int, radius: Int, render: (Graphics2D) -> Unit): BufferedImage =
        soft ?: DeskDraw.blur(sharp(pad, render), radius).also { soft = it }
}

internal object DeskDraw {
    private val frc = FontRenderContext(null, true, true)
    private val WHITE = Color.WHITE
    private val FAINT = Color(255, 255, 255, 69) // 27 %
    private val POSTER_FAINT = Color(255, 255, 255, 36) // 14 %
    private val POSTER_NOW = Color(0xFF, 0xB4, 0x8F)
    private const val NAVY_R = 8
    private const val NAVY_G = 14
    private const val NAVY_B = 34

    fun image(width: Int, height: Int): BufferedImage =
        BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB_PRE)

    fun graphics(img: BufferedImage): Graphics2D = img.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    }

    private fun isRtl(text: String): Boolean = text.any { it in '\u0590'..'\u08FF' }

    private class Item(val word: DeskWord, val index: Int, val shown: String, val layout: TextLayout, val width: Float)

    private fun item(word: DeskWord, index: Int, style: DeskStyle, size: Float): Item {
        val shown = if (style == DeskStyle.POSTER) word.text.uppercase(Locale.getDefault()) else word.text
        val layout = TextLayout(shown, DeskFonts.forText(shown, style, size), frc)
        return Item(word, index, shown, layout, layout.advance)
    }

    /** Greedy wrap into rows. Returns the boxes and the height used. */
    private fun flow(words: List<DeskWord>, style: DeskStyle, size: Float, width: Int, centred: Boolean, top: Float, right: Boolean = false): Pair<List<DeskBox>, Float> {
        val space = size * 0.27f
        val rows = ArrayList<MutableList<Item>>()
        var used = 0f
        words.forEachIndexed { i, word ->
            var it = item(word, i, style, size)
            if (it.width > width) it = item(word, i, style, size * width / it.width)
            val gap = if (rows.isNotEmpty() && rows.last().isNotEmpty() && rows.last().last().word.spaceAfter) space else 0f
            if (rows.isEmpty() || used + gap + it.width > width) {
                rows.add(mutableListOf(it))
                used = it.width
            } else {
                rows.last().add(it)
                used += gap + it.width
            }
        }
        val boxes = ArrayList<DeskBox>()
        val rowHeight = size * 1.18f
        var y = top
        for (row in rows) {
            var total = 0f
            row.forEachIndexed { i, it -> total += it.width + if (i > 0 && row[i - 1].word.spaceAfter) space else 0f }
            val rtl = isRtl(row.first().shown)
            val start = if (centred) (width - total) / 2f else if (rtl || right) width - total else 0f
            var x = if (rtl) start + total else start
            row.forEachIndexed { i, it ->
                val gap = if (i > 0 && row[i - 1].word.spaceAfter) space else 0f
                if (rtl) x -= gap + it.width else x += gap
                boxes.add(DeskBox(it.word, it.index, it.shown, x, y + size * 0.92f, it.width, y, rowHeight, it.layout, rtl))
                if (!rtl) x += it.width
            }
            y += rowHeight
        }
        return boxes to (y - top)
    }

    /** Poster: one word per row, each filling the column, never taller than 230 px (scaled). */
    private fun stack(words: List<DeskWord>, width: Int, maxSize: Float, maxHeight: Float, right: Boolean): Pair<List<DeskBox>, Float> {
        val items = words.mapIndexed { i, w ->
            val probe = item(w, i, DeskStyle.POSTER, maxSize)
            val size = if (probe.width > width) maxSize * width / probe.width else maxSize
            item(w, i, DeskStyle.POSTER, size) to size
        }
        val natural = items.sumOf { (it.second * 1.08f).toDouble() }.toFloat()
        val shrink = if (natural > maxHeight) maxHeight / natural else 1f
        var y = 0f
        val boxes = items.map { (first, size) ->
            val s = size * shrink
            val it = if (shrink < 1f) item(first.word, first.index, DeskStyle.POSTER, s) else first
            val box = DeskBox(it.word, it.index, it.shown, if (right) width - it.width else 0f, y + s * 0.95f, it.width, y, s * 1.08f, it.layout, isRtl(it.shown))
            y += s * 1.08f
            box
        }
        return boxes to y
    }

    fun block(
        words: List<DeskWord>,
        pronunciation: List<DeskWord>,
        style: DeskStyle,
        width: Int,
        scale: Float,
        maxHeight: Float,
        right: Boolean = false,
    ): DeskBlock {
        val centred = style == DeskStyle.REFLECTION
        var size = DeskFonts.baseSize(style) * scale
        var main = if (style == DeskStyle.POSTER) stack(words, width, size, maxHeight, right) else flow(words, style, size, width, centred, 0f, right)
        while (style != DeskStyle.POSTER && main.second > maxHeight && size > 24f * scale) {
            size *= 0.9f
            main = flow(words, style, size, width, centred, 0f, right)
        }
        val subSize = (DeskFonts.baseSize(if (style == DeskStyle.POSTER) DeskStyle.CLEAN else style) * 0.46f) * scale
        val subStyle = if (style == DeskStyle.POSTER) DeskStyle.CLEAN else style
        val sub = if (pronunciation.isEmpty()) emptyList<DeskBox>() to 0f
        else flow(pronunciation, subStyle, subSize, width, centred, main.second + 8f * scale, right)
        val extra = if (pronunciation.isEmpty()) 0f else sub.second + 8f * scale
        return DeskBlock(main.first, sub.first, width, (main.second + extra).toInt() + 1)
    }

    /** The finished look, used for the previous and next lines: all white. */
    fun still(block: DeskBlock): (Graphics2D) -> Unit = { g ->
        g.color = WHITE
        for (b in block.boxes) b.layout.draw(g, b.x, b.baseline)
        for (b in block.sub) b.layout.draw(g, b.x, b.baseline)
    }

    private fun fill(g: Graphics2D, b: DeskBox, progress: Float, faint: Color, lit: Color, lift: Float) {
        val y = b.baseline - lift
        if (progress < 1f) {
            g.color = faint
            b.layout.draw(g, b.x, y)
        }
        if (progress <= 0f) return
        val old = g.clip
        if (progress < 1f) {
            // A margin so italic and script overhangs are not shaved off.
            val margin = b.height * 0.2f
            val reach = (b.width + margin) * progress
            val left = if (b.rtl) b.x + b.width - reach else b.x - margin * progress
            g.clip(Rectangle(left.toInt(), (b.top - lift - margin).toInt(), (reach + margin * progress).toInt(), (b.height + margin * 2).toInt()))
        }
        g.color = lit
        b.layout.draw(g, b.x, y)
        g.clip = old
    }

    /** The current line at [positionMs], with its top left at the origin of [g]. */
    fun live(g: Graphics2D, block: DeskBlock, style: DeskStyle, positionMs: Long, scale: Float, reduced: Boolean) {
        val current = block.boxes.lastOrNull { positionMs >= it.word.startMs }?.index ?: -1
        for (b in block.boxes) {
            val p = b.word.progress(positionMs)
            val lift = if (reduced) 0f else 6f * scale * ((positionMs - b.word.endMs) / 220f).coerceIn(0f, 1f)
            when (style) {
                DeskStyle.POSTER -> {
                    g.color = if (b.index == current) POSTER_NOW else if (b.index < current) WHITE else POSTER_FAINT
                    val zoom = if (reduced || b.index != current) 1f else DeskSpring.slam(positionMs - b.word.startMs)
                    val copy = g.create() as Graphics2D
                    val cy = (b.top + b.height / 2f).toDouble()
                    copy.translate(b.x + b.width / 2.0, cy)
                    copy.scale(zoom.toDouble(), zoom.toDouble())
                    copy.translate(-(b.x + b.width / 2.0), -cy)
                    b.layout.draw(copy, b.x, b.baseline)
                    copy.dispose()
                }
                DeskStyle.TYPEWRITER -> if (positionMs >= b.word.startMs) {
                    // Letters arrive one at a time across the word's own span.
                    val count = (b.shown.length * p).toInt().coerceIn(1, b.shown.length)
                    g.color = WHITE
                    if (count == b.shown.length) b.layout.draw(g, b.x, b.baseline)
                    else fill(g, b, count.toFloat() / b.shown.length, Color(0, 0, 0, 0), WHITE, 0f)
                }
                else -> fill(g, b, p, FAINT, WHITE, lift)
            }
        }
        for (b in block.sub) fill(g, b, b.word.progress(positionMs), FAINT, Color(255, 255, 255, 220), 0f)
    }

    /** Dark navy behind the text side only. [centre] true is the soft pool under Reflection. */
    fun backdrop(width: Int, height: Int, rightSide: Boolean, centre: Boolean): BufferedImage {
        val img = image(width, height)
        val g = graphics(img)
        val dark = Color(NAVY_R, NAVY_G, NAVY_B, 185)
        val clear = Color(NAVY_R, NAVY_G, NAVY_B, 0)
        if (centre) {
            g.scale(1.0, height.toDouble() / width)
            g.paint = RadialGradientPaint(
                width / 2f, width / 2f, width / 2f,
                floatArrayOf(0f, 0.55f, 1f),
                arrayOf(dark, Color(NAVY_R, NAVY_G, NAVY_B, 120), clear),
                MultipleGradientPaint.CycleMethod.NO_CYCLE,
            )
            g.fillRect(0, 0, width, width)
        } else {
            g.paint = if (rightSide) GradientPaint(0f, 0f, clear, width.toFloat(), 0f, dark)
            else GradientPaint(0f, 0f, dark, width.toFloat(), 0f, clear)
            g.fillRect(0, 0, width, height)
        }
        g.dispose()
        return img
    }

    /** Draws [img] at [alpha]. */
    fun put(g: Graphics2D, img: BufferedImage, x: Double, y: Double, scale: Double, alpha: Float) {
        if (alpha <= 0.004f) return
        val copy = g.create() as Graphics2D
        copy.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha.coerceIn(0f, 1f))
        copy.translate(x, y)
        copy.scale(scale, scale)
        copy.drawImage(img, 0, 0, null)
        copy.dispose()
    }

    /** The fading mirror under a Reflection line: [source] flipped, then faded out downwards. */
    fun mirror(source: BufferedImage): BufferedImage {
        val img = image(source.width, source.height)
        val g = graphics(img)
        g.drawImage(source, 0, source.height, source.width, -source.height, null)
        g.composite = AlphaComposite.DstIn
        g.paint = GradientPaint(0f, 0f, Color(0, 0, 0, 90), 0f, source.height * 0.7f, Color(0, 0, 0, 0))
        g.fillRect(0, 0, source.width, source.height)
        g.dispose()
        return img
    }

    /** Three box passes, close to a Gaussian, on premultiplied pixels. */
    fun blur(source: BufferedImage, radius: Int): BufferedImage {
        val w = source.width
        val h = source.height
        var from = (source.raster.dataBuffer as DataBufferInt).data.copyOf()
        var to = IntArray(from.size)
        val r = radius.coerceAtLeast(1)
        repeat(3) {
            pass(from, to, h, w, w, 1, r)
            val a = from; from = to; to = a
            pass(from, to, w, h, 1, w, r)
            val b = from; from = to; to = b
        }
        val out = image(w, h)
        from.copyInto((out.raster.dataBuffer as DataBufferInt).data)
        return out
    }

    private fun pass(src: IntArray, dst: IntArray, lines: Int, length: Int, lineStep: Int, step: Int, r: Int) {
        val span = r * 2 + 1
        for (line in 0 until lines) {
            val base = line * lineStep
            var a = 0
            var red = 0
            var green = 0
            var blue = 0
            fun add(i: Int, sign: Int) {
                if (i < 0 || i >= length) return
                val p = src[base + i * step]
                a += sign * (p ushr 24)
                red += sign * (p shr 16 and 0xFF)
                green += sign * (p shr 8 and 0xFF)
                blue += sign * (p and 0xFF)
            }
            for (i in -r..r) add(i, 1)
            for (i in 0 until length) {
                dst[base + i * step] = (a / span shl 24) or (red / span shl 16) or (green / span shl 8) or (blue / span)
                add(i - r, -1)
                add(i + r + 1, 1)
            }
        }
    }
}
