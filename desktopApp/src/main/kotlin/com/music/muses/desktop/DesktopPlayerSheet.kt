package com.music.muses.desktop

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.AnimationVector1D
import com.music.muses.ui.player.PlayerExtras
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The phone's player sheet, for a window: the shared player rises over the page
 * the way Android's full-screen bottom sheet brings it up, and goes back down
 * the same ways — a downward drag anywhere the player does not claim for
 * itself, a click on the handle it draws at the top, or Escape (which the
 * window routes through [com.music.muses.ui.player.PlayerBack] first, so the
 * lyrics or the queue close before the sheet does).
 *
 * Drawn inside the window rather than as Material's modal sheet: that one is a
 * focusable popup on the desktop, and would take the media keys and the
 * window's shortcuts away for as long as the player was up.
 */
@Composable
internal fun DesktopPlayerSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable BoxScope.(windowWidth: Dp, windowHeight: Dp) -> Unit,
) {
    // Mounted while it animates out, so the slide down is seen.
    var mounted by remember { mutableStateOf(visible) }
    if (visible) mounted = true
    if (!mounted) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val windowWidth = maxWidth
        val windowHeight = maxHeight
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        val offset = remember { Animatable(heightPx) }
        val scope = rememberCoroutineScope()
        // The window's height changes when the screen rotates or the scaling does. The drag limits
        // and the resting "down" position follow it, not the height the sheet first saw: a sheet
        // that was down would otherwise sit partly on screen, and one being dragged would stop at
        // the old edge.
        val currentHeightPx by rememberUpdatedState(heightPx)
        LaunchedEffect(heightPx) {
            if (!visible) offset.snapTo(heightPx) else if (offset.value > heightPx) offset.snapTo(heightPx)
        }

        val reveal = remember { Animatable(0f) }
        LaunchedEffect(visible) {
            // Grow out of the pill when there is one to grow from; otherwise slide, as before.
            val morph = PlayerExtras.pillArt != null && !MusesMotion.reduceNow() &&
                (if (visible) offset.value >= currentHeightPx || reveal.value > 0f else offset.value == 0f)
            if (morph) {
                offset.snapTo(0f)
                val step: Animatable<Float, AnimationVector1D>.() -> Unit = { PlayerExtras.openProgress = value }
                if (visible) {
                    PlayerExtras.openProgress = reveal.value
                    reveal.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 170f), block = step)
                } else {
                    reveal.animateTo(0f, tween(420, easing = FastOutSlowInEasing), block = step)
                    mounted = false
                }
                PlayerExtras.openProgress = 1f
                return@LaunchedEffect
            }
            PlayerExtras.openProgress = 1f
            reveal.snapTo(if (visible) 1f else 0f)
            if (visible) {
                if (DesktopFluiditySettings.enabled.value) {
                    offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 260f))
                } else {
                    offset.animateTo(0f, tween(SHEET_OPEN_MS, easing = FastOutSlowInEasing))
                }
            } else {
                offset.animateTo(currentHeightPx, tween(SHEET_CLOSE_MS, easing = FastOutSlowInEasing))
                mounted = false
            }
        }

        val dragState = rememberDraggableState { delta ->
            scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, currentHeightPx)) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offset.value
                    val p = PlayerExtras.openProgress.coerceIn(0f, 1f)
                    val art = PlayerExtras.pillArt
                    if (p < 1f && art != null) {
                        clip = true
                        shape = PillBloom(art, p)
                        alpha = (p * 6f).coerceAtMost(1f)
                    }
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        if (offset.value > currentHeightPx * DISMISS_FRACTION || velocity > DISMISS_VELOCITY) {
                            onDismiss()
                        } else {
                            offset.animateTo(0f, tween(SHEET_SETTLE_MS, easing = FastOutSlowInEasing))
                        }
                    },
                ),
        ) {
            content(windowWidth, windowHeight)
            // The handle the landscape player draws at its top edge, made to do
            // on a click what it promises for a drag.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(HANDLE_HIT_WIDTH_FRACTION)
                    .height(HANDLE_HIT_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }
    }
}

/** A capsule the size of the mini player that opens out into the whole window. */
private class PillBloom(private val art: Rect, private val p: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val pad = art.height * 0.125f
        val side = art.height * 0.27f
        // The pill is centred, so its cover's left edge gives its width.
        val left = (art.left - side).coerceIn(0f, size.width / 2f)
        val top = art.top - pad
        val rect = lerp(Rect(left, top, size.width - left, art.bottom + pad), Rect(0f, 0f, size.width, size.height), p)
        return Outline.Rounded(RoundRect(rect, CornerRadius((art.height / 2f + pad) * (1f - p))))
    }
}

private const val SHEET_OPEN_MS = 360
private const val SHEET_CLOSE_MS = 280
private const val SHEET_SETTLE_MS = 220
private const val DISMISS_FRACTION = 0.25f
private const val DISMISS_VELOCITY = 1_600f
private const val HANDLE_HIT_WIDTH_FRACTION = 0.2f
private val HANDLE_HIT_HEIGHT = 24.dp
