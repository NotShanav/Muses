package com.music.muses.desktop

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Pure helpers for the procedural scenes (heights and positions), so they can be tested. */
internal object BootProceduralMath {

    /** Height 0..1 of equaliser bar `bar` of `bars` at scene time `t`. Smooth, never outside 0.06..1. */
    fun barHeight(bar: Int, bars: Int, t: Float): Float {
        val x: Float = if (bars <= 1) 0f else bar.toFloat() / (bars - 1).toFloat()
        val envelope: Float = 0.45f + 0.55f * sin(PI.toFloat() * x)
        val wobble: Float = 0.5f + 0.5f * sin(t * 9f + bar * 1.7f) * cos(t * 5f - bar * 0.9f)
        return (envelope * (0.25f + 0.75f * abs(wobble))).coerceIn(0.06f, 1f)
    }

    /** Height 0..1 (of the layer's band) of wave layer `layer` at horizontal position `x` (0..1) and time `t`. */
    fun waveHeight(layer: Int, x: Float, t: Float): Float {
        val a: Float = sin(x * (4.2f + layer * 1.3f) * PI.toFloat() + t * (2.0f + layer * 0.7f) + layer * 1.9f)
        val b: Float = sin(x * (9.5f + layer * 2.1f) * PI.toFloat() - t * (3.1f + layer * 0.5f))
        return (0.5f + 0.34f * a + 0.16f * b).coerceIn(0f, 1f)
    }

    /** Horizontal position 0..1 of note `n` (of `notes`) at time `t`: they drift left to right and wrap. */
    fun noteX(n: Int, notes: Int, t: Float): Float {
        if (notes <= 0) return 0f // BOOT fix: no notes, nothing drifts (the test expects 0)
        val base: Float = n.toFloat() / notes.toFloat()
        val moved: Float = base + t * 0.35f
        return moved - kotlin.math.floor(moved)
    }
}

/** BOOT B4: the procedural scenes. All of them draw from `t` alone (0..1 of the scene), no state, no allocation beyond a few paths. */
internal object BootProcedural {

    const val COUNT: Int = 5

    private val warm: List<Color> get() = listOf(BootPalette.peach, BootPalette.pink, BootPalette.purple)

    fun drawBase(scope: DrawScope) {
        scope.drawRect(
            Brush.verticalGradient(listOf(BootPalette.background, BootPalette.deepPurple.copy(alpha = 0.55f), BootPalette.background)),
        )
    }

    fun draw(scope: DrawScope, id: Int, t: Float) {
        val tt: Float = if (t.isNaN()) 0f else t.coerceIn(0f, 1f)
        drawBase(scope)
        when (((id % COUNT) + COUNT) % COUNT) {
            0 -> vinyl(scope, tt)
            1 -> waveLandscape(scope, tt)
            2 -> staffAndNotes(scope, tt)
            3 -> equaliser(scope, tt)
            else -> colourWash(scope, tt)
        }
    }

    private fun vinyl(s: DrawScope, t: Float) {
        val w: Float = s.size.width
        val h: Float = s.size.height
        val centre = Offset(w / 2f, h / 2f)
        val radius: Float = min(w, h) * (0.30f + 0.04f * t)
        s.drawCircle(Brush.radialGradient(listOf(BootPalette.purple.copy(alpha = 0.35f), Color.Transparent), centre, radius * 2.2f), radius * 2.2f, centre)
        s.drawCircle(Color(0xFF0B0710), radius, centre)
        var i = 0
        while (i < 14) {
            val r: Float = radius * (0.42f + 0.55f * i / 14f)
            s.drawCircle(Color.White.copy(alpha = 0.05f), r, centre, style = Stroke(width = 1.2f))
            i += 1
        }
        // two light reflections turning with the record
        val angle: Float = t * 220f
        s.rotate(angle, centre) {
            s.drawArc(
                brush = Brush.sweepGradient(listOf(Color.Transparent, BootPalette.pink.copy(alpha = 0.35f), Color.Transparent), centre),
                startAngle = -20f,
                sweepAngle = 40f,
                useCenter = true,
                topLeft = Offset(centre.x - radius, centre.y - radius),
                size = Size(radius * 2f, radius * 2f),
            )
        }
        val label: Float = radius * 0.34f
        s.drawCircle(Brush.linearGradient(warm, Offset(centre.x - label, centre.y - label), Offset(centre.x + label, centre.y + label)), label, centre)
        s.drawCircle(BootPalette.background, label * 0.12f, centre)
    }

