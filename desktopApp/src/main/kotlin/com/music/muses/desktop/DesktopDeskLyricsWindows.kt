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
 * The desktop layer: click-through layered top-level windows kept just above the desktop window
 * and therefore behind every app.
 *
 * They are not children of Progman: on Windows build 26300 such a child reports visible and
 * accepts its bitmap, yet is never painted. Everything here runs on the one desktop-lyrics
 * thread, which also pumps its messages.
 */
internal object DeskWin {
    interface EnumProc : StdCallLibrary.StdCallCallback {
        fun callback(window: Pointer?, data: Pointer?): Boolean
    }

    interface User32 : StdCallLibrary {
        fun EnumWindows(proc: EnumProc, data: Pointer?): Boolean
        fun FindWindow(className: String?, title: String?): Pointer?
        fun GetWindow(window: Pointer, command: Int): Pointer?
        fun GetAsyncKeyState(key: Int): Short
        fun GetCursorPos(point: Pointer): Boolean
        fun WindowFromPoint(point: Long): Pointer?
        fun GetAncestor(window: Pointer, flags: Int): Pointer?
        fun DisableProcessWindowsGhosting()
        fun MsgWaitForMultipleObjects(count: Int, handles: Pointer?, all: Boolean, millis: Int, mask: Int): Int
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

    private const val WS_POPUP = 0x80000000.toInt()
    private const val WS_DISABLED = 0x08000000 // never activated, never takes input
    private const val EX_TOPMOST = 0x00000008
    private const val EX_TOOLWINDOW = 0x00000080 // no taskbar button, not in Alt+Tab
    private const val EX_LAYERED = 0x00080000
    private const val EX_TRANSPARENT = 0x00000020
    private const val EX_NOACTIVATE = 0x08000000
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_NOZORDER = 0x0004

    /** Our own open windows. Only the lyrics thread touches this. */
    private val own = HashSet<Pointer>()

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

    /**
     * Stops Windows swapping a slow window for a "Not responding" copy. That copy has no
     * transparency, so the layer turns black. Applies to the whole process.
     */
    fun noGhosting() = user.DisableProcessWindowsGhosting()

    /** Sleeps up to [millis], waking early when Windows has a message for this thread. */
    fun rest(millis: Long) {
        user.MsgWaitForMultipleObjects(0, null, false, millis.toInt(), 0x04FF)
    }

    fun keyDown(key: Int): Boolean = user.GetAsyncKeyState(key).toInt() and 0x8000 != 0

    fun cursor(): Pair<Int, Int> {
        val point = Memory(8).apply { clear() }
        user.GetCursorPos(point)
        return point.getInt(0) to point.getInt(4)
    }

    /** True when nothing but the desktop is under [at]; our own windows are click-through. */
    fun overDesktop(at: Pair<Int, Int>): Boolean {
        val packed = (at.second.toLong() shl 32) or (at.first.toLong() and 0xFFFFFFFFL)
        val window = user.WindowFromPoint(packed) ?: return true
        val root = user.GetAncestor(window, 2) ?: window
        val name = CharArray(64)
        return String(name, 0, user.GetClassName(root, name, name.size)) in setOf("Progman", "WorkerW")
    }

    /** One pane's window and its bitmap. */
    class Layer private constructor(
        private val window: Pointer,
        private val dc: Pointer,
        private val bitmap: Pointer,
        private val bits: Pointer,
        val pane: DeskPane,
    ) {
        val hostName = "desktop (separate window)"

        private var shown = false

        /** How far the listener has dragged this layer from where its style puts it. */
        var dx = 0
            private set
        var dy = 0
            private set

        /** The screen area the window covers now. */
        fun area(): DeskPane = pane.copy(x = pane.x + dx, y = pane.y + dy)

        fun moveTo(x: Int, y: Int) {
            dx = x
            dy = y
            place()
        }

        fun alive(): Boolean = user.IsWindow(window)

        /**
         * Keeps the window directly above the desktop. "Show desktop" raises the desktop over
         * other windows, so a plain send-to-bottom would hide the lyrics there.
         */
        fun place() {
            val desktop = user.FindWindow("Progman", null)
            var above = desktop?.let { user.GetWindow(it, 3) } // GW_HWNDPREV
            var placed = false
            while (above != null && above in own) {
                if (above == window) placed = true
                above = user.GetWindow(above, 3)
            }
            val after = when {
                desktop == null -> Pointer.createConstant(1) // HWND_BOTTOM
                // Never follow a topmost window: that would make this one topmost too.
                above == null || user.GetWindowLong(above, -20) and EX_TOPMOST != 0 -> null // HWND_TOP
                else -> above
            }
            val order = if (placed) SWP_NOZORDER else 0
            user.SetWindowPos(window, after, pane.x + dx, pane.y + dy, pane.width, pane.height, SWP_NOACTIVATE or order)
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
            own.remove(window)
            if (user.IsWindow(window)) user.DestroyWindow(window)
            gdi.DeleteDC(dc)
            gdi.DeleteObject(bitmap)
        }

        companion object {
            fun open(pane: DeskPane): Layer? {
                val window = user.CreateWindowEx(
                    EX_LAYERED or EX_TRANSPARENT or EX_NOACTIVATE or EX_TOOLWINDOW, "Static", "Muses desktop lyrics",
                    WS_POPUP or WS_DISABLED, pane.x, pane.y, pane.width, pane.height, null, null, null, null,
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
                own.add(window)
                return Layer(window, dc, bitmap, bits.value, pane).also { it.place() }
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
                if (window == null) return true
                val name = CharArray(64)
                val kind = String(name, 0, user.GetClassName(window, name, name.size))
                // Top to bottom: anything below the desktop cannot cover it.
                if (kind == "Progman") return false
                if (!user.IsWindowVisible(window) || user.IsIconic(window)) return true
                if (user.GetWindowLong(window, -20) and EX_TRANSPARENT != 0) return true
                val cloaked = IntByReference()
                dwm.DwmGetWindowAttribute(window, 14, cloaked, 4)
                if (cloaked.value != 0) return true
                if (kind in setOf("WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd")) return true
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
