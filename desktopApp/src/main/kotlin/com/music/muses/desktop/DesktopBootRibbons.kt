package com.music.muses.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * BOOT B1 (part 2): the streaming ribbons drawn over every scene, and the ribbon-shaped wipe mask between scenes.
 * Experimental start-up animation, desktop only. Always the logo gradient (peach, pink, purple), no personalisation.
 * Everything that can be pure is pure and tested (`bootRibbon*`, `bootWipeBands`); only the drawing is not.
 */

internal const val BOOT_RIBBON_MIN: Int = 3
internal const val BOOT_RIBBON_MAX: Int = 12
internal const val BOOT_RIBBON_SAMPLES: Int = 36
internal const val BOOT_WIPE_BANDS: Int = 6

private const val WIPE_STAGGER: Float = 0.45f

/** NaN counts as 0, the rest is clamped to 0..1. */
internal fun bootRibbonSpeed(speed: Float): Float = if (speed.isNaN()) 0f else speed.coerceIn(0f, 1f)

/** Ribbon cycles per second (one cycle = a ribbon entering, crossing and leaving). Slow at 0, fast at 1; never decreasing. */
internal fun bootRibbonRate(speed: Float): Float = 0.12f + (0.90f - 0.12f) * bootRibbonSpeed(speed)

/** 0..1 for ribbon `index`: 3 are fully there at speed 0, 12 at speed 1, the next one fades in smoothly (no popping). */
internal fun bootRibbonVisibility(speed: Float, index: Int): Float {
    val countF: Float = BOOT_RIBBON_MIN.toFloat() + (BOOT_RIBBON_MAX - BOOT_RIBBON_MIN).toFloat() * bootRibbonSpeed(speed)
    return (countF - index.toFloat()).coerceIn(0f, 1f)
}

private fun mixBits(value: Int): Int {
    var x: Int = value * -1640531535
    x = x xor (x ushr 15)
    x *= 739982445
    x = x xor (x ushr 13)
    x *= -2048144789
    x = x xor (x ushr 16)
    return x
}

/** Deterministic pseudo-random number in [0, 1) from a seed. */
internal fun bootUnit(seed: Int): Float = (mixBits(seed) ushr 8).toFloat() / 16777216f

/** Per-ribbon speed factor, 0.75..1.25. Depends on the index only, so it never changes between cycles. */
internal fun bootRibbonRateFactor(index: Int): Float = 0.75f + 0.5f * bootUnit(index * 53 + 7)

/** Per-ribbon start position inside its cycle, 0..1 (index only), so the first frame already has ribbons spread out. */
internal fun bootRibbonOffset(index: Int): Float = bootUnit(index * 97 + 3)

/** One ribbon's shape for one pass across the screen. Fractions are of the box width or height. */
internal data class BootRibbonSpec(
    val direction: Int,        // 1 = travels left to right, -1 = right to left (even indexes from the left, odd from the right)
    val lane: Float,           // centre line height, 0..1
    val amplitude: Float,      // sway of the centre line
    val waves: Float,          // sine periods across the width
    val wavePhase: Float,      // radians
    val thickness: Float,      // fullest thickness
    val length: Float,         // length along the travel direction
    val reversed: Boolean,     // gradient order from tail to head
)

internal fun bootRibbonSpec(index: Int, cycle: Int): BootRibbonSpec {
    val seed: Int = index * 7919 + cycle * 104729 + 17
    fun u(k: Int): Float = bootUnit(seed * 31 + k)
    return BootRibbonSpec(
        direction = if (index % 2 == 0) 1 else -1,
        lane = 0.08f + 0.84f * u(1),
        amplitude = 0.04f + 0.16f * u(2),
        waves = 0.6f + 1.0f * u(3),
        wavePhase = (2.0 * PI).toFloat() * u(4),
        thickness = 0.05f + 0.11f * u(5),
        length = 0.45f + 0.45f * u(6),
        reversed = u(7) > 0.5f,
    )
}

/**
 * The ribbon's outline as x,y pairs in a box of `width` x `height`. `cyclePos` 0..1 is how far the ribbon is through its pass:
 * at 0 the head is at the entry edge (nothing visible), at 1 the tail has left. Layout of the result (n = max(2, samples)):
 * the upper edge from tail to head (n + 1 points), then the lower edge from head back to tail (n + 1 points).
 * Both ends taper to a point; the thickness also breathes along the ribbon so it reads as a twisting band.
 */
