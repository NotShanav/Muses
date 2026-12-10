package com.music.muses.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** LIQUID L2: how far a surface may draw its blob past its own rectangle (pure, so it is tested). */
internal object DesktopLiquidClip {
    /**
     * A piece alone in its blob draws the whole shadow ([marginPx]). A piece in a blob draws only as far
     * as half the gap to its nearest neighbour plus 1 px, never more than half its merge width: the
     * neighbours cover the bridge from their side, and this piece's glass never lands on a
     * neighbour's content.
     */
    fun inflate(own: LiquidShapeSpec, cluster: List<LiquidShapeSpec>, marginPx: Float): Float {
        if (cluster.size <= 1) return marginPx
        var nearest = Float.POSITIVE_INFINITY
        for (other in cluster) {
            if (other.id == own.id) continue
            // A piece that sits wholly inside this one (the nav's selector inside the tab group) can never
            // cover this piece's outer edge, so it must not shrink the edge to a 1 px skin: that is what
            // cut the Home / Explore / Library glass off.
            // While a tab is pressed the selector swells past the group's edge, so it no longer lies wholly
            // inside it: a smaller piece that overlaps this one counts the same way, or the group's edge
            // shrinks to a skin the moment you press (the cut-off border).
            if (sitsOn(own, other)) continue
            nearest = min(nearest, DesktopLiquidMath.gap(own, other))
        }
        if (nearest == Float.POSITIVE_INFINITY) return marginPx
        return max(min(own.merge / 2f, nearest / 2f + 1f), 1f)
    }

    /**
     * NAV PRESS FIX: a piece clipped to a skin (the nav selector, 1 px) must not be clipped to a plain rectangle: the
     * shadow in the four corners outside its capsule shows as a darker rectangle, most while it swells under a press.
     * Such a piece is clipped to a rounded rectangle of its own corner radius instead.
     */
    fun roundsCorners(grow: Float): Boolean = grow <= SKIN_PX

    private const val SKIN_PX: Float = 2f

    /** True when [other] is a smaller piece resting on [own]: wholly inside it, or overlapping it. */
    internal fun sitsOn(own: LiquidShapeSpec, other: LiquidShapeSpec): Boolean {
        if (contains(own, other) && !contains(other, own)) return true
        val overlaps = other.left < own.right && other.right > own.left && other.top < own.bottom && other.bottom > own.top
        return overlaps && area(other) < area(own) - 1f
    }

    private fun area(s: LiquidShapeSpec): Float = (s.right - s.left) * (s.bottom - s.top)

    /** True when [inner]'s rectangle lies entirely within [outer]'s. */
    internal fun contains(outer: LiquidShapeSpec, inner: LiquidShapeSpec): Boolean =
        outer.left <= inner.left && outer.top <= inner.top && outer.right >= inner.right && outer.bottom >= inner.bottom
}

/** Per-surface bookkeeping: the animated values and what the last frame was built from. Main thread only. */
private class LiquidSurfaceController(private val id: String, private val registry: DesktopLiquidRegistry) {
    val swell = Animatable(0f)
    val chase = Animatable(Rect.Zero, Rect.VectorConverter)

    var layout: Rect = Rect.Zero
    var chaseReady = false
    var radiusPx = 0f
    var mergePx = 0f
    var density = 1f
    var follow = false

    // Draw state.
    var rootX = 0f
    var rootY = 0f
    var cluster: List<LiquidShapeSpec>? = null
    var keyDensity = Float.NaN
    var effect: RenderEffect? = null
    var originX = 0f
    var originY = 0f
    var layerWidth = 0
    var layerHeight = 0
    var recorded = false
    var seenRevision = -1
    var seenVersion = -1

    fun configure(radiusPx: Float, mergePx: Float, density: Float, follow: Boolean) {
        val changed = this.radiusPx != radiusPx || this.mergePx != mergePx || this.density != density || this.follow != follow
        this.radiusPx = radiusPx
        this.mergePx = mergePx
        this.density = density
        this.follow = follow
        if (!follow) chaseReady = false
        if (changed) push()
    }

