package com.music.muses.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt

/**
 * The wallpaper layer: click-through layered child windows behind the desktop icons.
 *
 * Windows 11 24H2 keeps the icon view and WorkerW inside Progman, so the window is a child of
 * Progman placed directly under the icons. Older builds take a child of the wallpaper WorkerW.
 * Everything here runs on the one desktop-lyrics thread, which also pumps its messages.
 */
internal object DeskWin {
    interface EnumProc : StdCallLibrary.StdCallCallback {
        fun callback(window: Pointer?, data: Pointer?): Boolean
    }

    interface User32 : StdCallLibrary {
        fun FindWindow(className: String?, title: String?): Pointer?
        fun FindWindowEx(parent: Pointer?, after: Pointer?, className: String?, title: String?): Pointer?
        fun SendMessageTimeout(window: Pointer, message: Int, w: Pointer?, l: Pointer?, flags: Int, timeout: Int, result: PointerByReference?): Pointer?
        fun EnumWindows(proc: EnumProc, data: Pointer?): Boolean
        fun CreateWindowEx(ex: Int, className: String, title: String?, style: Int, x: Int, y: Int, w: Int, h: Int, parent: Pointer?, menu: Pointer?, instance: Pointer?, param: Pointer?): Pointer?
        fun DestroyWindow(window: Pointer): Boolean
        fun IsWindow(window: Pointer): Boolean
        fun IsWindowVisible(window: Pointer): Boolean
        fun IsIconic(window: Pointer): Boolean
        fun GetWindowRect(window: Pointer, rect: IntArray): Boolean
        fun GetWindowLong(window: Pointer, index: Int): Int
        fun GetClassName(window: Pointer, out: CharArray, max: Int): Int
        fun SetWindowPos(window: Pointer, after: Pointer?, x: Int, y: Int, w: Int, h: Int, flags: Int): Boolean
        fun ShowWindow(window: Pointer, command: Int): Boolean
        fun UpdateLayeredWindow(window: Pointer, screenDc: Pointer?, position: Pointer?, size: Pointer, sourceDc: Pointer, source: Pointer, key: Int, blend: Pointer, flags: Int): Boolean
        fun PeekMessage(message: Pointer, window: Pointer?, min: Int, max: Int, remove: Int): Boolean
        fun TranslateMessage(message: Pointer): Boolean
        fun DispatchMessage(message: Pointer): Pointer?
        fun GetSystemMetrics(index: Int): Int
        fun SystemParametersInfo(action: Int, param: Int, out: Pointer, flags: Int): Boolean
    }

    interface Gdi32 : StdCallLibrary {
        fun CreateCompatibleDC(dc: Pointer?): Pointer?
        fun CreateDIBSection(dc: Pointer?, info: Pointer, usage: Int, bits: PointerByReference, section: Pointer?, offset: Int): Pointer?
        fun SelectObject(dc: Pointer, thing: Pointer): Pointer?
        fun DeleteDC(dc: Pointer): Boolean
        fun DeleteObject(thing: Pointer): Boolean
    }

    interface Shell32 : StdCallLibrary {
        fun SHQueryUserNotificationState(state: IntByReference): Int
    }

    interface Dwm : StdCallLibrary {
        fun DwmGetWindowAttribute(window: Pointer, attribute: Int, out: IntByReference, size: Int): Int
    }