internal fun bootRibbonOutline(spec: BootRibbonSpec, cyclePos: Float, width: Float, height: Float, samples: Int): FloatArray {
    val n: Int = max(2, samples)
    val out = FloatArray(4 * (n + 1))
    val pos: Float = if (cyclePos.isNaN()) 0f else cyclePos.coerceIn(0f, 1f)
    val head: Float = pos * (1f + spec.length)
    val halfMax: Float = spec.thickness * height / 2f
    val twoPi: Float = (2.0 * PI).toFloat()
    for (k in 0..n) {
        val u: Float = k.toFloat() / n.toFloat()
        val a: Float = head - spec.length * (1f - u)
        val fx: Float = if (spec.direction >= 0) a else 1f - a
        val cy: Float = (spec.lane + spec.amplitude * sin(twoPi * spec.waves * a + spec.wavePhase)) * height
        val taper: Float = max(0f, sin(PI.toFloat() * u)).pow(0.6f)
        val twist: Float = 0.65f + 0.35f * cos(twoPi * spec.waves * 1.7f * a + spec.wavePhase)
        val half: Float = halfMax * taper * twist
        val x: Float = fx * width
        out[2 * k] = x
        out[2 * k + 1] = cy - half
        val j: Int = 2 * (n + 1) + 2 * (n - k)
        out[j] = x
        out[j + 1] = cy + half
    }
    return out
}

/**
 * Turns the ribbon clock into travelled cycles. The caller passes `phase` in seconds and `speed` 0..1; speed rises during the
 * boot, and integrating here means ribbons speed up smoothly instead of jumping. Not thread-safe; used from composition only.
 */
internal class BootRibbonClock {
    private var lastPhase: Float = Float.NaN
    private var travelled: Float = 0f

    fun advance(phase: Float, speed: Float): Float {
        if (!phase.isFinite()) return travelled
        if (lastPhase.isNaN()) {
            lastPhase = phase
            return travelled
        }
        val dt: Float = (phase - lastPhase).coerceIn(0f, 0.25f)   // a backwards or stalled clock adds nothing; a long stall is capped
        lastPhase = phase
        travelled += dt * bootRibbonRate(speed)
        return travelled
    }
}

private fun pathOfOutline(points: FloatArray): Path {
    val path = Path()
    val count: Int = points.size / 2
    path.moveTo(points[0], points[1])
    for (i in 1 until count) path.lineTo(points[2 * i], points[2 * i + 1])
    path.close()
    return path
}

private fun DrawScope.drawBootRibbons(travel: Float, speed: Float, size: Size) {
    val w: Float = size.width
    val h: Float = size.height
    if (!(w > 0f) || !(h > 0f)) return
    val n: Int = BOOT_RIBBON_SAMPLES
    for (i in 0 until BOOT_RIBBON_MAX) {
        val vis: Float = bootRibbonVisibility(speed, i)
        if (vis <= 0f) continue
        val cycleF: Float = travel * bootRibbonRateFactor(i) + bootRibbonOffset(i)
        val cycle: Int = floor(cycleF).toInt()
        val pos: Float = cycleF - cycle.toFloat()
        val spec: BootRibbonSpec = bootRibbonSpec(i, cycle)
        val pts: FloatArray = bootRibbonOutline(spec, pos, w, h, n)
        val tail = Offset(pts[0], pts[1])
        val headPt = Offset(pts[2 * n], pts[2 * n + 1])
        if (tail == headPt) continue
        val colors: List<Color> =
            if (spec.reversed) listOf(BootPalette.purple, BootPalette.pink, BootPalette.peach)
            else listOf(BootPalette.peach, BootPalette.pink, BootPalette.purple)
        val brush: Brush = Brush.linearGradient(colors = colors, start = tail, end = headPt)
        val alpha: Float = vis * (0.55f + 0.40f * bootUnit(i * 13 + 5))
        drawPath(pathOfOutline(pts), brush, alpha = alpha)
        // A thin light edge along the upper side gives the band some sheen.
        val edge = Path()
        edge.moveTo(pts[0], pts[1])
        for (k in 1..n) edge.lineTo(pts[2 * k], pts[2 * k + 1])
        drawPath(edge, Color.White, alpha = 0.16f * vis, style = Stroke(width = 1.5f))
    }
}

