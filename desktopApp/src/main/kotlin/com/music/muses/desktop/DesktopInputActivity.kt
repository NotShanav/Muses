package com.music.muses.desktop

import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.MouseEvent

/** True just after a scroll, click or drag, so decorative animation can stand aside. */
internal object DesktopInputActivity {
    private const val QUIET_NANOS = 250_000_000L

    @Volatile
    private var last = System.nanoTime() - QUIET_NANOS

    init {
        runCatching {
            Toolkit.getDefaultToolkit().addAWTEventListener(
                { event ->
                    val id = event.id
                    if (id == MouseEvent.MOUSE_WHEEL || id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED) {
                        last = System.nanoTime()
                    }
                },
                AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK or AWTEvent.MOUSE_WHEEL_EVENT_MASK,
            )
        }
    }

    fun busy(): Boolean = System.nanoTime() - last < QUIET_NANOS
}
