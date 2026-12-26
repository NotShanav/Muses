package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricLine
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt

/**
 * The still pictures in the style picker: each style's own name, drawn once by the same scene code
 * that draws the desktop lyrics. Nothing here animates.
 */
internal object DeskStylePreview {
    const val WIDTH = 440
    const val HEIGHT = 248

    private const val MARGIN = 18
    private const val START_MS = 10_000L
    private const val SUNG_MS = 12_000L

    /** What Auto can pick, shown together on its tile. */
    private val AUTO_PICKS = listOf(DeskStyle.POSTER, DeskStyle.TYPEWRITER, DeskStyle.ROOFTOP, DeskStyle.REFLECTION)

    private val drawn = java.util.concurrent.ConcurrentHashMap<DeskStyle, BufferedImage>()

    /** The picture if it has been drawn, without drawing it. */
    fun ready(style: DeskStyle): BufferedImage? = drawn[style]

    /** Drawn once per run; the settings grid and the tray share it. */
    fun picture(style: DeskStyle): BufferedImage = drawn.getOrPut(style) { render(style) }

    fun render(style: DeskStyle): BufferedImage {
        val tile = DeskDraw.image(WIDTH, HEIGHT)
        val g = DeskDraw.graphics(tile)
        g.paint = GradientPaint(0f, 0f, Color(52, 56, 86), WIDTH.toFloat(), HEIGHT.toFloat(), Color(17, 18, 28))
        g.fillRect(0, 0, WIDTH, HEIGHT)
        if (style == DeskStyle.AUTO) {
            val w = WIDTH / 2
            val h = HEIGHT / 2
            AUTO_PICKS.forEachIndexed { i, pick ->
                fit(g, words(pick, "Auto"), (i % 2) * w, (i / 2) * h, w, h)
            }
        } else {
            fit(g, words(style, style.label), 0, 0, WIDTH, HEIGHT)
        }
        g.dispose()
        return tile
    }

    /** [text] as [style] draws it while it is being sung, on a clear screen-sized picture. */
    private fun words(style: DeskStyle, text: String): BufferedImage {
        // The chat styles only look like chats with the typing dots, which need a line to follow.
        val chat = style == DeskStyle.TEXTS || style == DeskStyle.COMIC || style == DeskStyle.BUBBLES
        val lines = buildList {
            add(LyricLine(START_MS, text, sungUntilMs = SUNG_MS))
            if (chat) add(LyricLine(SUNG_MS + 5_000L, "..."))
        }
        val config = DeskConfig(pronunciation = DeskPronunciation.OFF, keepClearOfClock = false)
        val screen = DeskScreen(1919, 1079, 0, 1079)
        // Drawn at twice the size, then scaled down, so the small tile stays sharp.
        val scene = DeskScene(lines, null, style, config, screen, 2f)
        val full = DeskDraw.image(screen.width, screen.height)
        val g = DeskDraw.graphics(full)
        val pane = DeskPane(0, screen.width, 0, screen.height, false, style == DeskStyle.REFLECTION)
        // Comic styles stop just short of the end, so the colour of the syllable being sung shows,
        // and keep their hand-drawn wobble. The others are shown fully sung and at rest.
        val at = if (style.isComic) SUNG_MS - 1L else SUNG_MS
        scene.draw(g, pane, 0, at, 1f, false, !style.isComic)
        g.dispose()
        return full
    }

    /** The painted part of [image]; faint shadow and glow edges do not count. */
    private fun painted(image: BufferedImage): Rectangle {
        val pixels = (image.raster.dataBuffer as DataBufferInt).data
        var left = image.width
        var right = -1
        var top = image.height
        var bottom = -1
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (pixels[y * image.width + x] ushr 24 <= 28) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return if (right < 0) Rectangle(0, 0, image.width, image.height)
        else Rectangle(left, top, right - left + 1, bottom - top + 1)
    }

    /**
     * Centres what [source] painted in a box. The whole picture is drawn, clipped to the box, so a
     * glow is not cut square. It shrinks by halves first so thin strokes do not break up.
     */
    private fun fit(g: Graphics2D, source: BufferedImage, x: Int, y: Int, width: Int, height: Int) {
        val part = painted(source)
        var scale = minOf(
            (width - MARGIN * 2).toDouble() / part.width,
            (height - MARGIN * 2).toDouble() / part.height,
        ).coerceAtMost(1.25)
        var middleX = part.centerX
        var middleY = part.centerY
        var picture = source
        while (scale < 0.5) {
            val half = DeskDraw.image(picture.width / 2, picture.height / 2)
            val h = DeskDraw.graphics(half)
            h.drawImage(picture, 0, 0, half.width, half.height, null)
            h.dispose()
            middleX *= half.width.toDouble() / picture.width
            middleY *= half.height.toDouble() / picture.height
            picture = half
            scale *= 2.0
        }
        val box = g.create() as Graphics2D
        box.clipRect(x, y, width, height)
        DeskDraw.put(box, picture, x + width / 2.0 - middleX * scale, y + height / 2.0 - middleY * scale, scale, 1f)
        box.dispose()
    }
}