    private fun waveLandscape(s: DrawScope, t: Float) {
        val w: Float = s.size.width
        val h: Float = s.size.height
        val sun = Offset(w * (0.30f + 0.4f * t), h * 0.38f)
        s.drawCircle(Brush.radialGradient(listOf(BootPalette.peach.copy(alpha = 0.55f), Color.Transparent), sun, h * 0.45f), h * 0.45f, sun)
        val layers = 4
        var layer = 0
        while (layer < layers) {
            val top: Float = h * (0.42f + 0.12f * layer)
            val band: Float = h * 0.30f
            val path = Path()
            path.moveTo(0f, h)
            val steps = 64
            var k = 0
            while (k <= steps) {
                val x: Float = k.toFloat() / steps
                path.lineTo(x * w, top + band * (1f - BootProceduralMath.waveHeight(layer, x, t * 3f)))
                k += 1
            }
            path.lineTo(w, h)
            path.close()
            val colour: Color = warm[layer % 3]
            s.drawPath(path, Brush.verticalGradient(listOf(colour.copy(alpha = 0.85f), BootPalette.deepPurple), top, h))
            layer += 1
        }
    }

    private fun staffAndNotes(s: DrawScope, t: Float) {
        val w: Float = s.size.width
        val h: Float = s.size.height
        val gap: Float = h * 0.045f
        val top: Float = h * 0.5f - gap * 2f
        var line = 0
        while (line < 5) {
            val y: Float = top + gap * line
            s.drawLine(Brush.horizontalGradient(listOf(Color.Transparent, BootPalette.pink.copy(alpha = 0.7f), BootPalette.purple.copy(alpha = 0.7f), Color.Transparent)), Offset(0f, y), Offset(w, y), strokeWidth = 2f)
            line += 1
        }
        val notes = 9
        var n = 0
        while (n < notes) {
            val x: Float = BootProceduralMath.noteX(n, notes, t) * (w + gap * 4f) - gap * 2f
            val slot: Int = (n * 5 + 2) % 9
            val y: Float = top + gap * (slot / 2f) - gap * 0.5f
            val head = Size(gap * 1.5f, gap * 1.1f)
            val colour: Color = warm[n % 3]
            s.rotate(-20f, Offset(x, y)) {
                s.drawOval(colour, Offset(x - head.width / 2f, y - head.height / 2f), head)
            }
            s.drawLine(colour, Offset(x + head.width * 0.45f, y), Offset(x + head.width * 0.45f, y - gap * 3.4f), strokeWidth = 3f)
            n += 1
        }
    }

    private fun equaliser(s: DrawScope, t: Float) {
        val w: Float = s.size.width
        val h: Float = s.size.height
        val bars = 28
        val slot: Float = w * 0.8f / bars
        val barW: Float = slot * 0.62f
        val left: Float = w * 0.1f
        val floor: Float = h * 0.62f
        val maxH: Float = h * 0.45f
        var i = 0
        while (i < bars) {
            val bh: Float = maxH * BootProceduralMath.barHeight(i, bars, t)
            val x: Float = left + slot * i
            s.drawRoundRect(
                Brush.verticalGradient(warm, floor - bh, floor),
                Offset(x, floor - bh),
                Size(barW, bh),
                CornerRadius(barW / 2f),
            )
            s.drawRoundRect(
                Brush.verticalGradient(listOf(BootPalette.purple.copy(alpha = 0.35f), Color.Transparent), floor, floor + bh * 0.5f),
                Offset(x, floor + 4f),
                Size(barW, bh * 0.5f),
                CornerRadius(barW / 2f),
            )
            i += 1
        }
    }

    private fun colourWash(s: DrawScope, t: Float) {
        val w: Float = s.size.width
        val h: Float = s.size.height
        val a: Float = t * 2f * PI.toFloat()
        val blobs: List<Pair<Offset, Color>> = listOf(
            Pair(Offset(w * (0.30f + 0.12f * cos(a)), h * (0.35f + 0.10f * sin(a))), BootPalette.peach),
            Pair(Offset(w * (0.65f + 0.10f * sin(a * 1.3f)), h * (0.45f + 0.12f * cos(a))), BootPalette.pink),
            Pair(Offset(w * (0.50f + 0.15f * cos(a * 0.8f)), h * (0.70f + 0.08f * sin(a * 1.6f))), BootPalette.purple),
            Pair(Offset(w * (0.80f + 0.06f * cos(a * 1.1f)), h * (0.25f + 0.06f * sin(a * 0.7f))), BootPalette.deepPurple),
        )
        val radius: Float = min(w, h) * 0.75f
        for (blob in blobs) {
            s.drawCircle(Brush.radialGradient(listOf(blob.second.copy(alpha = 0.75f), Color.Transparent), blob.first, radius), radius, blob.first)
        }
    }
}