    /** Registers the current (chasing, swollen) rectangle; the registry bumps its version only if it changed. */
    fun push() {
        val base = if (follow && chaseReady) chase.value else layout
        if (base.width < 1f || base.height < 1f) return
        registry.update(
            DesktopLiquidMotion.registered(
                id, base.left, base.top, base.right, base.bottom, radiusPx, mergePx, swell.value, density,
            ),
        )
    }

    fun onLayout(rect: Rect, scope: CoroutineScope) {
        if (rect == layout) return
        layout = rect
        if (rect.width < 1f || rect.height < 1f) {
            registry.remove(id)
            chaseReady = false
            return
        }
        if (!follow) {
            push()
            return
        }
        if (!chaseReady) {
            // The first non-empty rectangle: registered at once, the chaser snaps to it.
            push()
            scope.launch {
                chase.snapTo(rect)
                chaseReady = true
                push()
            }
        } else {
            val spec = DesktopLiquidMotion.followSpec()
            scope.launch { chase.animateTo(rect, spec) { push() } }
        }
    }
}

/**
 * LIQUID L2: a piece of liquid glass. Registers this node's bounds in the window's
 * [DesktopLiquidRegistry], and draws, BEFORE its own content, the blob it belongs to: the part of the
 * window's BACKDROP and PAGE pictures (see [glassSource]) around the blob is recorded into a small layer
 * (cluster bounds + 2 x blur sigma + shadow reach, never the whole window), refracted by
 * [DesktopLiquidShader] and drawn clipped to this node's rectangle grown by [DesktopLiquidClip.inflate],
 * so neighbours cover the bridge between them from both sides.
 *
 * [radius] is the corner radius (a very large value gives a capsule; it is capped to half the short side).
 * [merge] is how close another piece must be to melt into one blob. [pressed] swells the piece (7 dp
 * left/right, 3 dp top/bottom at full press) with a bouncy spring. [follow] makes the registered rectangle
 * chase the layout rectangle with a spring, which stretches a moving selection pill toward its neighbour;
 * a caller using it must not also animate the node's position (double motion).
 *
 * CONTENT RULE: text and icons inside a glass piece need at least 12 dp of padding from its edge, where
 * the refraction bends the picture; the pieces draw their own content on top of the glass.
 *
 * With no registry or glass state, reduced dynamic blur or an unavailable shader this returns the modifier
 * unchanged: the caller keeps its frosted pane. Animated values are read only in draw and layout blocks,
 * never in composition.
 */
