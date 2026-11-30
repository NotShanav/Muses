package com.music.muses.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * Liquid-glass look for song rows (hover and right-click selection) and for the rows of the song menu.
 *
 * [enabled] is switched on by the desktop app while its liquid glass material is the active one; while
 * it is off nothing here changes how a row looks or behaves. [activeKey] is the row whose context menu
 * is open: it is lit and slightly enlarged until the menu goes away ([clear]).
 */
object LiquidRowSelection {
    var enabled by mutableStateOf(false)
    var activeKey by mutableStateOf<String?>(null)
        private set

    fun select(key: String?) {
        activeKey = key
    }

    fun clear() {
        activeKey = null
    }
}

/** Paints [outline] with [brush] using only DrawScope's own shape calls (no extension import needed). */
private fun DrawScope.paintOutline(outline: Outline, brush: Brush, style: DrawStyle = Fill) {
    when (outline) {
        is Outline.Rectangle -> drawRect(
            brush = brush,
            topLeft = Offset(outline.rect.left, outline.rect.top),
            size = Size(outline.rect.width, outline.rect.height),
            style = style,
        )
        is Outline.Rounded -> drawRoundRect(
            brush = brush,
            topLeft = Offset(outline.roundRect.left, outline.roundRect.top),
            size = Size(outline.roundRect.width, outline.roundRect.height),
            cornerRadius = CornerRadius(outline.roundRect.topLeftCornerRadius.x, outline.roundRect.topLeftCornerRadius.y),
            style = style,
        )
        is Outline.Generic -> drawPath(path = outline.path, brush = brush, style = style)
    }
}

/**
 * A soft liquid-glass pane behind a row: a light body that is brighter at the top, plus a thin rim that
 * fades from bright at the top to faint at the bottom. [strength] is read in draw only (0 draws nothing).
 */
fun Modifier.liquidHighlight(shape: Shape, strength: () -> Float): Modifier = drawBehind {
    val a = strength().coerceIn(0f, 1f)
    if (a <= 0.01f) return@drawBehind
    val outline = shape.createOutline(size, layoutDirection, this)
    paintOutline(
        outline,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f * a), Color.White.copy(alpha = 0.06f * a))),
    )
    paintOutline(
        outline,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f * a), Color.White.copy(alpha = 0.10f * a))),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/**
 * Hover and right-click look of a song row in liquid mode. Place it BEFORE the row's clickable so the
 * glass is drawn behind the content. [key] identifies the row for the context-menu selection (the
 * song's video id). Returns the modifier unchanged when liquid mode is off.
 */
@Composable
fun Modifier.liquidRowSelection(key: String?, shape: Shape = RoundedCornerShape(12.dp)): Modifier {
    if (!LiquidRowSelection.enabled) return this
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val selected = key != null && LiquidRowSelection.activeKey == key
    val strength by animateFloatAsState(
        targetValue = if (selected) 1f else if (hovered) 0.55f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "liquidRowStrength",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
        label = "liquidRowScale",
    )
    return this
        .zIndex(if (selected) 1f else 0f)
        .hoverable(interaction)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .liquidHighlight(shape) { strength }
}
