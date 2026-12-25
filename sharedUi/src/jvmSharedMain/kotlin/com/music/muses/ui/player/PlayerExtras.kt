package com.music.muses.ui.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp

/** What the host app plugs into the player. Android leaves it empty, so nothing extra shows there. */
object PlayerExtras {
    var karaokeOn by mutableStateOf(false)
    var onToggleKaraoke by mutableStateOf<(() -> Unit)?>(null)

    /** Window bounds of the "…" button that asked for the menu; the menu hangs from it. */
    var menuAnchor: IntRect? = null

    /** 1 after a skip forward (and auto-advance), -1 after a skip back. */
    var skipDirection = 1

    /** The mini player's cover in the window: where the full screen grows from and returns to. */
    var pillArt: Rect? = null

    /** 0 is the pill, 1 is the full screen. */
    var openProgress by mutableFloatStateOf(1f)
}

@Composable
internal fun KaraokeButton() {
    val toggle = PlayerExtras.onToggleKaraoke ?: return
    CircleGlyph(
        icon = Icons.Rounded.Mic,
        contentDescription = "Karaoke",
        onClick = toggle,
        active = PlayerExtras.karaokeOn,
    )
}

/** Slides and fades new track content in from the side it was skipped from. Not on first show. */
fun Modifier.trackChange(key: Any?, reduce: Boolean): Modifier = composed {
    val progress = remember { Animatable(1f) }
    val first = remember { key }
    var changed by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key != first) changed = true
        if (changed && !reduce) {
            progress.snapTo(0f)
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
        } else {
            progress.snapTo(1f)
        }
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationX = (1f - p) * 36.dp.toPx() * PlayerExtras.skipDirection
        val s = 0.95f + 0.05f * p
        scaleX = s
        scaleY = s
    }
}