@Composable
internal fun Modifier.liquidSurface(
    id: String,
    radius: Dp,
    merge: Dp = 40.dp,
    pressed: Boolean = false,
    follow: Boolean = false,
): Modifier {
    val registry = LocalDesktopLiquid.current
    val state = LocalDesktopGlass.current
    val reduceBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val reduceAnimation by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    if (registry == null || state == null || reduceBlur || !DesktopLiquidShader.available) return this
    DisposableEffect(state) {
        state.acquire()
        onDispose { state.release() }
    }
    DisposableEffect(registry, id) {
        onDispose { registry.remove(id) }
    }
    val density = LocalDensity.current.density
    val radiusPx = radius.value * density
    val mergePx = merge.value * density
    val controller = remember(registry, id) { LiquidSurfaceController(id, registry) }
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    SideEffect { controller.configure(radiusPx, mergePx, density, follow) }
    LaunchedEffect(controller, pressed, reduceAnimation) {
        controller.swell.animateTo(
            if (pressed) 1f else 0f,
            DesktopLiquidMotion.swellSpec(pressed, reduceAnimation),
        ) { controller.push() }
    }
    return this
        .onGloballyPositioned {
            val at = it.positionInRoot()
            controller.rootX = at.x
            controller.rootY = at.y
            controller.onLayout(Rect(at.x, at.y, at.x + it.size.width, at.y + it.size.height), scope)
        }
        .drawWithContent {
            // Read here so a moved piece or a new recording redraws this surface (and nothing recomposes).
            val revision = state.revision
            controller.seenVersion = registry.version
            if (state.suspended || !state.hasAnySource) {
                drawContent()
                return@drawWithContent
            }
            val cluster = registry.clusterOf(id)
            val own = cluster?.firstOrNull { it.id == id }
            if (cluster == null || own == null) {
                drawContent()
                return@drawWithContent
            }
            val d = this.density
            val margin = DesktopLiquidMath.marginPx(d)
            val bounds = DesktopLiquidMath.boundsOf(cluster, margin)
            if (bounds == null) {
                drawContent()
                return@drawWithContent
            }
            val originX = floor(bounds.left)
            val originY = floor(bounds.top)
            val w = ceil(bounds.right - originX).toInt()
            val h = ceil(bounds.bottom - originY).toInt()
            if (w < 1 || h < 1 || w > MAX_LAYER_PX || h > MAX_LAYER_PX) {
                drawContent()
                return@drawWithContent
            }
            if (controller.cluster !== cluster || controller.keyDensity != d || controller.effect == null) {
                controller.effect = DesktopLiquidShader.effect(cluster, d, originX, originY, w.toFloat(), h.toFloat())
                controller.cluster = cluster
                controller.keyDensity = d
                controller.originX = originX
                controller.originY = originY
                controller.layerWidth = w
                controller.layerHeight = h
                controller.recorded = false
            }
            val effect = controller.effect
            if (effect == null) {
                // The shader failed (which also flips `available`): only the glass is missing.
                drawContent()
                return@drawWithContent
            }
            if (!controller.recorded || controller.seenRevision != revision) {
                layer.renderEffect = effect
                recordPicture(layer, state, controller)
                controller.recorded = true
                controller.seenRevision = revision
            }
            val rootX = controller.rootX
            val rootY = controller.rootY
            val grow = DesktopLiquidClip.inflate(own, cluster, margin)
            if (DesktopLiquidClip.roundsCorners(grow)) {
                // NAV PRESS FIX hook: rounded clip for a piece that only draws a skin around itself.
                val clip = Path()
                clip.addRoundRect(
                    RoundRect(
                        own.left - rootX - grow,
                        own.top - rootY - grow,
                        own.right - rootX + grow,
                        own.bottom - rootY + grow,
                        CornerRadius(own.radius + grow),
                    ),
                )
                clipPath(clip) {
                    translate(controller.originX - rootX, controller.originY - rootY) {
                        drawLayer(layer)
                    }
                }
            } else {
                clipRect(
                    own.left - rootX - grow,
                    own.top - rootY - grow,
                    own.right - rootX + grow,
                    own.bottom - rootY + grow,
                ) {
                    translate(controller.originX - rootX, controller.originY - rootY) {
                        drawLayer(layer)
                    }
                }
            }
            drawContent()
        }
}

private const val MAX_LAYER_PX = 8192

/** Records the backdrop and the page into [layer], which sits at the cluster's origin in root px. */
private fun DrawScope.recordPicture(
    layer: GraphicsLayer,
    state: DesktopGlassState,
    controller: LiquidSurfaceController,
) {
    val ox = controller.originX
    val oy = controller.originY
    layer.record(IntSize(controller.layerWidth, controller.layerHeight)) {
        // Source-local (a, b) lands at layer-local (a + sourceRoot - layerOrigin), as in glassSurface.
        if (state.isRecorded(GlassSlot.BACKDROP)) {
            translate(state.originX(GlassSlot.BACKDROP) - ox, state.originY(GlassSlot.BACKDROP) - oy) {
                drawLayer(state.layerOf(GlassSlot.BACKDROP))
            }
        }
        if (state.isRecorded(GlassSlot.PAGE)) {
            translate(state.originX(GlassSlot.PAGE) - ox, state.originY(GlassSlot.PAGE) - oy) {
                drawLayer(state.layerOf(GlassSlot.PAGE))
            }
        }
    }
}
