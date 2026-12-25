package com.music.muses.desktop

import androidx.compose.ui.graphics.toAwtImage
import java.awt.*
import java.awt.event.*
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import javax.swing.*
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking

/** The tray menu, drawn by us: artwork header, transport buttons, then every other entry. Swing thread only. */
internal object DesktopTrayPopup {
    @Volatile var artUrl: String? = null

    private const val W = 280
    private const val PAD = 8
    private const val HEAD = 68
    private const val TRANSPORT = 48
    private const val ROW = 36
    private const val LINE = 11

    private var window: JDialog? = null
    private var art: BufferedImage? = null
    private var artFor: String? = null
    private val open = mutableSetOf<String>()
    private var hover: Point? = null
    private var shown = 0f
    private var seen = 0
    private var anchor = Point()
    private val hits = mutableListOf<Pair<Rectangle, () -> Unit>>()

    private val iconFamily by lazy {
        val all = GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
        if ("Segoe Fluent Icons" in all) "Segoe Fluent Icons" else "Segoe MDL2 Assets"
    }

    private class Row(
        val label: String = "",
        val glyph: String = "",
        val line: Boolean = false,
        val enabled: Boolean = true,
        val indent: Int = 0,
        val trail: String = "",
        val click: () -> Unit = {},
    )

    private val canvas = object : JComponent() {
        override fun paintComponent(graphics: Graphics) {
            val g = graphics.create() as Graphics2D
            try { draw(g) } finally { g.dispose() }
        }
    }

    private val ticker = Timer(16) {
        val changed = seen != DesktopTrayMenu.revision()
        if (changed) layout()
        if (shown < 1f) shown = (shown + 0.11f).coerceAtMost(1f)
        canvas.repaint()
    }

