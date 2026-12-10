package com.music.muses.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.sin

/**
 * BOOT B1: the ribbons coming together, layer by layer, into the app icon.
 * Experimental start-up animation, desktop only. `bootAssemblyLayers` is pure and tested; the drawing is not.
 */

/** How far each layer has arrived, each 0..1. `shimmer` is the sweep position of the final highlight (0 = not started). */
internal data class BootAssemblyLayers(
    val stem: Float,
    val ribbon: Float,
    val fold: Float,
    val note: Float,
    val shimmer: Float,
)

// Windows on the 0..1 assembly timeline. They overlap on purpose, so it reads as one flowing motion, not five steps.
private const val STEM_START = 0.00f
private const val STEM_END = 0.35f
private const val RIBBON_START = 0.15f
private const val RIBBON_END = 0.55f
private const val FOLD_START = 0.35f
private const val FOLD_END = 0.70f
private const val NOTE_START = 0.50f
private const val NOTE_END = 0.85f
private const val SHIMMER_START = 0.70f
private const val SHIMMER_END = 1.00f

private fun window(progress: Float, start: Float, end: Float): Float {
    if (!(end > start)) return if (progress >= end) 1f else 0f
    return ((progress - start) / (end - start)).coerceIn(0f, 1f)
}

/** Ease-out cubic: fast arrival, soft landing. 0 -> 0, 1 -> 1, never decreasing. */
private fun easeOut(t: Float): Float {
    val u: Float = 1f - t
    return 1f - u * u * u
}

/** Pure. NaN counts as 0; values outside 0..1 are clamped. Each layer is non-decreasing in `progress`. */
internal fun bootAssemblyLayers(progress: Float): BootAssemblyLayers {
    val p: Float = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    return BootAssemblyLayers(
        stem = easeOut(window(p, STEM_START, STEM_END)),
        ribbon = easeOut(window(p, RIBBON_START, RIBBON_END)),
        fold = easeOut(window(p, FOLD_START, FOLD_END)),
        note = easeOut(window(p, NOTE_START, NOTE_END)),
        shimmer = window(p, SHIMMER_START, SHIMMER_END),
    )
}

/** Where a piece starts from (fractions of the logo's width/height from its final place) and how it turns. */
private class BootScatter(val fromX: Float, val fromY: Float, val degrees: Float, val startScale: Float)

