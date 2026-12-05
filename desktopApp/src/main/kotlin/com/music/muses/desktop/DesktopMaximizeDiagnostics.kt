package com.music.muses.desktop

import androidx.compose.ui.window.WindowState
import java.awt.Component
import java.awt.Container
import javax.swing.JFrame

/**
 * MAXFIX: what the window looks like a moment after it was maximized, in desktop.log, so a failed
 * attempt can be diagnosed from the log alone. Read only; it changes nothing.
 *
 * Two views are logged side by side, because the bug lives in the gap between them: what AWT and
 * Compose believe (frame bounds, insets, the Skia canvas size) and what Windows has (window rect,
 * client rect, DWM's visible frame, monitor and work area, and who is under the pointer at the
 * screen's edges). Lines start with `maxfix[<label>]:`.
 */
internal object DesktopMaximizeDiagnostics {

    fun log(window: JFrame, state: WindowState, label: String) {
        runCatching {
            val scale = window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
            val insets = window.insets
            DesktopTrackLog.log(
                "maxfix[$label]: awt placement=${state.placement} stateSize=${state.size} " +
                    "frameBounds=${window.bounds} insets=[l=${insets.left},t=${insets.top}," +
                    "r=${insets.right},b=${insets.bottom}] resizable=${window.isResizable} " +
                    "extendedState=${window.extendedState} scale=$scale " +
                    "contentPane=${window.contentPane.width}x${window.contentPane.height} (AWT units; " +
                    "multiply by scale for pixels)",
            )
            val tree = StringBuilder()
            describeTree(window.contentPane, 0, tree)
            DesktopTrackLog.log("maxfix[$label]: awt tree $tree")
            val native: String? = DesktopWindowsFrame.describe()
            if (native == null) {
                DesktopTrackLog.log("maxfix[$label]: native frame not available")
            } else {
                for (line in native.lines()) {
                    if (line.isNotBlank()) DesktopTrackLog.log("maxfix[$label]: $line")
                }
            }
        }.onFailure { DesktopTrackLog.log("maxfix[$label]: diagnostics failed: ${it.message}") }
    }

    private fun describeTree(component: Component, depth: Int, out: StringBuilder) {
        out.append(component.javaClass.simpleName)
        out.append('[')
        out.append(component.x).append(',').append(component.y).append(' ')
        out.append(component.width).append('x').append(component.height)
        out.append(']')
        if (depth < 3 && component is Container) {
            val children: Array<Component> = component.components
            for (child in children) {
                out.append(" > ")
                describeTree(child, depth + 1, out)
            }
        }
    }
}