/**
 * Streaming gradient ribbons over a scene; transparent background, no clipping needed. `phase` = seconds since the boot began,
 * `speed` 0..1 (ribbon count and travel rate rise with it). Fill the scene's box with it (for example `Modifier.fillMaxSize()`).
 */
@Composable
internal fun BootRibbons(phase: Float, speed: Float, modifier: Modifier = Modifier) {
    val clock: BootRibbonClock = remember { BootRibbonClock() }
    val travel: Float = clock.advance(phase, speed)
    val safeSpeed: Float = bootRibbonSpeed(speed)
    Canvas(modifier = modifier) {
        drawBootRibbons(travel, safeSpeed, size)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Wipe mask
// ---------------------------------------------------------------------------------------------------------------------

/**
 * One stripe of the wipe in sweep coordinates: `a` runs along the sweep (0 = where it starts), `c` across it.
 * The stripe covers c0..c1 and everything from before the start up to `front - bulge`, with a rounded tip reaching `front`.
 */
internal data class BootWipeBand(val c0: Float, val c1: Float, val front: Float, val bulge: Float)

private fun wipeVariant(variant: Int): Int = ((variant % 4) + 4) % 4

/** Length of the sweep axis: 0 and 1 sweep sideways (left to right, right to left), 2 and 3 vertically (down, up). */
internal fun bootWipeAxisLength(width: Float, height: Float, variant: Int): Float =
    if (wipeVariant(variant) < 2) width else height

/**
 * Pure. Empty for a box with no area. Each stripe starts later than the one before (cascade), so the edge looks like ribbons
 * overtaking each other. At progress 0 no stripe reaches into the box (corners and tip are at a <= 0); at 1 every stripe's
 * corners are at a >= axis length and the stripes overlap across, so the whole box is covered. Never goes backwards.
 */
internal fun bootWipeBands(width: Float, height: Float, progress: Float, variant: Int): List<BootWipeBand> {
    if (!(width > 0f) || !(height > 0f)) return emptyList()
    val v: Int = wipeVariant(variant)
    val axis: Float = bootWipeAxisLength(width, height, v)
    val cross: Float = if (v < 2) height else width
    val p: Float = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    val bulge: Float = min(axis, cross) * 0.18f
    val bandSize: Float = cross / BOOT_WIPE_BANDS.toFloat()
    val overlap: Float = bandSize * 0.2f
    val bands: MutableList<BootWipeBand> = ArrayList()
    for (i in 0 until BOOT_WIPE_BANDS) {
        val delay: Float = WIPE_STAGGER * i.toFloat() / (BOOT_WIPE_BANDS - 1).toFloat()
        val raw: Float = ((p - delay) / (1f - WIPE_STAGGER)).coerceIn(0f, 1f)
        val q: Float = raw * raw * (3f - 2f * raw)
        bands.add(
            BootWipeBand(
                c0 = i.toFloat() * bandSize - overlap,
                c1 = (i + 1).toFloat() * bandSize + overlap,
                front = q * (axis + bulge),
                bulge = bulge,
            ),
        )
    }
    return bands
}

/**
 * Mask for the scene change: reveal the next scene through this path (for example with `clipPath`).
 * 0 = nothing revealed, 1 = the whole box. `variant` picks the direction (taken modulo 4: left to right, right to left,
 * top to bottom, bottom to top), so consecutive wipes can alternate.
 */
internal fun bootRibbonWipe(size: Size, progress: Float, variant: Int): Path {
    val path = Path()
    val w: Float = size.width
    val h: Float = size.height
    if (!(w > 0f) || !(h > 0f)) return path
    val v: Int = wipeVariant(variant)
    fun px(a: Float, c: Float): Float = when (v) {
        0 -> a
        1 -> w - a
        else -> c
    }
    fun py(a: Float, c: Float): Float = when (v) {
        2 -> a
        3 -> h - a
        else -> c
    }
    for (b: BootWipeBand in bootWipeBands(w, h, progress, v)) {
        val tail: Float = -2f * b.bulge - 1f
        val corner: Float = b.front - b.bulge
        path.moveTo(px(tail, b.c0), py(tail, b.c0))
        path.lineTo(px(corner, b.c0), py(corner, b.c0))
        path.cubicTo(
            px(b.front, b.c0), py(b.front, b.c0),
            px(b.front, b.c1), py(b.front, b.c1),
            px(corner, b.c1), py(corner, b.c1),
        )
        path.lineTo(px(tail, b.c1), py(tail, b.c1))
        path.close()
    }
    return path
}
