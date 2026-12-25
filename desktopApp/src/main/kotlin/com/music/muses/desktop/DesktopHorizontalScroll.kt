package com.music.muses.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.WPARAM
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** `horizontalScroll` that a plain mouse can use: the wheel moves it sideways, and so does a drag. */
internal fun Modifier.desktopHorizontalScroll(state: ScrollState? = null): Modifier = composed {
    val scroll = state ?: rememberScrollState()
    pointerInput(scroll) {
        val notch = 48.dp.toPx()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll || event.changes.any { it.isConsumed }) continue
                val delta = event.changes.fold(Offset.Zero) { sum, change -> sum + change.scrollDelta }
                val amount = if (delta.x != 0f) delta.x else delta.y
                // At either end (or with nothing to scroll) the wheel is left to the page.
                val canMove = (amount > 0f && scroll.value < scroll.maxValue) || (amount < 0f && scroll.value > 0)
                if (canMove) {
                    scroll.dispatchRawDelta(amount * notch)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
        .pointerInput(scroll) {
            detectHorizontalDragGestures { change, amount ->
                change.consume()
                scroll.dispatchRawDelta(-amount)
            }
        }
        .horizontalScroll(scroll)
}

/**
 * The horizontal wheel (touchpad swipe or tilt wheel). AWT drops `WM_MOUSEHWHEEL` on Windows, so a
 * low-level mouse hook reads it. Elsewhere [install] does nothing and [ticks] stays silent.
 */
internal object DesktopHorizontalScroll {
    private const val WM_MOUSEHWHEEL = 0x020E
    private const val WHEEL_DELTA = 120f

    private val installed = AtomicBoolean(false)
    private val events = MutableSharedFlow<Float>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Notches moved, positive to the right. */
    val ticks: SharedFlow<Float> = events.asSharedFlow()

    // Held here so the callback is not garbage collected while Windows still calls it.
    private var callback: WinUser.LowLevelMouseProc? = null

    fun install() {
        if (!Platform.isWindows() || !installed.compareAndSet(false, true)) return
        // The hook is delivered to the thread that set it, which must keep reading messages.
        thread(isDaemon = true, name = "muses-horizontal-wheel") {
            runCatching { listen() }.onFailure { installed.set(false) }
        }
    }

    private fun listen() {
        val user32 = User32.INSTANCE
        val pid = ProcessHandle.current().pid().toInt()
        val proc = object : WinUser.LowLevelMouseProc {
            override fun callback(nCode: Int, wParam: WPARAM, info: WinUser.MSLLHOOKSTRUCT): LRESULT {
                if (nCode >= 0 && wParam.toInt() == WM_MOUSEHWHEEL) {
                    // The hook sees every app's input; only take it while Muses is in front.
                    val owner = IntByReference()
                    user32.GetWindowThreadProcessId(user32.GetForegroundWindow(), owner)
                    if (owner.value == pid) {
                        events.tryEmit((info.mouseData shr 16).toShort() / WHEEL_DELTA)
                    }
                }
                return user32.CallNextHookEx(null, nCode, wParam, LPARAM(Pointer.nativeValue(info.pointer)))
            }
        }
        callback = proc
        val module = Kernel32.INSTANCE.GetModuleHandle(null)
        val hook = user32.SetWindowsHookEx(WinUser.WH_MOUSE_LL, proc, module, 0)
        if (hook == null) {
            installed.set(false)
            return
        }
        try {
            val message = WinUser.MSG()
            while (user32.GetMessage(message, null, 0, 0) > 0) Unit
        } finally {
            user32.UnhookWindowsHookEx(hook)
        }
    }
}