private fun scatterFor(piece: BootLogoPiece): BootScatter = when (piece) {
    BootLogoPiece.STEM -> BootScatter(-1.1f, -0.35f, -14f, 0.85f)   // streams in from the left
    BootLogoPiece.RIBBON -> BootScatter(1.2f, -0.55f, 12f, 0.9f)    // from the upper right
    BootLogoPiece.FOLD -> BootScatter(0.35f, 1.1f, 8f, 0.9f)        // rises from below
    BootLogoPiece.NOTE -> BootScatter(-0.9f, 0.9f, -22f, 0.7f)      // swings in from the lower left
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun layerOf(layers: BootAssemblyLayers, piece: BootLogoPiece): Float = when (piece) {
    BootLogoPiece.STEM -> layers.stem
    BootLogoPiece.RIBBON -> layers.ribbon
    BootLogoPiece.FOLD -> layers.fold
    BootLogoPiece.NOTE -> layers.note
}

/** Brush stops are in the icon's source pixels, taken from the icon; `fit` moves them to the canvas. */
private fun brushFor(piece: BootLogoPiece, fit: BootLogoFit): Brush {
    fun o(x: Float, y: Float): Offset = Offset(fit.x(x), fit.y(y))
    return when (piece) {
        BootLogoPiece.STEM -> Brush.linearGradient(
            0.00f to Color(0xFFFDB18F), 0.33f to Color(0xFFFC787C), 0.62f to Color(0xFFE03A74), 1.00f to Color(0xFFBD2970),
            start = o(380f, 385f), end = o(440f, 690f),
        )
        BootLogoPiece.RIBBON -> Brush.linearGradient(
            0.00f to Color(0xFFFDA88E), 0.34f to Color(0xFFFA75A7), 0.66f to Color(0xFFD43FD2), 1.00f to Color(0xFF9C29E6),
            start = o(590f, 570f), end = o(930f, 400f),
        )
        BootLogoPiece.FOLD -> Brush.linearGradient(
            0.00f to Color(0xFF0E0212), 0.30f to Color(0xFF2E0A40), 0.65f to Color(0xFF330A48),
            0.85f to Color(0xFF5C1A76), 1.00f to Color(0xFF8C2A9E),
            start = o(500f, 640f), end = o(940f, 640f),
        )
        BootLogoPiece.NOTE -> Brush.linearGradient(
            0.00f to Color(0xFFFDA48A), 0.56f to Color(0xFFFD6A96), 0.87f to Color(0xFFF645A3), 1.00f to Color(0xFFF13FA8),
            start = o(310f, 770f), end = o(500f, 700f),
        )
    }
}

/** The ribbon's right leg has its own vertical gradient (dark plum at the top, pink at the foot). */
private fun legBrush(fit: BootLogoFit): Brush = Brush.verticalGradient(
    0.00f to Color(0xFF6A2090), 0.24f to Color(0xFF570E59), 0.54f to Color(0xFFB92588), 0.88f to Color(0xFFF5458D), 1.00f to Color(0xFFF5458D),
    startY = fit.y(603f), endY = fit.y(838f),
)

private fun DrawScope.drawShimmer(paths: List<Path>, fit: BootLogoFit, shimmer: Float) {
    if (shimmer <= 0f || shimmer >= 1f) return
    val strength: Float = sin(PI.toFloat() * shimmer)                  // fades in and out
    val centre: Float = lerp(-0.25f, 1.25f, shimmer)                   // fraction of the logo width
    fun px(f: Float): Float = fit.x(BootLogoSource.LEFT + f * BootLogoSource.WIDTH)
    fun py(f: Float): Float = fit.y(BootLogoSource.TOP + f * BootLogoSource.HEIGHT)
    val band: Brush = Brush.linearGradient(
        0.0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.38f * strength), 1.0f to Color.Transparent,
        start = Offset(px(centre - 0.18f), py(0.95f)), end = Offset(px(centre + 0.18f), py(0.05f)),
    )
    for (p: Path in paths) drawPath(p, band)
}

/** Draws the whole assembly into this scope (fitted into `size`, centred). Not tested: nothing to run without a window. */
private fun DrawScope.drawBootAssembly(progress: Float, size: Size) {
    val layers: BootAssemblyLayers = bootAssemblyLayers(progress)
    val fit: BootLogoFit = bootLogoFit(size)
    if (fit.scale <= 0f) return
    val w: Float = BootLogoSource.WIDTH * fit.scale
    val h: Float = BootLogoSource.HEIGHT * fit.scale
    val centre = Offset(fit.x(BootLogoSource.LEFT) + w / 2f, fit.y(BootLogoSource.TOP) + h / 2f)
    val paths: MutableList<Path> = ArrayList()
    for (piece: BootLogoPiece in BootLogoPiece.values()) {
        val t: Float = layerOf(layers, piece)
        if (t <= 0f) continue
        val path: Path = bootLogoPath(piece, size)
        paths.add(path)
        val s: BootScatter = scatterFor(piece)
        val rest: Float = 1f - t
        val alpha: Float = (t * 2.5f).coerceIn(0f, 1f)
        withTransform({
            translate(left = s.fromX * w * rest, top = s.fromY * h * rest)
            rotate(degrees = s.degrees * rest, pivot = centre)
            scale(scaleX = lerp(s.startScale, 1f, t), scaleY = lerp(s.startScale, 1f, t), pivot = centre)
        }) {
            drawPath(path, brushFor(piece, fit), alpha = alpha)
            if (piece == BootLogoPiece.RIBBON) {
                clipRect(
                    left = fit.x(817f), top = fit.y(603f), right = fit.x(956f), bottom = fit.y(840f),
                ) { drawPath(path, legBrush(fit), alpha = alpha) }
            }
        }
    }
    if (layers.shimmer > 0f && layers.note >= 1f) drawShimmer(paths, fit, layers.shimmer)
}

/**
 * 0 = the ribbons are scattered off to the sides, 1 = the finished icon. Fits the logo into its own box and centres it:
 * the caller sets the size (for example `Modifier.size(320.dp)`) and must not clip it, because the pieces start outside the box.
 */
@Composable
internal fun BootIconAssembly(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawBootAssembly(progress, size)
    }
}
