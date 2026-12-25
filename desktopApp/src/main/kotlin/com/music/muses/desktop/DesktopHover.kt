package com.music.muses.desktop

import androidx.compose.animation.core.spring
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * What a card does when the pointer is over it: rises a little, and casts a little more shadow.
 *
 * A desktop app answers the pointer before it is clicked — it is most of what separates one from a
 * page in a browser, and the cards here answered nothing at all. The movement is small on purpose:
 * a shelf of them is a lot of motion if each one leaps.
 *
 * The scale is applied about the card's own centre, so a row of them does not shuffle sideways as
 * one grows, and the shadow is animated with it rather than switched on, which would read as a
 * flicker at the boundary.
 */
@Composable
internal fun Modifier.desktopHoverLift(
    shape: Shape,
    scale: Float = HOVER_SCALE,
    elevation: androidx.compose.ui.unit.Dp = HOVER_ELEVATION,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var pressed by remember { mutableStateOf(false) }
    val still by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val lift by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
        label = "hoverLift",
    )
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "pressIn",
    )
    this
        .hoverable(interaction)
        .pointerInput(Unit) {
            // Watches only, on the first pass, so the click underneath is untouched.
            awaitPointerEventScope {
                while (true) pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
            }
        }
        .graphicsLayer {
            if (still) return@graphicsLayer
            val grown = 1f + (scale - 1f) * lift - 0.045f * press
            scaleX = grown
            scaleY = grown
            translationY = -4.dp.toPx() * lift * (1f - press)
        }
        .shadow((elevation * lift).coerceAtLeast(0.dp), shape)
}

/** Barely more than a nudge — enough to acknowledge the pointer, not enough to jostle the shelf. */
private const val HOVER_SCALE = 1.035f

private val HOVER_ELEVATION = 18.dp



/**
 * A round button's acknowledgement of the pointer: the faintest wash behind the glyph.
 *
 * The toolbar and player buttons were bare clickable boxes, so pointing at one did nothing until it
 * was pressed. On a desktop that reads as a web page. Kept very light — these sit over artwork and
 * a frosted bar, and anything stronger would look like a selected state rather than a hovered one.
 */
@Composable
internal fun Modifier.desktopHoverWash(): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var pressed by remember { mutableStateOf(false) }
    val still by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    val wash by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = tween(WASH_MS),
        label = "hoverWash",
    )
    val pop by animateFloatAsState(
        targetValue = when {
            still -> 1f
            pressed -> 0.86f
            hovered -> 1.1f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 600f),
        label = "buttonPop",
    )
    this
        .hoverable(interaction)
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
            }
        }
        .graphicsLayer {
            scaleX = pop
            scaleY = pop
        }
        .drawBehind {
            if (wash <= 0.01f) return@drawBehind
            drawCircle(
                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f * wash),
                radius = size.minDimension / 2f,
            )
        }
}

private const val WASH_MS = 120
