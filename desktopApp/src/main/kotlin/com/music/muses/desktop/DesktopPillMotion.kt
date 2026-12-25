package com.music.muses.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.muses.ui.player.PlayerExtras
import com.music.muses.ui.player.PlayerSkipGlyph
import com.music.muses.ui.player.rememberPlayerSkipMotion

// Only the glyphs move. The pill's glass is never scaled or re-blurred.

/** Back or forward with the full player's arrow conveyor. */
@Composable
internal fun PillSkipButton(previous: Boolean, onClick: () -> Unit, tint: Color, enabled: Boolean = true) {
    val motion = rememberPlayerSkipMotion(active = true, reduceMotion = MusesMotion.reduceNow())
    DesktopSpringButton(
        onClick = {
            PlayerExtras.skipDirection = if (previous) -1 else 1
            motion.onTap()
            onClick()
        },
        enabled = enabled,
        size = 34.dp,
    ) {
        PlayerSkipGlyph(motion, if (previous) "Previous" else "Next", tint, Modifier.size(23.dp), previous)
    }
}

/** Pause bars that fold into the play triangle, and back. */
@Composable
internal fun PillPlayPauseIcon(playing: Boolean, size: Dp) {
    val t by animateFloatAsState(if (playing) 1f else 0f, MusesMotion.settle(), label = "pillPlayPause")
    Canvas(Modifier.size(size).semantics { contentDescription = if (playing) "Pause" else "Play" }) {
        val u = this.size.width / 24f
        PLAY.zip(PAUSE).forEach { (from, to) ->
            val path = Path()
            for (i in 0 until 8 step 2) {
                val x = (from[i] + (to[i] - from[i]) * t) * u
                val y = (from[i + 1] + (to[i + 1] - from[i + 1]) * t) * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, Color.White)
        }
    }
}

// Two quadrilaterals each, as x,y pairs on a 24 grid.
private val PLAY = listOf(floatArrayOf(7f, 4f, 13.5f, 8f, 13.5f, 16f, 7f, 20f), floatArrayOf(13.5f, 8f, 20f, 12f, 20f, 12f, 13.5f, 16f))
private val PAUSE = listOf(floatArrayOf(6f, 5f, 10f, 5f, 10f, 19f, 6f, 19f), floatArrayOf(14f, 5f, 18f, 5f, 18f, 19f, 14f, 19f))