    private val user by lazy { Native.load("user32", User32::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    private val gdi by lazy { Native.load("gdi32", Gdi32::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    private val shell by lazy { Native.load("shell32", Shell32::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    private val dwm by lazy { Native.load("dwmapi", Dwm::class.java, W32APIOptions.DEFAULT_OPTIONS) }

    private const val WS_CHILD = 0x40000000
    private const val EX_LAYERED = 0x00080000
    private const val EX_TRANSPARENT = 0x00000020
    private const val EX_NOACTIVATE = 0x08000000
    private const val EX_NOREDIRECTION = 0x00200000
    private const val SWP_NOACTIVATE = 0x0010

    private class Host(val parent: Pointer, val icons: Pointer?, val name: String)

    fun screen(): DeskScreen {
        val width = user.GetSystemMetrics(0)
        val height = user.GetSystemMetrics(1)
        val rect = Memory(16)
        // SPI_GETWORKAREA: the screen less the taskbar.
        val ok = user.SystemParametersInfo(0x0030, 0, rect, 0)
        return DeskScreen(width, height, if (ok) rect.getInt(4) else 0, if (ok) rect.getInt(12) else height - 48)
    }

    fun animationsOff(): Boolean {
        val value = Memory(4)
        return user.SystemParametersInfo(0x1042, 0, value, 0) && value.getInt(0) == 0
    }

    private fun findHost(): Host? {
        val progman = user.FindWindow("Progman", null) ?: return null
        // Asks the shell to create the wallpaper WorkerW.
        user.SendMessageTimeout(progman, 0x052C, Pointer.createConstant(0xD), Pointer.createConstant(1), 0, 1000, PointerByReference())
        val icons = user.FindWindowEx(progman, null, "SHELLDLL_DefView", null)
        if (icons != null && user.GetWindowLong(progman, -20) and EX_NOREDIRECTION != 0) {
            return Host(progman, icons, "Windows 11 24H2 desktop")
        }
        var worker: Pointer? = null
        user.EnumWindows(object : EnumProc {
            override fun callback(window: Pointer?, data: Pointer?): Boolean {
                if (window != null && user.FindWindowEx(window, null, "SHELLDLL_DefView", null) != null) {
                    worker = user.FindWindowEx(null, window, "WorkerW", null)
                }
                return true
            }
        }, null)
        worker?.let { return Host(it, null, "wallpaper WorkerW") }
        return if (icons != null) Host(progman, icons, "Progman fallback") else null
    }

    /** One pane's window and its bitmap. */
    class Layer private constructor(
        private val window: Pointer,
        private val icons: Pointer?,
        private val dc: Pointer,
        private val bitmap: Pointer,
        private val bits: Pointer,
        val pane: DeskPane,
        val hostName: String,
    ) {
        private var shown = false

        fun alive(): Boolean = user.IsWindow(window)

        /** Keeps the window just under the icons. */
        fun place() {
            user.SetWindowPos(
                window, icons, pane.x - user.GetSystemMetrics(76), pane.y - user.GetSystemMetrics(77),
                pane.width, pane.height, SWP_NOACTIVATE,
            )
        }

        fun show(image: BufferedImage): Boolean {
            val pixels = (image.raster.dataBuffer as DataBufferInt).data
            bits.write(0, pixels, 0, pixels.size)
            val size = Memory(8).apply { setInt(0, pane.width); setInt(4, pane.height) }
            val origin = Memory(8).apply { clear() }
            val blend = Memory(4).apply { setByte(0, 0); setByte(1, 0); setByte(2, 255.toByte()); setByte(3, 1) }
            val ok = user.UpdateLayeredWindow(window, null, null, size, dc, origin, 0, blend, 2)
            if (ok && !shown) {
                user.ShowWindow(window, 8)
                shown = true
            }
            return ok
        }

        fun hide() {
            if (shown) user.ShowWindow(window, 0)
            shown = false
        }

        fun close() {
            if (user.IsWindow(window)) user.DestroyWindow(window)
            gdi.DeleteDC(dc)
            gdi.DeleteObject(bitmap)
        }

        companion object {
            fun open(pane: DeskPane): Layer? {
                val host = findHost() ?: return null
                val window = user.CreateWindowEx(
                    EX_LAYERED or EX_TRANSPARENT or EX_NOACTIVATE, "Static", "Muses desktop lyrics",
                    WS_CHILD, 0, 0, pane.width, pane.height, host.parent, null, null, null,
                ) ?: return null
                val info = Memory(44).apply {
                    clear()
                    setInt(0, 40)
                    setInt(4, pane.width)
                    setInt(8, -pane.height) // top-down
                    setShort(12, 1)
                    setShort(14, 32)
                }
                val dc = gdi.CreateCompatibleDC(null)
                val bits = PointerByReference()
                val bitmap = gdi.CreateDIBSection(null, info, 0, bits, null, 0)
                if (dc == null || bitmap == null) {
                    user.DestroyWindow(window)
                    return null
                }
                gdi.SelectObject(dc, bitmap)
                return Layer(window, host.icons, dc, bitmap, bits.value, pane, host.name).also { it.place() }
            }
        }
    }

    fun pump() {
        val message = Memory(64)
        while (user.PeekMessage(message, null, 0, 0, 1)) {
            user.TranslateMessage(message)
            user.DispatchMessage(message)
        }
    }

    /** A fullscreen game, video or presentation is running. */
    fun fullscreen(): Boolean {
        val state = IntByReference()
        return shell.SHQueryUserNotificationState(state) == 0 && state.value in 2..4
    }

    /** The visible windows that could hide the desktop. */
    fun windowRects(): List<IntArray> {
        val out = ArrayList<IntArray>()
        user.EnumWindows(object : EnumProc {
            override fun callback(window: Pointer?, data: Pointer?): Boolean {
                if (window == null || !user.IsWindowVisible(window) || user.IsIconic(window)) return true
                if (user.GetWindowLong(window, -20) and EX_TRANSPARENT != 0) return true
                val cloaked = IntByReference()
                dwm.DwmGetWindowAttribute(window, 14, cloaked, 4)
                if (cloaked.value != 0) return true
                val name = CharArray(64)
                val length = user.GetClassName(window, name, name.size)
                if (String(name, 0, length) in setOf("Progman", "WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd")) return true
                val rect = IntArray(4)
                if (user.GetWindowRect(window, rect)) out.add(rect)
                return true
            }
        }, null)
        return out
    }

    /** Whether one window covers nearly all of the text area of [pane]. */
    fun covered(pane: DeskPane, windows: List<IntArray>): Boolean {
        val area = pane.width.toLong() * pane.height
        return windows.any { r ->
            val w = minOf(r[2], pane.x + pane.width) - maxOf(r[0], pane.x)
            val h = minOf(r[3], pane.y + pane.height) - maxOf(r[1], pane.y)
            w > 0 && h > 0 && w.toLong() * h >= area * 9 / 10
        }
    }
}