    init {
        val mouse = object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) { hover = e.point; canvas.repaint() }
            override fun mouseExited(e: MouseEvent) { hover = null; canvas.repaint() }
            override fun mouseReleased(e: MouseEvent) { hits.firstOrNull { it.first.contains(e.point) }?.second?.invoke() }
        }
        canvas.addMouseListener(mouse)
        canvas.addMouseMotionListener(mouse)
        canvas.registerKeyboardAction({ hide() }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW)
    }

    fun show() {
        anchor = MouseInfo.getPointerInfo()?.location ?: return
        val dialog = window ?: JDialog(null as Frame?).apply {
            isUndecorated = true
            isAlwaysOnTop = true
            type = java.awt.Window.Type.UTILITY
            runCatching { background = Color(0, 0, 0, 0) }
            contentPane = canvas
            canvas.isOpaque = false
            addWindowFocusListener(object : WindowAdapter() {
                override fun windowLostFocus(e: WindowEvent) = DesktopTrayPopup.hide()
            })
            window = this
        }
        open.clear()
        hover = null
        shown = 0f
        layout()
        dialog.isVisible = true
        dialog.toFront()
        dialog.requestFocus()
        ticker.start()
    }

    fun hide() {
        ticker.stop()
        window?.isVisible = false
    }

    private fun run(action: (() -> Unit)?) {
        hide()
        action?.let { EventQueue.invokeLater(it) }
    }

    private fun glyph(icon: String?) = when (icon) {
        "preferences-system" -> "\uE713"
        "application-exit" -> "\uE7E8"
        "web-browser" -> "\uE774"
        "phone" -> "\uE8EA"
        "go-next" -> "\uE76C"
        else -> "\uE8A7"
    }

    private fun rows(): List<Row> = buildList {
        fun sub(item: DeskTrayItem, key: String, indent: Int) {
            val folder = item.children.isNotEmpty()
            add(Row(
                label = item.label,
                glyph = if (item.checked) "\uE73E" else if (indent == 0) "\uE8D6" else "",
                indent = indent,
                trail = if (!folder) "" else if (key in open) "\uE70D" else "\uE76C",
                click = {
                    if (folder) {
                        if (!open.remove(key)) open.add(key)
                        layout()
                    } else run(item.action)
                },
            ))
            if (folder && key in open) item.children.forEach { sub(it, "$key/${it.label}", indent + 1) }
        }
        DesktopTrayMenu.items().drop(1).forEach { e ->
            val item = e.submenu
            when {
                item != null -> sub(item, item.label, 0)
                e.separator -> if (lastOrNull()?.line != true) add(Row(line = true))
                e.id !in DesktopTrayMenu.TRANSPORT_IDS ->
                    add(Row(e.label, glyph(e.icon), enabled = e.enabled, click = { run(e.action) }))
            }
        }
    }

    private fun hasTransport() = DesktopTrayMenu.items().any { it.id in DesktopTrayMenu.TRANSPORT_IDS }

    /** Sizes the window to its rows and keeps it on the screen the tray was clicked on. */
    private fun layout() {
        seen = DesktopTrayMenu.revision()
        loadArt()
        val dialog = window ?: return
        val height = PAD * 2 + HEAD + (if (hasTransport()) TRANSPORT else 0) + rows().sumOf { if (it.line) LINE else ROW }
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            .map { it.defaultConfiguration }.firstOrNull { it.bounds.contains(anchor) }
            ?: dialog.graphicsConfiguration
        val inset = Toolkit.getDefaultToolkit().getScreenInsets(screen)
        val b = screen.bounds
        val x = (anchor.x - W / 2).coerceIn(b.x + inset.left + 8, maxOf(b.x + inset.left + 8, b.x + b.width - inset.right - W - 8))
        val y = (anchor.y - height - 8).coerceIn(b.y + inset.top + 8, maxOf(b.y + inset.top + 8, b.y + b.height - inset.bottom - height - 8))
        dialog.setBounds(x, y, W, height)
        dialog.validate()
    }

    private fun loadArt() {
        val url = artUrl
        if (url == artFor) return
        artFor = url
        art = null
        thread(isDaemon = true) {
            val loaded = runCatching { runBlocking { DesktopArtworkCache.load(url) }?.toAwtImage() }.getOrNull()
            EventQueue.invokeLater { if (artFor == url) { art = loaded; canvas.repaint() } }
        }
    }

    private fun Graphics2D.text(value: String, x: Int, y: Int, width: Int, size: Int, style: Int, color: Color) {
        var f = Font("Segoe UI", style, size)
        // The logical font carries the fallbacks for other scripts.
        if (f.canDisplayUpTo(value) != -1) f = Font(Font.DIALOG, style, size)
        font = f
        this.color = color
        var out = value
        while (out.length > 1 && fontMetrics.stringWidth(if (out == value) out else "$out…") > width) out = out.dropLast(1)
        drawString(if (out == value) out else "$out…", x, y)
    }

    private fun Graphics2D.icon(value: String, cx: Int, cy: Int, size: Int, color: Color) {
        font = Font(iconFamily, Font.PLAIN, size)
        this.color = color
        drawString(value, cx - fontMetrics.stringWidth(value) / 2, cy + size / 2)
    }

    private fun Graphics2D.wash(r: Rectangle) {
        if (hover?.let(r::contains) != true) return
        color = Color(255, 255, 255, 22)
        fillRoundRect(r.x, r.y, r.width, r.height, 10, 10)
    }

    private fun draw(g: Graphics2D) {
        hits.clear()
        val w = canvas.width
        val h = canvas.height
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val eased = 1f - (1f - shown) * (1f - shown)
        g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, eased)
        g.translate(0.0, (1f - eased) * 10.0)

        val card = RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 22f, 22f)
        g.paint = GradientPaint(0f, 0f, Color(44, 32, 40), 0f, 140f, Color(28, 28, 32))
        g.fill(card)
        g.color = Color(255, 255, 255, 34)
        g.draw(card)

        val white = Color(240, 240, 244)
        val grey = Color(165, 165, 175)
        val dim = Color(105, 105, 114)

        val title = DesktopTrayMenu.items().firstOrNull()?.label.orEmpty()
        val split = title.lastIndexOf(" — ")
        val box = RoundRectangle2D.Float(16f, 16f, 48f, 48f, 10f, 10f)
        val clip = g.clip
        g.color = Color(255, 255, 255, 18)
        g.fill(box)
        val image = art
        if (image != null) {
            g.clip(box)
            val side = minOf(image.width, image.height)
            val sx = (image.width - side) / 2
            val sy = (image.height - side) / 2
            g.drawImage(image, 16, 16, 64, 64, sx, sy, sx + side, sy + side, null)
            g.clip = clip
        } else g.icon("\uE8D6", 40, 40, 20, grey)
        if (split > 0) {
            g.text(title.substring(0, split), 76, 36, w - 92, 14, Font.BOLD, white)
            g.text(title.substring(split + 3), 76, 56, w - 92, 12, Font.PLAIN, grey)
        } else g.text(title, 76, 45, w - 92, 14, Font.BOLD, white)

        var y = PAD + HEAD
        if (hasTransport()) {
            val byId = DesktopTrayMenu.items().associateBy { it.id }
            val ids = DesktopTrayMenu.TRANSPORT_IDS
            val playing = DesktopTrayMenu.playing()
            listOf("\uE892", if (playing) "\uE769" else "\uE768", "\uE893").forEachIndexed { i, mark ->
                val r = Rectangle(w / 2 - 22 + (i - 1) * 64, y + 2, 44, 40)
                g.wash(r)
                g.icon(mark, r.x + 22, r.y + 20, if (i == 1) 22 else 17, white)
                // Transport leaves the popup open.
                byId[ids[i]]?.action?.let { hits.add(r to { EventQueue.invokeLater(it) }) }
            }
            y += TRANSPORT
        }
        for (row in rows()) {
            if (row.line) {
                g.color = Color(255, 255, 255, 28)
                g.drawLine(16, y + LINE / 2, w - 16, y + LINE / 2)
                y += LINE
                continue
            }
            val r = Rectangle(PAD, y, w - PAD * 2, ROW)
            val color = if (row.enabled) white else dim
            if (row.enabled) {
                g.wash(r)
                hits.add(r to row.click)
            }
            val x = 26 + row.indent * 18
            if (row.glyph.isNotEmpty()) g.icon(row.glyph, x, y + ROW / 2, 15, color)
            g.text(row.label, x + 18, y + 23, w - x - 52, 13, Font.PLAIN, color)
            if (row.trail.isNotEmpty()) g.icon(row.trail, w - 26, y + ROW / 2, 11, grey)
            y += ROW
        }
    }
}
