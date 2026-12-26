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
    private const val GAP = 6
    private const val COLUMNS = 4
    private const val TILE_W = 88
    private const val TILE_H = 50
    private const val CELL = 56
    private const val TITLE = 17
    private const val LEAF = 26
    private const val SIDE = 20 + COLUMNS * TILE_W + (COLUMNS - 1) * 6

    private var window: JDialog? = null
    private var art: BufferedImage? = null
    private var artFor: String? = null
    private var flyout = false
    private var onLeft = true
    private var loading = false
    private var menuHeight = 0
    private var menuAt = Point()
    private var sideAt = Point()
    private var origin = Point()
    private val pictures = java.util.concurrent.ConcurrentHashMap<DeskStyle, BufferedImage>()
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
        flyout = false
        loadPictures()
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
        DesktopTrayMenu.items().drop(1).forEach { e ->
            val item = e.submenu
            when {
                // A submenu opens beside the menu, so the menu itself never grows.
                item != null -> add(Row(
                    label = item.label,
                    glyph = "\uE8D6",
                    trail = if (onLeft) "\uE76B" else "\uE76C",
                    click = { flyout = !flyout; layout() },
                ))
                e.separator -> if (lastOrNull()?.line != true) add(Row(line = true))
                e.id !in DesktopTrayMenu.TRANSPORT_IDS ->
                    add(Row(e.label, glyph(e.icon), enabled = e.enabled, click = { run(e.action) }))
            }
        }
    }

    private fun submenu(): DeskTrayItem? = DesktopTrayMenu.items().firstNotNullOfOrNull { it.submenu }

    private fun style(item: DeskTrayItem): DeskStyle? = DeskStyle.entries.firstOrNull { it.label == item.label }

    private fun gridRows(group: DeskTrayItem) = (group.children.count { style(it) != null } + COLUMNS - 1) / COLUMNS

    private fun sideHeight(item: DeskTrayItem): Int = PAD * 2 + item.children.sumOf { child ->
        when {
            child.children.isEmpty() -> LEAF
            child.children.any { style(it) != null } ->
                TITLE + gridRows(child) * CELL + child.children.count { style(it) == null } * LEAF
            else -> TITLE + LEAF
        }
    }

    private fun hasTransport() = DesktopTrayMenu.items().any { it.id in DesktopTrayMenu.TRANSPORT_IDS }

    /** Sizes the window to its rows and keeps it on the screen the tray was clicked on. */
    private fun layout() {
        seen = DesktopTrayMenu.revision()
        loadArt()
        val dialog = window ?: return
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            .map { it.defaultConfiguration }.firstOrNull { it.bounds.contains(anchor) }
            ?: dialog.graphicsConfiguration
        val inset = Toolkit.getDefaultToolkit().getScreenInsets(screen)
        val b = screen.bounds
        dialog.bounds = arrange(Rectangle(
            b.x + inset.left, b.y + inset.top,
            b.width - inset.left - inset.right, b.height - inset.top - inset.bottom,
        ))
        dialog.validate()
    }

    /** The window's bounds inside [area]: the menu stays put and the side panel goes where there is room. */
    private fun arrange(area: Rectangle): Rectangle {
        val x = (anchor.x - W / 2).coerceIn(area.x + 8, maxOf(area.x + 8, area.x + area.width - W - 8))
        // Right if it fits, otherwise whichever side is roomier.
        val after = area.x + area.width - (x + W)
        onLeft = after < SIDE + GAP + 8 && x - area.x > after
        menuHeight = PAD * 2 + HEAD + (if (hasTransport()) TRANSPORT else 0) + rows().sumOf { if (it.line) LINE else ROW }
        val item = if (flyout) submenu() else null
        val sideHeight = item?.let(::sideHeight) ?: 0
        val width = if (item == null) W else W + GAP + SIDE
        val height = maxOf(menuHeight, sideHeight)
        val bottom = (anchor.y - 8).coerceIn(
            minOf(area.y + 8 + height, area.y + area.height - 8),
            area.y + area.height - 8,
        )
        val left = (if (item != null && onLeft) x - GAP - SIDE else x)
            .coerceIn(area.x, maxOf(area.x, area.x + area.width - width))
        menuAt = Point(if (item != null && onLeft) SIDE + GAP else 0, height - menuHeight)
        sideAt = Point(if (onLeft) 0 else W + GAP, height - sideHeight)
        return Rectangle(left, bottom - height, width, height)
    }

    private fun loadPictures() {
        if (loading) return
        loading = true
        thread(isDaemon = true) {
            DeskStyle.entries.forEach { style ->
                runCatching {
                    val small = BufferedImage(TILE_W * 2, TILE_H * 2, BufferedImage.TYPE_INT_ARGB)
                    val g = small.createGraphics()
                    g.drawImage(DeskStylePreview.picture(style).getScaledInstance(small.width, small.height, Image.SCALE_SMOOTH), 0, 0, null)
                    g.dispose()
                    pictures[style] = small
                }
            }
        }
    }

    /** Desktop lyrics beside the menu: styles as a small grid, other choices as chips. */
    private fun drawSide(g: Graphics2D, item: DeskTrayItem, white: Color, grey: Color) {
        card(g, SIDE, sideHeight(item))
        val accent = Color(0xFF, 0xB4, 0x8F)
        // Picking keeps the panel open, so styles can be tried one after another.
        fun pick(r: Rectangle, choice: DeskTrayItem) {
            g.wash(r)
            choice.action?.let { action -> hit(r) { EventQueue.invokeLater(action) } }
        }
        fun leaf(choice: DeskTrayItem, label: String, y: Int) {
            pick(Rectangle(PAD, y, SIDE - PAD * 2, LEAF), choice)
            if (choice.checked) g.icon("\uE73E", 22, y + LEAF / 2, 11, accent)
            g.text(label, 36, y + 17, SIDE - 50, 12, Font.PLAIN, white)
        }
        var y = PAD
        item.children.forEach { child ->
            if (child.children.isEmpty()) {
                val state = child.label == "On" || child.label == "Off"
                leaf(child, if (state) "${item.label}: ${child.label}" else child.label, y)
                y += LEAF
                return@forEach
            }
            g.text(child.label, 12, y + 13, SIDE - 24, 10, Font.BOLD, grey)
            y += TITLE
            val styles = child.children.filter { style(it) != null }
            if (styles.isEmpty()) {
                var x = 10
                child.children.forEach { choice ->
                    g.font = Font("Segoe UI", Font.PLAIN, 11)
                    val r = Rectangle(x, y + 2, g.fontMetrics.stringWidth(choice.label) + 20, LEAF - 5)
                    g.color = if (choice.checked) Color(0xFF, 0xB4, 0x8F, 60) else Color(255, 255, 255, 14)
                    g.fillRoundRect(r.x, r.y, r.width, r.height, r.height, r.height)
                    pick(r, choice)
                    g.text(choice.label, x + 10, r.y + 15, r.width, 11, Font.PLAIN, if (choice.checked) accent else white)
                    x += r.width + 6
                }
                y += LEAF
                return@forEach
            }
            styles.forEachIndexed { i, choice ->
                val x = 10 + (i % COLUMNS) * (TILE_W + 6)
                val top = y + (i / COLUMNS) * CELL
                val shape = RoundRectangle2D.Float(x.toFloat(), top.toFloat(), TILE_W.toFloat(), TILE_H.toFloat(), 10f, 10f)
                val clip = g.clip
                g.color = Color(255, 255, 255, 16)
                g.fill(shape)
                g.clip(shape)
                style(choice)?.let { pictures[it] }?.let { g.drawImage(it, x, top, TILE_W, TILE_H, null) }
                g.clip = clip
                if (choice.checked) {
                    val stroke = g.stroke
                    g.stroke = BasicStroke(2.5f)
                    g.color = accent
                    g.draw(shape)
                    g.stroke = stroke
                }
                pick(Rectangle(x, top, TILE_W, TILE_H), choice)
            }
            y += gridRows(child) * CELL
            child.children.filter { style(it) == null }.forEach { leaf(it, it.label, y); y += LEAF }
        }
    }

    private fun card(g: Graphics2D, w: Int, h: Int) {
        val card = RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 22f, 22f)
        g.paint = GradientPaint(0f, 0f, Color(44, 32, 40), 0f, 140f, Color(28, 28, 32))
        g.fill(card)
        g.color = Color(255, 255, 255, 34)
        g.draw(card)
    }

    private fun hit(r: Rectangle, action: () -> Unit) {
        hits.add(Rectangle(r.x + origin.x, r.y + origin.y, r.width, r.height) to action)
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
        if (hover?.let { r.contains(it.x - origin.x, it.y - origin.y) } != true) return
        color = Color(255, 255, 255, 22)
        fillRoundRect(r.x, r.y, r.width, r.height, 10, 10)
    }

    private fun draw(g: Graphics2D) {
        hits.clear()
        val w = W
        val h = menuHeight
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        val eased = 1f - (1f - shown) * (1f - shown)
        g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, eased)
        g.translate(0.0, (1f - eased) * 10.0)

        val white = Color(240, 240, 244)
        val grey = Color(165, 165, 175)
        val dim = Color(105, 105, 114)

        val item = if (flyout) submenu() else null
        if (item != null) {
            origin = sideAt
            val side = g.create() as Graphics2D
            side.translate(origin.x, origin.y)
            drawSide(side, item, white, grey)
            side.dispose()
        }
        origin = menuAt
        g.translate(origin.x, origin.y)
        card(g, w, h)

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
                byId[ids[i]]?.action?.let { hit(r) { EventQueue.invokeLater(it) } }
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
                hit(r, row.click)
            }
            val x = 26 + row.indent * 18
            if (row.glyph.isNotEmpty()) g.icon(row.glyph, x, y + ROW / 2, 15, color)
            g.text(row.label, x + 18, y + 23, w - x - 52, 13, Font.PLAIN, color)
            if (row.trail.isNotEmpty()) g.icon(row.trail, w - 26, y + ROW / 2, 11, grey)
            y += ROW
        }
    }
}
