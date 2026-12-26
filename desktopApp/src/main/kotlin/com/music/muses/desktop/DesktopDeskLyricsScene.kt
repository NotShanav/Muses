package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricLine
import java.awt.Graphics2D

/** Where things go: one track's lines in one style on one screen. */

internal data class DeskScreen(val width: Int, val height: Int, val workTop: Int, val workBottom: Int) {
    val scale: Float get() = width / 1919f
}

/** A window's area in screen pixels. */
internal data class DeskPane(val x: Int, val width: Int, val y: Int, val height: Int, val right: Boolean, val centre: Boolean)

internal class DeskScene(
    private val lines: List<LyricLine>,
    private val pronunciation: List<LyricLine>?,
    val style: DeskStyle,
    private val config: DeskConfig,
    private val screen: DeskScreen,
    /** The listener's resize of this side; 1 is the style's own size. */
    private val zoom: Float = 1f,
) {
    private val s = screen.scale * zoom
    private val pad = (24 * s).toInt().coerceAtLeast(8)
    private val blocks = HashMap<Int, DeskBlock>()
    private val mirrors = HashMap<Int, java.awt.image.BufferedImage>()
    private val sungIndex: Map<Int, Int> = lines.indices.filter { !lines[it].isGap }.withIndex().associate { it.value to it.index }
    private val centred = style == DeskStyle.REFLECTION

    private val tallest = (screen.workBottom - screen.workTop) * (0.5f * zoom).coerceAtMost(0.9f)
    private val columns: DeskColumn? = if (style != DeskStyle.FOCUS && style != DeskStyle.MAGAZINE) null
    else DeskColumn(style, s, tallest) { i -> lineText(i) }
    private val lights: DeskLights? = if (style != DeskStyle.WINDOWS) null else DeskLights(s, tallest) { i -> lineText(i) }
    private val chat: DeskChat? = if (style != DeskStyle.TEXTS) null
    else DeskChat(s, tallest * 0.6f, { i -> lineText(i) }) { i -> (sungIndex[i] ?: 0) % 2 == 1 }
    private val comic: DeskComic? = if (!style.isComic) null
    else DeskComic(
        style, s, zoom, screen, config, lines.size,
        { i -> lines[i].isGap },
        { i -> lines[i].timeMs },
        { i -> lineText(i) },
        { i -> (sungIndex[i] ?: 0) % 2 == 1 },
    ) { right -> column(right) }
    private val drawn = ArrayList<java.awt.Rectangle>()

    /** Where the lyrics of [pane] can be grabbed or scrolled, in pane pixels. */
    fun hits(pane: DeskPane): List<java.awt.Rectangle> {
        if (comic != null) return drawn
        val (x, width) = column(pane.right)
        return listOf(java.awt.Rectangle(x - pane.x, 0, width, pane.height))
    }

    fun panes(): List<DeskPane> {
        val top = screen.workTop
        val height = screen.workBottom - screen.workTop
        if (centred) {
            val y = (screen.height * if (config.keepClearOfClock) config.clock.bottom else 0.5f).toInt()
            val width = (screen.width * 0.64f * zoom.coerceAtLeast(1f)).toInt().coerceAtMost(screen.width)
            return listOf(DeskPane((screen.width - width) / 2, width, y, screen.workBottom - y, false, true))
        }
        // Scattered captions reach past the middle, so their two halves overlap.
        val share = if (style == DeskStyle.VERSE && config.side == DeskSide.ALTERNATE) 0.66f else 0.34f
        // A pane only ever grows: a smaller one would cut off the column it holds.
        val width = (screen.width * share * zoom.coerceAtLeast(1f)).toInt().coerceAtMost(screen.width)
        val left = DeskPane(0, width, top, height, false, false)
        val right = DeskPane(screen.width - width, width, top, height, true, false)
        return when (config.side) {
            DeskSide.LEFT -> listOf(left)
            DeskSide.RIGHT -> listOf(right)
            DeskSide.ALTERNATE -> listOf(left, right)
        }
    }

    private fun onRight(line: Int): Boolean = when (config.side) {
        DeskSide.LEFT -> false
        DeskSide.RIGHT -> true
        DeskSide.ALTERNATE -> (sungIndex[line] ?: 0) % 2 == 1
    }

    /** Left edge and width of the text column, stopping short of the clock. */
    private fun column(right: Boolean): Pair<Int, Int> {
        val w = screen.width
        if (centred) return resized(w * 0.22f, w * 0.56f, 0.5f)
        var x = w * (if (style.isColumn) (if (right) 0.67f else 0.03f) else if (right) 0.72f else 0.04f)
        var width = w * (if (style.isColumn) 0.30f else 0.25f)
        if (config.keepClearOfClock) {
            if (right && x < w * config.clock.right) {
                width -= w * config.clock.right - x
                x = w * config.clock.right
            }
            if (!right) width = minOf(width, w * config.clock.left - x)
        }
        return resized(x, width.coerceAtLeast(w * 0.12f), if (right) 1f else 0f)
    }

    /** A column widened by [zoom] about its anchored edge: 0 left, 0.5 middle, 1 right. */
    private fun resized(x: Float, width: Float, anchor: Float): Pair<Int, Int> {
        if (zoom == 1f) return x.toInt() to width.toInt()
        val wide = (width * zoom).coerceAtMost(screen.width * 0.96f)
        return (x + (width - wide) * anchor).coerceIn(0f, screen.width - wide).toInt() to wide.toInt()
    }

    /** What line [i] shows and the reading under it, after the pronunciation settings. */
    private fun shownLines(i: Int): Pair<LyricLine, LyricLine?> {
        val line = lines[i]
        val said = pronunciation?.getOrNull(i)?.takeIf { it.text.isNotBlank() && it.text != line.text }
            ?: return line to null
        return when {
            config.pronunciation == DeskPronunciation.REPLACE -> said to null
            config.largerPronunciation -> said to line
            else -> line to said
        }
    }

    private fun lineText(i: Int): DeskLineText {
        val next = lines.getOrNull(i + 1)?.timeMs
        val (line, under) = shownLines(i)
        return DeskLineText(DeskTiming.words(line, next), under?.let { DeskTiming.words(it, next) } ?: emptyList())
    }

    private fun block(i: Int): DeskBlock = blocks.getOrPut(i) {
        if (blocks.size > 24) {
            blocks.clear()
            mirrors.clear()
        }
        val next = lines.getOrNull(i + 1)?.timeMs
        val (line, under) = shownLines(i)
        DeskDraw.block(
            DeskTiming.words(line, next),
            under?.let { DeskTiming.words(it, next) } ?: emptyList(),
            style,
            column(onRight(i)).second,
            s,
            (screen.workBottom - screen.workTop) *
                ((if (style == DeskStyle.POSTER) 0.64f else if (centred) 0.2f else 0.42f) * zoom).coerceAtMost(0.9f),
            onRight(i),
        )
    }

    /** How far a shrunk block moves over so that, on the right, it stays flush with the column. */
    private fun slack(line: Int, block: DeskBlock, scale: Float): Float =
        if (!centred && onRight(line)) block.width * (1f - scale) else 0f

    private class Slot(val y: Float, val scale: Float, val alpha: Float)

    private fun currentTop(block: DeskBlock): Float {
        if (centred) {
            val clockBottom = screen.height * (if (config.keepClearOfClock) config.clock.bottom else 0.5f)
            return maxOf(clockBottom + 8 * s, screen.height * 0.60f - block.height / 2f)
        }
        val top = screen.height * 0.47f - block.height / 2f
        return top.coerceIn(screen.workTop.toFloat(), maxOf(screen.workTop.toFloat(), (screen.workBottom - block.height).toFloat()))
    }

    /** 0 = previous, 1 = current, 2 = next, relative to the current block. */
    private fun slot(kind: Int, block: DeskBlock, current: DeskBlock?): Slot {
        val curTop = current?.let(::currentTop) ?: (screen.height * 0.47f)
        val curBottom = curTop + (current?.height ?: 0)
        val gap = 28 * s
        // Half size, or smaller when a tall line (Poster) leaves less room than that.
        val room = if (kind == 0) curTop - gap - screen.workTop else screen.workBottom - curBottom - gap
        val half = minOf(0.5f, maxOf(0f, room) / block.height)
        return when (kind) {
            0 -> Slot(curTop - gap - block.height * half, half, 0.32f)
            1 -> Slot(currentTop(block), 1f, 1f)
            else -> Slot(curBottom + gap, half, 0.32f)
        }
    }

    /** Where the text of [pane] sits before any dragging: left edge, width, middle height. */
    fun textArea(pane: DeskPane): Triple<Int, Int, Int> {
        val (x, width) = column(pane.right)
        return Triple(x, width, (screen.height * if (centred) 0.62f else 0.47f).toInt())
    }

    /**
     * Draws one pane. [index] is the line being sung, [spring] the eased 0..1 (it overshoots)
     * of the move into it, [stepped] true when it is the very next line, so there is a move.
     * [sinceMs] is the time since the line changed; Text messages pops its bubble by it.
     */
    fun draw(
        g: Graphics2D,
        pane: DeskPane,
        index: Int,
        positionMs: Long,
        spring: Float,
        stepped: Boolean,
        reduced: Boolean,
        sinceMs: Float = Float.MAX_VALUE,
    ) {
        val sung = index >= 0 && !lines[index].isGap
        val prev = if (index < 0) -1 else if (sung) DeskTiming.neighbour(lines, index, -1) else DeskTiming.neighbour(lines, index + 1, -1)
        val next = DeskTiming.neighbour(lines, index, 1)
        fun here(i: Int) = if (i >= 0 && onRight(i) == pane.right) i else -1
        comic?.let { comic ->
            drawn.clear()
            comic.draw(g, pane, index, positionMs, if (stepped && !reduced) sinceMs else Float.MAX_VALUE, reduced, drawn)
            return
        }
        chat?.let { chat ->
            val gone = ArrayList<Int>()
            var at = prev
            while (at >= 0 && gone.size < 3) {
                gone.add(at)
                at = DeskTiming.neighbour(lines, at, -1)
            }
            chat.draw(
                g,
                gone,
                if (sung) index else -1,
                next,
                { onRight(it) == pane.right },
                { column(onRight(it)).first - pane.x },
                { column(onRight(it)).second },
                screen.height * 0.47f - pane.y,
                if (stepped && !reduced) sinceMs else Float.MAX_VALUE,
                stepped && index > 0 && !lines[index - 1].isGap,
                positionMs,
                reduced,
            )
            return
        }
        lights?.let { lights ->
            lights.draw(
                g,
                here(prev),
                here(if (sung) index else -1),
                here(next),
                { column(onRight(it)).first - pane.x },
                { column(onRight(it)).second },
                { onRight(it) },
                screen.height * 0.47f - pane.y,
                pane.height,
                if (stepped && !reduced) spring else 1f,
                positionMs,
                reduced,
            )
            return
        }
        columns?.let { column ->
            column.draw(
                g,
                here(prev),
                here(if (sung) index else -1),
                here(next),
                { column(onRight(it)).first - pane.x },
                { column(onRight(it)).second },
                { onRight(it) },
                screen.height * 0.47f - pane.y,
                if (stepped && !reduced) spring else 1f,
                positionMs,
                reduced,
            )
            return
        }
        val current = if (sung) block(index) else null
        val t = if (stepped && !reduced) spring else 1f
        val fade = t.coerceIn(0f, 1f)

        fun side(i: Int) = centred || onRight(i) == pane.right

        fun still(i: Int, kind: Int, from: Slot?) {
            if (i < 0 || !side(i)) return
            val b = block(i)
            val to = slot(kind, b, current)
            val y = (from?.y ?: to.y) + (to.y - (from?.y ?: to.y)) * t
            val scale = (from?.scale ?: to.scale) + (to.scale - (from?.scale ?: to.scale)) * t
            val alpha = (from?.alpha ?: 0f) + (to.alpha - (from?.alpha ?: 0f)) * fade
            val x = column(onRight(i)).first + slack(i, b, scale) - pane.x - pad * scale.toDouble()
            val img = b.blurred(pad, (6 * s).toInt().coerceAtLeast(2), DeskDraw.still(b))
            DeskDraw.put(g, img, x, (y - pane.y - pad * scale).toDouble(), scale.toDouble(), alpha)
        }

        // Reflection shows the current line only.
        if (!centred) {
            val wasCurrent = if (prev >= 0 && stepped) block(prev).let { Slot(currentTop(it), 1f, 1f) } else null
            still(prev, 0, wasCurrent)
            val from = if (next >= 0 && stepped) Slot(slot(2, block(next), current).y + 40 * s, 0.5f, 0f) else null
            still(next, 2, from)
        }
        if (current == null || !side(index)) return
        val target = slot(1, current, current)
        val startY = if (centred) target.y + 24 * s else slot(2, current, current).y
        val y = startY + (target.y - startY) * t
        val scale = (if (centred) 1f else 0.5f + 0.5f * t)
        val alpha = if (t >= 1f) 1f else 0.32f + 0.68f * fade
        val (colX, _) = column(onRight(index))
        val live = DeskDraw.image(current.width + pad * 2, current.height + pad * 2)
        val lg = DeskDraw.graphics(live)
        lg.translate(pad, pad)
        DeskDraw.live(lg, current, style, positionMs, s, reduced)
        lg.dispose()
        val x = (colX + slack(index, current, scale) - pane.x - pad * scale).toDouble()
        DeskDraw.put(g, live, x, (y - pane.y - pad * scale).toDouble(), scale.toDouble(), alpha)
        if (centred) {
            val image = mirrors.getOrPut(index) { DeskDraw.mirror(current.sharp(pad, DeskDraw.still(current))) }
            val below = y - pane.y - pad + current.height + pad * 0.5f
            DeskDraw.put(g, image, x, below.toDouble(), 1.0, alpha * 0.8f)
        }
    }
}
