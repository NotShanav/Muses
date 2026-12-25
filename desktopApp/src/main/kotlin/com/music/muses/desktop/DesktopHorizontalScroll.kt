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
